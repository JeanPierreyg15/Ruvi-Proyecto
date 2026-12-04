begin;

create table ruvi_privado.bajas_en_curso (
    usuario_id uuid primary key references auth.users(id) on delete cascade
);
create table ruvi_privado.comprobantes_baja (
    id uuid primary key
);
alter table ruvi_privado.bajas_en_curso enable row level security;
alter table ruvi_privado.comprobantes_baja enable row level security;
revoke all on ruvi_privado.bajas_en_curso, ruvi_privado.comprobantes_baja from public, anon, authenticated;

-- Coordina las subidas iniciadas antes de la baja con la enumeración de Storage.
create function public.puede_subir_foto_ruvi() returns boolean
language plpgsql volatile security definer set search_path = ''
as $$
declare cuenta uuid := auth.uid();
begin
    perform 1 from auth.users where id = cuenta for key share;
    return found and not exists (select 1 from ruvi_privado.bajas_en_curso where usuario_id = cuenta);
end;
$$;
revoke execute on function public.puede_subir_foto_ruvi() from public, anon, authenticated;
grant execute on function public.puede_subir_foto_ruvi() to authenticated;

create policy fotos_archivo_insertar_cuenta_activa on storage.objects as restrictive
for insert to authenticated with check (bucket_id <> 'fotos-lineas' or (select public.puede_subir_foto_ruvi()));
create policy fotos_archivo_actualizar_cuenta_activa on storage.objects as restrictive
for update to authenticated with check (bucket_id <> 'fotos-lineas' or (select public.puede_subir_foto_ruvi()));

create function public.preparar_baja_cuenta(p_cuenta uuid) returns table(ruta text)
language plpgsql security definer set search_path = ''
as $$
begin
    perform 1 from auth.users where id = p_cuenta for update;
    if not found then return; end if;
    insert into ruvi_privado.bajas_en_curso(usuario_id) values (p_cuenta) on conflict do nothing;
    -- Incluye reservas incompletas y objetos que no aparecen en la galería.
    return query select name from storage.objects
    where bucket_id = 'fotos-lineas' and name like p_cuenta::text || '/%'
    order by name limit 100;
end;
$$;

create function public.finalizar_baja_cuenta(p_cuenta uuid, p_comprobante uuid) returns void
language plpgsql security definer set search_path = ''
as $$
begin
    -- La fusión puede trasladar votos del usuario a un campo JSON de auditoría.
    perform pg_advisory_xact_lock(6033, 2);
    perform 1 from auth.users where id = p_cuenta for update;
    if found then
        if not exists (select 1 from ruvi_privado.bajas_en_curso where usuario_id = p_cuenta)
            or exists (select 1 from storage.objects
                       where bucket_id = 'fotos-lineas' and name like p_cuenta::text || '/%') then
            raise exception 'La limpieza de fotos no ha terminado' using errcode = '55000';
        end if;

        with eliminadas as (
            delete from public.trazas where usuario_id = p_cuenta returning id
        )
        insert into public.trazas_borradas(traza_id)
        select id from eliminadas order by id;

        update public.auditoria_moderacion a
        set detalle = jsonb_set(a.detalle, '{votos_repetidos}', coalesce((
            select jsonb_agg(v)
            from jsonb_array_elements(a.detalle->'votos_repetidos') v
            where v->>'usuario_id' <> p_cuenta::text
        ), '[]'::jsonb))
        where a.detalle->'votos_repetidos' @> jsonb_build_array(jsonb_build_object('usuario_id', p_cuenta));

        delete from public.fotos_linea where usuario_id = p_cuenta;
        -- Las FK borran perfil, votos y solicitudes; catálogo y auditoría pierden su vínculo de autoría.
        delete from auth.users where id = p_cuenta;
    end if;
    insert into ruvi_privado.comprobantes_baja(id) values (p_comprobante) on conflict do nothing;
end;
$$;
revoke execute on function public.preparar_baja_cuenta(uuid), public.finalizar_baja_cuenta(uuid, uuid)
from public, anon, authenticated;
grant execute on function public.preparar_baja_cuenta(uuid), public.finalizar_baja_cuenta(uuid, uuid) to service_role;

-- El comprobante aleatorio no contiene la cuenta. Permite recuperar una respuesta perdida.
create function public.baja_cuenta_confirmada(p_comprobante uuid) returns boolean
language sql stable security definer set search_path = ''
as $$
    select exists (select 1 from ruvi_privado.comprobantes_baja where id = p_comprobante);
$$;
revoke execute on function public.baja_cuenta_confirmada(uuid) from public, anon, authenticated;
grant execute on function public.baja_cuenta_confirmada(uuid) to anon, authenticated;

commit;
