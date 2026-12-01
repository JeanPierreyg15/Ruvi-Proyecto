begin;

create sequence public.trazas_borradas_orden_seq;
revoke all on sequence public.trazas_borradas_orden_seq from public, anon, authenticated;
alter table public.trazas_borradas add column orden bigint;
update public.trazas_borradas set orden = nextval('public.trazas_borradas_orden_seq');
alter table public.trazas_borradas alter column orden set not null;
alter table public.trazas_borradas
    drop constraint trazas_borradas_pkey,
    drop constraint trazas_borradas_usuario_id_fkey,
    add primary key (orden),
    add unique (usuario_id, traza_id);
alter table public.trazas_borradas alter column usuario_id drop not null;
alter table public.trazas_borradas add foreign key (usuario_id) references auth.users(id) on delete set null;
create index trazas_borradas_traza_idx on public.trazas_borradas (traza_id);

create function public.ordenar_borrado_de_traza() returns trigger
language plpgsql set search_path = ''
as $$
begin
    -- Un cursor creciente solo es seguro si los borrados se confirman en ese orden.
    perform pg_advisory_xact_lock(17492, 1);
    new.orden := nextval('public.trazas_borradas_orden_seq');
    return new;
end;
$$;
revoke execute on function public.ordenar_borrado_de_traza() from public, anon, authenticated;
create trigger ordenar_borrado_de_traza before insert on public.trazas_borradas
    for each row execute function public.ordenar_borrado_de_traza();

-- El feed público contiene el UUID de la traza y el cursor, sin la cuenta que la borró.
revoke all on public.trazas_borradas from public, anon, authenticated;
grant select (orden, traza_id) on public.trazas_borradas to anon, authenticated;
drop policy trazas_borradas_leer on public.trazas_borradas;
drop policy trazas_borradas_insertar on public.trazas_borradas;
create policy trazas_borradas_leer on public.trazas_borradas for select to anon, authenticated using (true);

-- La RPC conserva la comprobación de propietario y es la única vía de escritura del feed.
create or replace function public.borrar_traza(p_usuario_id uuid, p_traza_id uuid) returns void
language plpgsql security definer set search_path = ''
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

-- Se conserva RLS de líneas y trazas: esta RPC sigue ejecutándose como el usuario.
create or replace function public.subir_traza(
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
    if exists (select 1 from public.trazas_borradas where traza_id = p_traza_id) then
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

create function public.trazas_en_recuadro(
    oeste double precision, sur double precision, este double precision, norte double precision,
    tolerancia double precision, maximo integer, despues uuid, cuenta uuid
)
returns table (
    id uuid, linea_id uuid, nombre text, tipo text, tarifa numeric,
    geom jsonb, distancia_m double precision, es_tuya boolean
)
language plpgsql stable security invoker set search_path = ''
as $$
declare
    recuadro extensions.geometry;
begin
    if not coalesce(
        oeste >= -180 and este <= 180 and oeste < este
        and sur >= -90 and norte <= 90 and sur < norte
        and tolerancia between 0 and 0.01 and maximo between 1 and 200,
        false
    ) then
        raise exception 'Recuadro, tolerancia o tamaño de página inválidos.' using errcode = '22023';
    end if;

    recuadro := extensions.st_makeenvelope(oeste, sur, este, norte, 4326);
    return query
    with pagina as materialized (
        select t.id, t.linea_id, t.geom, t.distancia_m,
               coalesce(t.usuario_id = cuenta and (select auth.uid()) = cuenta, false) as es_tuya
        from public.trazas t
        where (despues is null or t.id > despues)
          and t.geom operator(extensions.&&) recuadro
          and extensions.st_intersects(t.geom, recuadro)
        order by t.id
        limit maximo
    )
    select p.id, p.linea_id, l.nombre, l.tipo, l.tarifa,
           extensions.st_asgeojson(extensions.st_simplifypreservetopology(p.geom, tolerancia))::jsonb,
           p.distancia_m, p.es_tuya
    from pagina p join public.lineas l on l.id = p.linea_id
    order by p.id;
end;
$$;

revoke execute on function public.trazas_en_recuadro(double precision, double precision, double precision,
    double precision, double precision, integer, uuid, uuid) from public, anon, authenticated;
grant execute on function public.trazas_en_recuadro(double precision, double precision, double precision,
    double precision, double precision, integer, uuid, uuid) to anon, authenticated;

commit;
