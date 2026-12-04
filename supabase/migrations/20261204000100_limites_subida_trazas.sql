begin;

-- Primero protege las escrituras nuevas. Si hay filas antiguas fuera de rango,
-- la validación aborta la migración completa sin modificar esos aportes.
alter table public.trazas
    add constraint trazas_maximo_puntos check (extensions.st_npoints(geom) <= 2500) not valid,
    add constraint trazas_maxima_distancia check (distancia_m <= 60000) not valid,
    add constraint trazas_maxima_duracion check (duracion_s <= 14400) not valid;

-- Ventana móvil y acotada a 12 fechas por cuenta, independiente de las trazas
-- que sigan publicadas. La baja de cuenta elimina también este registro.
create table ruvi_privado.cupo_subida_trazas (
    usuario_id uuid primary key references auth.users(id) on delete cascade,
    subidas timestamptz[] not null check (cardinality(subidas) between 1 and 12)
);
alter table ruvi_privado.cupo_subida_trazas enable row level security;
revoke all on ruvi_privado.cupo_subida_trazas from public, anon, authenticated;

create function ruvi_privado.registrar_subida_traza(cuenta uuid) returns void
language plpgsql set search_path = ''
as $$
declare
    instante timestamptz;
    subidas_recientes timestamptz[];
begin
    perform pg_advisory_xact_lock(hashtextextended(cuenta::text, 12));
    instante := clock_timestamp();
    select array(
        select fecha from unnest(c.subidas) as fechas(fecha)
        where fecha > instante - interval '1 hour' order by fecha
    ) into subidas_recientes
    from ruvi_privado.cupo_subida_trazas c where c.usuario_id = cuenta;

    if cardinality(subidas_recientes) >= 12 then
        raise sqlstate 'PT429' using
            message = 'Alcanzaste el límite de 12 subidas por hora. Vuelve a intentar más tarde.',
            detail = ceil(extract(epoch from subidas_recientes[1] + interval '1 hour' - instante))::text;
    end if;
    insert into ruvi_privado.cupo_subida_trazas (usuario_id, subidas)
    values (cuenta, array_append(subidas_recientes, instante))
    on conflict (usuario_id) do update set subidas = excluded.subidas;
end;
$$;
revoke execute on function ruvi_privado.registrar_subida_traza(uuid) from public, anon, authenticated;

-- La firma y el contrato de las RPC se conservan para los APK instalados.
revoke insert, update, delete, truncate on public.trazas from public, anon, authenticated;
drop policy trazas_insertar on public.trazas;
drop policy trazas_actualizar on public.trazas;
drop policy trazas_eliminar on public.trazas;

create or replace function public.subir_traza(
    p_usuario_id uuid, p_traza_id uuid, p_linea_id uuid,
    p_nombre text, p_tipo text, p_tarifa numeric, p_sentido text,
    p_distancia_m double precision, p_duracion_s bigint, p_puntos jsonb
) returns void
language plpgsql security definer set search_path = ''
as $$
declare
    geometria extensions.geometry;
begin
    if auth.uid() is null or auth.uid() is distinct from p_usuario_id then
        raise exception 'La cuenta no coincide' using errcode = '42501';
    end if;
    if p_traza_id is null or p_linea_id is null then
        raise exception 'Se requieren los identificadores de ruta y línea' using errcode = '22023';
    end if;
    if p_distancia_m is null or p_distancia_m not between 0 and 60000 then
        raise exception 'La distancia debe estar entre 0 y 60 km' using errcode = '22023';
    end if;
    if p_duracion_s is null or p_duracion_s not between 0 and 14400 then
        raise exception 'La duración no puede superar 4 horas ni ser negativa' using errcode = '22023';
    end if;
    if jsonb_typeof(p_puntos) is distinct from 'array' then
        raise exception 'Se espera una lista de puntos' using errcode = '22023';
    end if;
    if jsonb_array_length(p_puntos) not between 2 and 2500 then
        raise exception 'Se requieren entre 2 y 2500 puntos' using errcode = '22023';
    end if;
    if exists (select 1 from jsonb_array_elements(p_puntos) as p(coordenada)
               where case when jsonb_typeof(coordenada) = 'array' then
                   jsonb_array_length(coordenada) <> 2
                   or jsonb_typeof(coordenada->0) is distinct from 'number'
                   or jsonb_typeof(coordenada->1) is distinct from 'number'
               else true end) then
        raise exception 'Se esperan pares longitud/latitud' using errcode = '22023';
    end if;
    if exists (select 1 from jsonb_array_elements(p_puntos) as p(coordenada)
               where (coordenada->>0)::numeric not between -180 and 180
                  or (coordenada->>1)::numeric not between -90 and 90) then
        raise exception 'Coordenadas fuera de rango' using errcode = '22023';
    end if;

    -- Mantén el catálogo por delante de la traza y del cupo de la cuenta.
    perform pg_advisory_xact_lock_shared(6033, 2);
    perform pg_advisory_xact_lock(hashtextextended(p_traza_id::text, 0));
    perform 1 from auth.users where id = p_usuario_id for key share;
    if not found or exists (select 1 from ruvi_privado.bajas_en_curso where usuario_id = p_usuario_id) then
        raise exception 'La cuenta ya no puede publicar rutas' using errcode = '42501';
    end if;
    if exists (select 1 from public.trazas_borradas where traza_id = p_traza_id) then
        raise exception 'La traza ya se borró' using errcode = '22023';
    end if;
    if exists (select 1 from public.trazas
               where id = p_traza_id and usuario_id is distinct from p_usuario_id) then
        raise exception 'La traza pertenece a otra cuenta' using errcode = '42501';
    end if;

    geometria := extensions.st_setsrid(extensions.st_geomfromgeojson(
        jsonb_build_object('type', 'LineString', 'coordinates', p_puntos)), 4326);
    -- Un reenvío tras perder la respuesta es gratuito solo si no modifica
    -- la traza ni los datos de la línea que esta cuenta puede editar.
    if exists (
        select 1 from public.trazas t join public.lineas l on l.id = p_linea_id
        where t.id = p_traza_id and t.usuario_id = p_usuario_id
          and t.linea_id = public.linea_principal(p_linea_id)
          and t.geom operator(extensions.=) geometria
          and t.distancia_m = p_distancia_m and t.duracion_s = p_duracion_s
          and t.sentido is not distinct from p_sentido
          and (l.creado_por is distinct from p_usuario_id
               or (l.nombre = p_nombre and l.tipo = p_tipo and l.tarifa = round(p_tarifa, 2)))
    ) then
        return;
    end if;

    perform ruvi_privado.registrar_subida_traza(p_usuario_id);

    insert into public.lineas (id, nombre, tipo, tarifa, creado_por)
    values (p_linea_id, p_nombre, p_tipo, p_tarifa, p_usuario_id)
    on conflict (id) do nothing;
    update public.lineas set nombre = p_nombre, tipo = p_tipo, tarifa = p_tarifa
    where id = p_linea_id and creado_por = p_usuario_id;

    insert into public.trazas as t (id, linea_id, usuario_id, geom, distancia_m, duracion_s, sentido)
    values (p_traza_id, p_linea_id, p_usuario_id, geometria, p_distancia_m, p_duracion_s, p_sentido)
    on conflict (id) do update set
        linea_id = excluded.linea_id, geom = excluded.geom,
        distancia_m = excluded.distancia_m, duracion_s = excluded.duracion_s,
        sentido = excluded.sentido
    where t.usuario_id = p_usuario_id;
    if not found then
        raise exception 'La traza pertenece a otra cuenta' using errcode = '42501';
    end if;
end;
$$;

create or replace function public.borrar_traza(p_usuario_id uuid, p_traza_id uuid) returns void
language plpgsql security definer set search_path = ''
as $$
begin
    if auth.uid() is null or auth.uid() is distinct from p_usuario_id then
        raise exception 'La cuenta no coincide' using errcode = '42501';
    end if;
    -- Igual que la baja: tomar el lock del catálogo antes del cursor de borrados.
    perform pg_advisory_xact_lock_shared(6033, 2);
    perform pg_advisory_xact_lock(hashtextextended(p_traza_id::text, 0));
    if exists (select 1 from public.trazas
               where id = p_traza_id and usuario_id is distinct from p_usuario_id) then
        raise exception 'La traza pertenece a otra cuenta' using errcode = '42501';
    end if;
    insert into public.trazas_borradas (usuario_id, traza_id)
    values (p_usuario_id, p_traza_id) on conflict do nothing;
    delete from public.trazas where id = p_traza_id and usuario_id = p_usuario_id;
end;
$$;

alter table public.trazas
    validate constraint trazas_maximo_puntos,
    validate constraint trazas_maxima_distancia,
    validate constraint trazas_maxima_duracion;

commit;
