begin;

create schema if not exists ruvi_privado;
revoke all on schema ruvi_privado from public, anon, authenticated;

create function ruvi_privado.crear_perfil()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
    insert into public.perfiles (id, nombre)
    values (
        new.id,
        coalesce(nullif(pg_catalog.left(pg_catalog.btrim(new.raw_user_meta_data ->> 'nombre'), 80), ''), 'Persona usuaria')
    )
    on conflict (id) do nothing;
    return new;
end;
$$;

revoke all on function ruvi_privado.crear_perfil() from public, anon, authenticated;

create trigger ruvi_crear_perfil
after insert on auth.users
for each row execute function ruvi_privado.crear_perfil();

-- Cubre las cuentas creadas antes de instalar el disparador.
insert into public.perfiles (id, nombre)
select id, 'Persona usuaria' from auth.users
on conflict (id) do nothing;

commit;
