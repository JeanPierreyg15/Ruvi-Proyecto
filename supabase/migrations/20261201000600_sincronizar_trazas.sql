begin;

-- Impide que una petición de subida atrasada vuelva a publicar una traza borrada.
create table public.trazas_borradas (
    usuario_id uuid not null references auth.users(id) on delete cascade,
    traza_id uuid not null,
    primary key (usuario_id, traza_id)
);
alter table public.trazas_borradas enable row level security;
revoke all on public.trazas_borradas from public, anon, authenticated;
grant select, insert on public.trazas_borradas to authenticated;
create policy trazas_borradas_leer on public.trazas_borradas for select to authenticated
    using ((select auth.uid()) = usuario_id);
create policy trazas_borradas_insertar on public.trazas_borradas for insert to authenticated
    with check ((select auth.uid()) = usuario_id);

create function public.subir_traza(
    p_usuario_id uuid, p_traza_id uuid, p_linea_id uuid,
    p_nombre text, p_tipo text, p_tarifa numeric, p_sentido text,
    p_distancia_m double precision, p_duracion_s bigint, p_puntos jsonb
) returns void
language plpgsql security invoker set search_path = ''
as $$
declare
    geometria extensions.geometry;
begin
    if auth.uid() is null or auth.uid() is distinct from p_usuario_id then
        raise exception 'La cuenta no coincide' using errcode = '42501';
    end if;
    perform pg_advisory_xact_lock(hashtextextended(p_traza_id::text, 0));
    if exists (select 1 from public.trazas_borradas
               where usuario_id = p_usuario_id and traza_id = p_traza_id) then
        raise exception 'La traza ya se borró' using errcode = '22023';
    end if;
    if jsonb_typeof(p_puntos) is distinct from 'array' then
        raise exception 'Se espera una lista de puntos' using errcode = '22023';
    end if;
    if jsonb_array_length(p_puntos) not between 2 and 2000 then
        raise exception 'Cantidad de puntos inválida' using errcode = '22023';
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
    geometria := extensions.st_setsrid(extensions.st_geomfromgeojson(
        jsonb_build_object('type', 'LineString', 'coordinates', p_puntos)), 4326);

    insert into public.lineas (id, nombre, tipo, tarifa, creado_por)
    values (p_linea_id, p_nombre, p_tipo, p_tarifa, p_usuario_id)
    on conflict (id) do nothing;
    update public.lineas set nombre = p_nombre, tipo = p_tipo, tarifa = p_tarifa
    where id = p_linea_id and creado_por = p_usuario_id;

    insert into public.trazas (id, linea_id, usuario_id, geom, distancia_m, duracion_s, sentido)
    values (p_traza_id, p_linea_id, p_usuario_id, geometria, p_distancia_m, p_duracion_s, p_sentido)
    on conflict (id) do update set
        linea_id = excluded.linea_id, geom = excluded.geom,
        distancia_m = excluded.distancia_m, duracion_s = excluded.duracion_s,
        sentido = excluded.sentido;
end;
$$;

create function public.borrar_traza(p_usuario_id uuid, p_traza_id uuid) returns void
language plpgsql security invoker set search_path = ''
as $$
begin
    if auth.uid() is null or auth.uid() is distinct from p_usuario_id then
        raise exception 'La cuenta no coincide' using errcode = '42501';
    end if;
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

revoke execute on function public.subir_traza(uuid, uuid, uuid, text, text, numeric, text, double precision, bigint, jsonb),
    public.borrar_traza(uuid, uuid) from public, anon;
grant execute on function public.subir_traza(uuid, uuid, uuid, text, text, numeric, text, double precision, bigint, jsonb),
    public.borrar_traza(uuid, uuid) to authenticated;

commit;
