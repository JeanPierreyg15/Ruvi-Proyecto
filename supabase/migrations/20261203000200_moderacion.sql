begin;

alter table public.perfiles add column es_admin boolean not null default false;
drop policy perfiles_leer on public.perfiles;
create policy perfiles_leer on public.perfiles for select to authenticated using (id = (select auth.uid()));
revoke all on public.perfiles from public, anon, authenticated;
grant select, delete on public.perfiles to authenticated;
grant insert (id, nombre), update (nombre) on public.perfiles to authenticated;

create function public.es_admin_ruvi() returns boolean
language sql stable security definer set search_path = ''
as $$
    select exists (select 1 from public.perfiles where id = (select auth.uid()) and es_admin)
$$;
revoke execute on function public.es_admin_ruvi() from public, anon, authenticated;
grant execute on function public.es_admin_ruvi() to authenticated;

alter table public.lineas add column fusionada_en uuid references public.lineas(id) on delete restrict;
revoke update on public.lineas from authenticated;
grant update (nombre, tipo, tarifa, color, ciudad) on public.lineas to authenticated;
-- La inserción de catálogo tampoco puede establecer una redirección.
revoke insert on public.lineas from authenticated;
grant insert (id, nombre, tipo, color, tarifa, ciudad, creado_por, creado_en) on public.lineas to authenticated;
create index lineas_fusion_idx on public.lineas(fusionada_en) where fusionada_en is not null;

create table public.propuestas_fusion (
    id uuid primary key,
    usuario_id uuid not null references auth.users(id) on delete cascade,
    origen_id uuid not null references public.lineas(id) on delete restrict,
    destino_id uuid not null references public.lineas(id) on delete restrict,
    creada_en timestamptz not null default now(),
    estado text not null default 'pendiente' check (estado in ('pendiente', 'aprobada', 'rechazada')),
    check (origen_id <> destino_id),
    unique (usuario_id, origen_id, destino_id)
);
create table public.reportes (
    id uuid primary key,
    usuario_id uuid not null references auth.users(id) on delete cascade,
    linea_id uuid not null references public.lineas(id) on delete restrict,
    tipo_objetivo text not null check (tipo_objetivo in ('linea', 'traza', 'foto')),
    objetivo_id uuid not null,
    motivo text not null check (motivo in ('ruta_incorrecta', 'informacion_falsa', 'foto_inapropiada', 'duplicada', 'otro')),
    comentario text check (char_length(comentario) <= 280),
    propuesta_id uuid references public.propuestas_fusion(id) on delete set null,
    creado_en timestamptz not null default now(),
    estado text not null default 'pendiente' check (estado in ('pendiente', 'resuelto', 'descartado')),
    unique (usuario_id, tipo_objetivo, objetivo_id)
);
create table public.auditoria_moderacion (
    id bigint generated always as identity primary key,
    administrador_id uuid references auth.users(id) on delete set null,
    accion text not null check (accion in ('fusion', 'resolver_reporte', 'rechazar_fusion')),
    objetivo_id uuid not null,
    detalle jsonb not null,
    creado_en timestamptz not null default now()
);

alter table public.reportes enable row level security;
alter table public.propuestas_fusion enable row level security;
alter table public.auditoria_moderacion enable row level security;
revoke all on public.reportes, public.propuestas_fusion, public.auditoria_moderacion from public, anon, authenticated;
grant select on public.reportes, public.propuestas_fusion, public.auditoria_moderacion to authenticated;
create policy reportes_leer on public.reportes for select to authenticated
    using (usuario_id = (select auth.uid()) or (select public.es_admin_ruvi()));
create policy propuestas_leer on public.propuestas_fusion for select to authenticated
    using (usuario_id = (select auth.uid()) or (select public.es_admin_ruvi()));
create policy auditoria_leer on public.auditoria_moderacion for select to authenticated
    using ((select public.es_admin_ruvi()));
create policy reportes_insertar on public.reportes for insert to authenticated
    with check (usuario_id = (select auth.uid()));
create policy propuestas_insertar on public.propuestas_fusion for insert to authenticated
    with check (usuario_id = (select auth.uid()));
-- Las RPC conservan la identidad y centralizan el límite; la tabla no tiene permisos de escritura directa.
create index reportes_cuenta_fecha_idx on public.reportes(usuario_id, creado_en);
create index propuestas_cuenta_fecha_idx on public.propuestas_fusion(usuario_id, creada_en);
create index reportes_propuesta_idx on public.reportes(propuesta_id);

create function public.comprobar_cupo_moderacion(cuenta uuid) returns void
language plpgsql set search_path = ''
as $$
declare
    maximo_diario constant integer := 5;
    hoy timestamptz := date_trunc('day', statement_timestamp(), 'UTC');
begin
    perform pg_advisory_xact_lock(hashtextextended(cuenta::text, 10));
    if (select count(*) from public.reportes where usuario_id = cuenta and creado_en >= hoy)
       + (select count(*) from public.propuestas_fusion where usuario_id = cuenta and creada_en >= hoy) >= maximo_diario then
        raise exception 'Alcanzaste el límite diario de reportes y propuestas' using errcode = 'PT429';
    end if;
end;
$$;
revoke execute on function public.comprobar_cupo_moderacion(uuid) from public, anon, authenticated;

create function public.linea_principal(p_linea_id uuid) returns uuid
language sql stable security invoker set search_path = ''
as $$
    select coalesce((select fusionada_en from public.lineas where id = p_linea_id), p_linea_id)
$$;
revoke execute on function public.linea_principal(uuid) from public, anon, authenticated;
grant execute on function public.linea_principal(uuid) to anon, authenticated;

create function public.enviar_reporte(
    p_id uuid, p_usuario_id uuid, p_linea_id uuid, p_tipo text, p_objetivo_id uuid, p_motivo text, p_comentario text
) returns void
language plpgsql security definer set search_path = ''
as $$
declare
    cuenta uuid := auth.uid();
    linea uuid;
    objetivo uuid;
    propuesta uuid;
begin
    if cuenta is null or cuenta is distinct from p_usuario_id then
        raise exception 'La cuenta no coincide' using errcode = '42501';
    end if;
    perform pg_advisory_xact_lock_shared(6033, 2);
    linea := public.linea_principal(p_linea_id);
    objetivo := case when p_tipo = 'linea' then linea else p_objetivo_id end;
    perform pg_advisory_xact_lock(hashtextextended(cuenta::text, 10));
    if exists (select 1 from public.reportes where id = p_id and usuario_id = cuenta) then return; end if;
    if exists (select 1 from public.reportes r where r.usuario_id = cuenta and r.tipo_objetivo = p_tipo
        and (case when p_tipo = 'linea' then public.linea_principal(r.objetivo_id) else r.objetivo_id end) = objetivo) then
        raise exception 'Ya reportaste este contenido' using errcode = '23505';
    end if;
    if not coalesce(case p_tipo
        when 'linea' then exists (select 1 from public.lineas where id = linea)
        when 'traza' then exists (select 1 from public.trazas where id = objetivo and linea_id = linea)
        when 'foto' then exists (select 1 from public.fotos_linea where id = objetivo and linea_id = linea and publicada)
        else false end, false) then
        raise exception 'El contenido ya no está disponible' using errcode = '22023';
    end if;
    perform public.comprobar_cupo_moderacion(cuenta);
    if p_motivo = 'duplicada' then
        select id into propuesta from public.propuestas_fusion where usuario_id = cuenta
            and origen_id = linea and estado = 'pendiente' order by creada_en desc, id limit 1;
    end if;
    insert into public.reportes(id, usuario_id, linea_id, tipo_objetivo, objetivo_id, motivo, comentario, propuesta_id)
    values (p_id, cuenta, linea, p_tipo, objetivo, p_motivo, nullif(btrim(p_comentario), ''), propuesta);
end;
$$;

create function public.proponer_fusion(p_id uuid, p_usuario_id uuid, p_origen uuid, p_destino uuid) returns void
language plpgsql security definer set search_path = ''
as $$
declare
    cuenta uuid := auth.uid();
begin
    if cuenta is null or cuenta is distinct from p_usuario_id then
        raise exception 'La cuenta no coincide' using errcode = '42501';
    end if;
    perform pg_advisory_xact_lock_shared(6033, 2);
    perform pg_advisory_xact_lock(hashtextextended(cuenta::text, 10));
    if exists (select 1 from public.propuestas_fusion where id = p_id and usuario_id = cuenta) then return; end if;
    if p_origen = p_destino or not exists (
        select 1 from public.lineas a join public.lineas b on b.id = p_destino and b.tipo = a.tipo
        where a.id = p_origen and a.fusionada_en is null and b.fusionada_en is null
    ) then
        raise exception 'Las líneas no están disponibles para fusionar' using errcode = '22023';
    end if;
    perform public.comprobar_cupo_moderacion(cuenta);
    insert into public.propuestas_fusion(id, usuario_id, origen_id, destino_id)
    values (p_id, cuenta, p_origen, p_destino);
    update public.reportes set propuesta_id = p_id
    where usuario_id = cuenta and linea_id = p_origen and motivo = 'duplicada'
        and propuesta_id is null and estado = 'pendiente';
end;
$$;

-- Serializa la fusión con otras escrituras del catálogo, incluso con clientes anteriores.
create function public.bloquear_catalogo_para_escritura() returns trigger
language plpgsql set search_path = ''
as $$
begin
    perform pg_advisory_xact_lock_shared(6033, 2);
    return null;
end;
$$;
create trigger lineas_bloquear_catalogo before insert or update or delete on public.lineas
    for each statement execute function public.bloquear_catalogo_para_escritura();
create trigger trazas_bloquear_catalogo before insert or update or delete on public.trazas
    for each statement execute function public.bloquear_catalogo_para_escritura();
create trigger fotos_bloquear_catalogo before insert or update or delete on public.fotos_linea
    for each statement execute function public.bloquear_catalogo_para_escritura();

create function public.traza_en_linea_principal() returns trigger
language plpgsql set search_path = ''
as $$
begin
    new.linea_id := public.linea_principal(new.linea_id);
    return new;
end;
$$;
create trigger trazas_linea_principal before insert or update of linea_id on public.trazas
    for each row execute function public.traza_en_linea_principal();

alter table public.fotos_linea alter column cupo drop not null;
create or replace function public.asignar_cupo_foto() returns trigger
language plpgsql set search_path = ''
as $$
begin
    if (select auth.uid()) is distinct from new.usuario_id then
        raise exception 'La cuenta no coincide' using errcode = '42501';
    end if;
    new.linea_id := public.linea_principal(new.linea_id);
    perform pg_advisory_xact_lock(hashtextextended(new.linea_id::text || new.usuario_id::text, 5));
    select f.cupo into new.cupo from public.fotos_linea f where f.id = new.id;
    if found then return new; end if;
    if (select count(*) from public.fotos_linea f where f.linea_id = new.linea_id and f.usuario_id = new.usuario_id) >= 3 then
        raise exception 'Ya hay tres fotos de esta cuenta para la línea' using errcode = '23514';
    end if;
    select n into new.cupo from generate_series(1, 3) n
    where not exists (select 1 from public.fotos_linea f
        where f.linea_id = new.linea_id and f.usuario_id = new.usuario_id and f.cupo = n)
    order by n limit 1;
    return new;
end;
$$;

create or replace function public.votar_vigencia(p_id uuid, p_linea_id uuid, p_usuario_id uuid, p_vigente boolean)
returns table (id uuid, vigente boolean, creado_en timestamptz)
language plpgsql security definer set search_path = ''
as $$
declare
    cuenta uuid := auth.uid();
    linea uuid;
    espera_minima constant interval := interval '3 seconds';
    instante timestamptz;
    actual public.votos%rowtype;
begin
    if cuenta is null or cuenta is distinct from p_usuario_id then
        raise exception 'La cuenta no coincide' using errcode = '42501';
    end if;
    if p_id is null or p_linea_id is null or p_vigente is null then
        raise exception 'Voto incompleto' using errcode = '22023';
    end if;
    perform pg_advisory_xact_lock_shared(6033, 2);
    linea := public.linea_principal(p_linea_id);
    perform pg_advisory_xact_lock(hashtextextended(cuenta::text, 9));
    select v.* into actual from public.votos v where v.usuario_id = cuenta and v.linea_id = linea;
    if found and actual.vigente = p_vigente then
        return query select actual.id, actual.vigente, actual.creado_en;
        return;
    end if;
    instante := clock_timestamp();
    if exists (select 1 from public.votos v where v.usuario_id = cuenta and v.creado_en > instante - espera_minima) then
        raise exception 'Espera tres segundos entre cambios de voto' using errcode = 'PT429';
    end if;
    return query
    insert into public.votos as v (id, linea_id, usuario_id, vigente, creado_en)
    values (p_id, linea, cuenta, p_vigente, instante)
    on conflict (linea_id, usuario_id) do update set vigente = excluded.vigente, creado_en = excluded.creado_en
    returning v.id, v.vigente, v.creado_en;
end;
$$;

create function public.admin_fusionar(p_propuesta_id uuid) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
    propuesta public.propuestas_fusion%rowtype;
    votos_repetidos jsonb;
    trazas_movidas bigint;
    fotos_movidas bigint;
begin
    if not public.es_admin_ruvi() then raise exception 'Se requiere administración' using errcode = '42501'; end if;
    perform pg_advisory_xact_lock(6033, 2);
    select * into propuesta from public.propuestas_fusion where id = p_propuesta_id for update;
    if not found then raise exception 'Propuesta no encontrada' using errcode = '22023'; end if;
    if propuesta.estado = 'aprobada' then return public.linea_principal(propuesta.destino_id); end if;
    if propuesta.estado <> 'pendiente' or not exists (
        select 1 from public.lineas a join public.lineas b on b.id = propuesta.destino_id and b.tipo = a.tipo
        where a.id = propuesta.origen_id and a.fusionada_en is null and b.fusionada_en is null
    ) then raise exception 'La propuesta ya no se puede aprobar' using errcode = '22023'; end if;

    -- En empate se conserva el voto de la línea principal. El original desplazado queda en auditoría.
    with pares as (
        select case when origen.creado_en > destino.creado_en then destino.id else origen.id end as desplazado
        from public.votos origen join public.votos destino using (usuario_id)
        where origen.linea_id = propuesta.origen_id and destino.linea_id = propuesta.destino_id
    ), archivados as (
        delete from public.votos v using pares where v.id = pares.desplazado returning v.*
    )
    select coalesce(jsonb_agg(to_jsonb(archivados)), '[]'::jsonb) into votos_repetidos from archivados;
    update public.votos set linea_id = propuesta.destino_id where linea_id = propuesta.origen_id;
    update public.trazas set linea_id = propuesta.destino_id where linea_id = propuesta.origen_id;
    get diagnostics trazas_movidas = row_count;
    update public.fotos_linea set linea_id = propuesta.destino_id, cupo = null where linea_id = propuesta.origen_id;
    get diagnostics fotos_movidas = row_count;
    update public.lineas set fusionada_en = propuesta.destino_id
    where id = propuesta.origen_id or fusionada_en = propuesta.origen_id;
    update public.propuestas_fusion set estado = 'aprobada' where id = propuesta.id;
    update public.reportes set estado = 'resuelto' where propuesta_id = propuesta.id and estado = 'pendiente';
    insert into public.auditoria_moderacion(administrador_id, accion, objetivo_id, detalle)
    values (auth.uid(), 'fusion', propuesta.id, jsonb_build_object(
        'origen_id', propuesta.origen_id, 'destino_id', propuesta.destino_id,
        'trazas_movidas', trazas_movidas, 'fotos_movidas', fotos_movidas, 'votos_repetidos', votos_repetidos));
    return propuesta.destino_id;
end;
$$;

create function public.admin_resolver_reporte(p_id uuid, p_estado text, p_nota text default null) returns void
language plpgsql security definer set search_path = ''
as $$
begin
    if not public.es_admin_ruvi() then raise exception 'Se requiere administración' using errcode = '42501'; end if;
    if p_estado not in ('resuelto', 'descartado') or p_estado is null then
        raise exception 'Estado de resolución inválido' using errcode = '22023';
    end if;
    update public.reportes set estado = p_estado where id = p_id and estado = 'pendiente';
    if not found then return; end if;
    insert into public.auditoria_moderacion(administrador_id, accion, objetivo_id, detalle)
    values (auth.uid(), 'resolver_reporte', p_id, jsonb_build_object('estado', p_estado, 'nota', p_nota));
end;
$$;

create function public.admin_rechazar_fusion(p_id uuid, p_nota text default null) returns void
language plpgsql security definer set search_path = ''
as $$
begin
    if not public.es_admin_ruvi() then raise exception 'Se requiere administración' using errcode = '42501'; end if;
    update public.propuestas_fusion set estado = 'rechazada' where id = p_id and estado = 'pendiente';
    if not found then return; end if;
    insert into public.auditoria_moderacion(administrador_id, accion, objetivo_id, detalle)
    values (auth.uid(), 'rechazar_fusion', p_id, jsonb_build_object('nota', p_nota));
end;
$$;

create function public.admin_pendientes(p_despues uuid default null, p_clase text default null)
returns table (
    id uuid, clase text, linea text, destino text, motivo text, comentario text, fecha timestamptz
)
language plpgsql stable security invoker set search_path = ''
as $$
begin
    if not public.es_admin_ruvi() then raise exception 'Se requiere administración' using errcode = '42501'; end if;
    return query
    select p.id, p.clase, p.linea, p.destino, p.motivo, p.comentario, p.fecha from (
        select r.id, 'reporte'::text as clase, l.nombre as linea, null::text as destino,
            r.motivo, r.comentario, r.creado_en as fecha
        from public.reportes r join public.lineas l on l.id = r.linea_id where r.estado = 'pendiente'
        union all
        select f.id, 'fusion', a.nombre, b.nombre, null, null, f.creada_en
        from public.propuestas_fusion f join public.lineas a on a.id = f.origen_id
        join public.lineas b on b.id = f.destino_id where f.estado = 'pendiente'
    ) p where p_despues is null or (p.id, p.clase) > (p_despues, p_clase)
    order by p.id, p.clase limit 100;
end;
$$;
revoke execute on function public.admin_pendientes(uuid, text) from public, anon, authenticated;
grant execute on function public.admin_pendientes(uuid, text) to authenticated;

create function public.catalogo_de_linea(p_linea_id uuid)
returns table (id uuid, nombre text, tipo text, tarifa numeric)
language sql stable security invoker set search_path = ''
as $$
    select l.id, l.nombre, l.tipo, l.tarifa from public.lineas l where l.id = public.linea_principal(p_linea_id)
$$;

create function public.candidatas_de_fusion(p_linea_id uuid)
returns table (id uuid, nombre text, distancia_m double precision, geom jsonb)
language sql stable security invoker set search_path = ''
as $$
    with origen as (
        select l.nombre, l.tipo, t.geom
        from public.lineas l join public.trazas t on t.linea_id = l.id
        where l.id = p_linea_id and l.fusionada_en is null
    ), cercanas as (
        select distinct on (l.id) l.id, l.nombre, t.geom,
            extensions.st_distance(t.geom::extensions.geography, o.geom::extensions.geography) as distancia,
            lower(btrim(l.nombre)) = lower(btrim(o.nombre)) as mismo_nombre
        from origen o join public.trazas t on t.geom operator(extensions.&&) extensions.st_expand(o.geom, 0.02)
        join public.lineas l on l.id = t.linea_id and l.tipo = o.tipo
        where l.id <> p_linea_id and l.fusionada_en is null
            and extensions.st_dwithin(t.geom::extensions.geography, o.geom::extensions.geography, 1200)
        order by l.id, distancia, t.id
    )
    select c.id, c.nombre, c.distancia, extensions.st_asgeojson(c.geom)::jsonb
    from cercanas c order by c.mismo_nombre desc, c.distancia, c.nombre, c.id limit 30
$$;

create or replace function public.trazas_de_linea(p_linea_id uuid, p_despues uuid, p_maximo integer)
returns table (id uuid, geom jsonb, distancia_m double precision, sentido text)
language sql stable security invoker set search_path = ''
as $$
    select t.id, extensions.st_asgeojson(t.geom)::jsonb, t.distancia_m, t.sentido
    from public.trazas t
    where t.linea_id = public.linea_principal(p_linea_id) and (p_despues is null or t.id > p_despues)
    order by t.id limit greatest(1, least(p_maximo, 100))
$$;

revoke execute on function public.bloquear_catalogo_para_escritura(), public.traza_en_linea_principal()
    from public, anon, authenticated;
revoke execute on function public.catalogo_de_linea(uuid), public.candidatas_de_fusion(uuid)
    from public, anon, authenticated;
grant execute on function public.catalogo_de_linea(uuid), public.candidatas_de_fusion(uuid) to anon, authenticated;

revoke execute on function public.enviar_reporte(uuid, uuid, uuid, text, uuid, text, text),
    public.proponer_fusion(uuid, uuid, uuid, uuid), public.admin_fusionar(uuid),
    public.admin_resolver_reporte(uuid, text, text), public.admin_rechazar_fusion(uuid, text)
    from public, anon, authenticated;
grant execute on function public.enviar_reporte(uuid, uuid, uuid, text, uuid, text, text),
    public.proponer_fusion(uuid, uuid, uuid, uuid), public.admin_fusionar(uuid),
    public.admin_resolver_reporte(uuid, text, text), public.admin_rechazar_fusion(uuid, text)
    to authenticated;

commit;
