begin;

alter table public.trazas
    add column sentido text default 'ida'
    check (sentido in ('ida', 'vuelta', 'circular'));

-- PostgreSQL requiere recrear la RPC para ampliar sus columnas de salida.
drop function public.trazas_en_recuadro(double precision, double precision, double precision, double precision);

create function public.trazas_en_recuadro(
    oeste double precision,
    sur double precision,
    este double precision,
    norte double precision
)
returns table (
    id uuid,
    linea_id uuid,
    usuario_id uuid,
    geom jsonb,
    distancia_m double precision,
    duracion_s bigint,
    grabada_en timestamptz,
    sentido text
)
language plpgsql
stable
security invoker
set search_path = ''
as $$
declare
    recuadro extensions.geometry;
begin
    if not coalesce(
        oeste between -180 and 180 and este between -180 and 180
        and sur between -90 and 90 and norte between -90 and 90
        and oeste < este and sur < norte,
        false
    ) then
        raise exception using
            errcode = '22023',
            message = 'Recuadro inválido: use oeste < este y sur < norte, en grados WGS84.';
    end if;

    recuadro := extensions.st_makeenvelope(oeste, sur, este, norte, 4326);
    return query
    select t.id, t.linea_id, t.usuario_id, extensions.st_asgeojson(t.geom)::jsonb,
           t.distancia_m, t.duracion_s, t.grabada_en, t.sentido
    from public.trazas t
    where t.geom operator(extensions.&&) recuadro
      and extensions.st_intersects(t.geom, recuadro);
end;
$$;

revoke all on function public.trazas_en_recuadro(double precision, double precision, double precision, double precision)
    from public, anon, authenticated;
grant execute on function public.trazas_en_recuadro(double precision, double precision, double precision, double precision)
    to anon, authenticated;

commit;
