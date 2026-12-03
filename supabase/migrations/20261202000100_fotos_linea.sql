begin;

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('fotos-lineas', 'fotos-lineas', true, 300000, array['image/jpeg']);

create table public.fotos_linea (
    id uuid primary key,
    linea_id uuid not null references public.lineas(id) on delete restrict,
    usuario_id uuid not null references auth.users(id) on delete restrict,
    ruta_storage text generated always as (usuario_id::text || '/' || id::text || '.jpg') stored unique,
    creado_en timestamptz not null default now(),
    cupo smallint not null check (cupo between 1 and 3),
    publicada boolean not null default false,
    unique (linea_id, usuario_id, cupo)
);
create index fotos_linea_publicadas_idx on public.fotos_linea (linea_id, creado_en) where publicada;
alter table public.fotos_linea enable row level security;
revoke all on public.fotos_linea from public, anon, authenticated;
grant select on public.fotos_linea to anon, authenticated;
grant insert (id, linea_id, usuario_id), update (publicada), delete on public.fotos_linea to authenticated;

create function public.asignar_cupo_foto() returns trigger
language plpgsql set search_path = ''
as $$
begin
    if (select auth.uid()) is distinct from new.usuario_id then
        raise exception 'La cuenta no coincide' using errcode = '42501';
    end if;
    perform pg_advisory_xact_lock(hashtextextended(new.linea_id::text || new.usuario_id::text, 5));
    select f.cupo into new.cupo from public.fotos_linea f where f.id = new.id;
    if found then return new; end if;
    select n into new.cupo from generate_series(1, 3) n
    where not exists (select 1 from public.fotos_linea f
        where f.linea_id = new.linea_id and f.usuario_id = new.usuario_id and f.cupo = n)
    order by n limit 1;
    if not found then
        raise exception 'Ya hay tres fotos de esta cuenta para la línea' using errcode = '23514';
    end if;
    return new;
end;
$$;
revoke execute on function public.asignar_cupo_foto() from public, anon, authenticated;
create trigger asignar_cupo_foto before insert on public.fotos_linea
for each row execute function public.asignar_cupo_foto();

create function public.existe_archivo_foto(ruta text) returns boolean
language sql stable security definer set search_path = ''
as $$
    select (select auth.uid())::text = split_part(ruta, '/', 1)
        and exists (select 1 from storage.objects where bucket_id = 'fotos-lineas' and name = ruta)
$$;
revoke execute on function public.existe_archivo_foto(text) from public, anon, authenticated;
grant execute on function public.existe_archivo_foto(text) to authenticated;

create policy fotos_leer on public.fotos_linea for select to anon, authenticated
using (publicada);
create policy fotos_leer_reserva on public.fotos_linea for select to authenticated
using (usuario_id = (select auth.uid()));
create policy fotos_reservar on public.fotos_linea for insert to authenticated
with check (usuario_id = (select auth.uid()) and not publicada);
create policy fotos_publicar on public.fotos_linea for update to authenticated
using (usuario_id = (select auth.uid()))
with check (usuario_id = (select auth.uid()) and (not publicada or public.existe_archivo_foto(ruta_storage)));
create policy fotos_borrar on public.fotos_linea for delete to authenticated
using (usuario_id = (select auth.uid()) and not public.existe_archivo_foto(ruta_storage));

create policy fotos_archivo_leer_propio on storage.objects for select to authenticated
using (bucket_id = 'fotos-lineas' and (storage.foldername(name))[1] = (select auth.uid())::text);
create policy fotos_archivo_insertar on storage.objects for insert to authenticated
with check (bucket_id = 'fotos-lineas' and (storage.foldername(name))[1] = (select auth.uid())::text
    and exists (select 1 from public.fotos_linea f where f.ruta_storage = name and f.usuario_id = (select auth.uid())));
create policy fotos_archivo_actualizar on storage.objects for update to authenticated
using (bucket_id = 'fotos-lineas' and (storage.foldername(name))[1] = (select auth.uid())::text)
with check (bucket_id = 'fotos-lineas' and (storage.foldername(name))[1] = (select auth.uid())::text
    and exists (select 1 from public.fotos_linea f where f.ruta_storage = name and f.usuario_id = (select auth.uid())));
create policy fotos_archivo_borrar on storage.objects for delete to authenticated
using (bucket_id = 'fotos-lineas' and (storage.foldername(name))[1] = (select auth.uid())::text);

commit;
