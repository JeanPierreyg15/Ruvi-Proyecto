begin;

create table public.perfiles (
    id uuid primary key references auth.users (id) on delete cascade,
    nombre text not null check (char_length(btrim(nombre)) between 1 and 80),
    creado_en timestamptz not null default now()
);

create table public.lineas (
    id uuid primary key,
    nombre text not null check (char_length(btrim(nombre)) > 0),
    tipo text not null check (tipo in ('micro', 'combi', 'colectivo')),
    color text check (color ~ '^#[0-9A-Fa-f]{6}$'),
    tarifa numeric(10, 2) not null default 0 check (tarifa >= 0 and tarifa <> 'NaN'::numeric),
    ciudad text not null default 'Ica' check (char_length(btrim(ciudad)) > 0),
    -- NULL se reserva para el catálogo de ejemplo y líneas cuyo autor fue eliminado.
    creado_por uuid references auth.users (id) on delete set null,
    creado_en timestamptz not null default now()
);

create table public.trazas (
    id uuid primary key,
    -- El creador de una línea no puede borrar en cascada aportes de terceros.
    linea_id uuid not null references public.lineas (id) on delete restrict,
    -- Solo el editor administrativo puede cargar trazas de ejemplo sin usuario.
    usuario_id uuid references auth.users (id) on delete cascade,
    geom extensions.geometry(LineString, 4326) not null,
    distancia_m double precision not null check (distancia_m >= 0 and distancia_m < 'Infinity'::float8),
    duracion_s bigint not null check (duracion_s >= 0),
    grabada_en timestamptz not null default now(),
    check (extensions.st_npoints(geom) >= 2)
);

create table public.votos (
    id uuid primary key,
    linea_id uuid not null references public.lineas (id) on delete restrict,
    usuario_id uuid not null references auth.users (id) on delete cascade,
    vigente boolean not null,
    creado_en timestamptz not null default now(),
    unique (usuario_id, linea_id)
);

create index lineas_creado_por_idx on public.lineas (creado_por);
create index trazas_linea_id_idx on public.trazas (linea_id);
create index trazas_usuario_id_idx on public.trazas (usuario_id);
create index trazas_geom_gist on public.trazas using gist (geom);
create index votos_linea_id_idx on public.votos (linea_id);

alter table public.perfiles enable row level security;
alter table public.lineas enable row level security;
alter table public.trazas enable row level security;
alter table public.votos enable row level security;

revoke all on table public.perfiles, public.lineas, public.trazas, public.votos
    from public, anon, authenticated;
grant select on table public.perfiles, public.lineas, public.trazas, public.votos
    to anon, authenticated;
grant insert, update, delete on table public.perfiles, public.lineas, public.trazas, public.votos
    to authenticated;

create policy perfiles_leer on public.perfiles for select to anon, authenticated using (true);
create policy perfiles_insertar on public.perfiles for insert to authenticated
    with check ((select auth.uid()) = id);
create policy perfiles_actualizar on public.perfiles for update to authenticated
    using ((select auth.uid()) = id) with check ((select auth.uid()) = id);
create policy perfiles_eliminar on public.perfiles for delete to authenticated
    using ((select auth.uid()) = id);

create policy lineas_leer on public.lineas for select to anon, authenticated using (true);
create policy lineas_insertar on public.lineas for insert to authenticated
    with check ((select auth.uid()) = creado_por);
create policy lineas_actualizar on public.lineas for update to authenticated
    using ((select auth.uid()) = creado_por) with check ((select auth.uid()) = creado_por);
create policy lineas_eliminar on public.lineas for delete to authenticated
    using ((select auth.uid()) = creado_por);

create policy trazas_leer on public.trazas for select to anon, authenticated using (true);
create policy trazas_insertar on public.trazas for insert to authenticated
    with check ((select auth.uid()) = usuario_id);
create policy trazas_actualizar on public.trazas for update to authenticated
    using ((select auth.uid()) = usuario_id) with check ((select auth.uid()) = usuario_id);
create policy trazas_eliminar on public.trazas for delete to authenticated
    using ((select auth.uid()) = usuario_id);

create policy votos_leer on public.votos for select to anon, authenticated using (true);
create policy votos_insertar on public.votos for insert to authenticated
    with check ((select auth.uid()) = usuario_id);
create policy votos_actualizar on public.votos for update to authenticated
    using ((select auth.uid()) = usuario_id) with check ((select auth.uid()) = usuario_id);
create policy votos_eliminar on public.votos for delete to authenticated
    using ((select auth.uid()) = usuario_id);

commit;
