begin;

create schema if not exists extensions;
create extension if not exists postgis with schema extensions;

do $$
begin
    if not exists (
        select 1
        from pg_catalog.pg_extension e
        join pg_catalog.pg_namespace n on n.oid = e.extnamespace
        where e.extname = 'postgis' and n.nspname = 'extensions'
    ) then
        raise exception 'Ruvi requiere PostGIS en el esquema extensions. Consulta supabase/README.md.';
    end if;
end;
$$;

grant usage on schema extensions to anon, authenticated;

commit;
