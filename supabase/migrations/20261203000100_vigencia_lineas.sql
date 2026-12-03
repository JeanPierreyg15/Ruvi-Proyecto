begin;

drop policy votos_leer on public.votos;
create policy votos_leer on public.votos for select to authenticated
    using ((select auth.uid()) = usuario_id);
-- Las escrituras pasan por la RPC para que no se pueda saltar la espera ni fijar la fecha.
revoke all on public.votos from public, anon, authenticated;
grant select on public.votos to authenticated;
create index votos_linea_fecha_idx on public.votos (linea_id, creado_en);
create index votos_usuario_fecha_idx on public.votos (usuario_id, creado_en desc);

create function public.votar_vigencia(p_id uuid, p_linea_id uuid, p_usuario_id uuid, p_vigente boolean)
returns table (id uuid, vigente boolean, creado_en timestamptz)
language plpgsql security definer set search_path = ''
as $$
declare
    cuenta uuid := auth.uid();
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

    perform pg_advisory_xact_lock(hashtextextended(cuenta::text, 9));
    select v.* into actual from public.votos v where v.usuario_id = cuenta and v.linea_id = p_linea_id;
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
    values (p_id, p_linea_id, cuenta, p_vigente, instante)
    on conflict (linea_id, usuario_id) do update
        set vigente = excluded.vigente, creado_en = excluded.creado_en
    returning v.id, v.vigente, v.creado_en;
end;
$$;

create function public.vigencia_de_lineas(p_lineas uuid[])
returns table (
    linea_id uuid, cantidad bigint, favorables bigint, ultimo_voto timestamptz,
    valido_hasta timestamptz, estado text, minimo_votos integer, porcentaje_minimo integer, ventana_dias integer
)
language plpgsql stable security definer set search_path = ''
as $$
declare
    dias constant integer := 90;
    minimo constant integer := 2;
    porcentaje constant integer := 60;
    ventana constant interval := dias * interval '24 hours';
begin
    if coalesce(cardinality(p_lineas), 0) > 100 then
        raise exception 'Se permiten hasta cien líneas por consulta' using errcode = '22023';
    end if;
    return query
    select l.id, count(v.id), count(v.id) filter (where v.vigente), max(v.creado_en),
        min(v.creado_en) + ventana,
        case when count(v.id) < minimo then 'sin_confirmar'
             when count(v.id) filter (where v.vigente) * 100 >= count(v.id) * porcentaje then 'vigente'
             else 'dudosa' end,
        minimo, porcentaje, dias
    from public.lineas l
    left join public.votos v on v.linea_id = l.id
        and v.creado_en > statement_timestamp() - ventana and v.creado_en <= statement_timestamp()
    where l.id = any(p_lineas)
    group by l.id;
end;
$$;

create function public.trazas_de_linea(p_linea_id uuid, p_despues uuid, p_maximo integer)
returns table (id uuid, geom jsonb, distancia_m double precision, sentido text)
language sql stable security invoker set search_path = ''
as $$
    select t.id, extensions.st_asgeojson(t.geom)::jsonb, t.distancia_m, t.sentido
    from public.trazas t
    where t.linea_id = p_linea_id and (p_despues is null or t.id > p_despues)
    order by t.id limit greatest(1, least(p_maximo, 100))
$$;

revoke execute on function public.votar_vigencia(uuid, uuid, uuid, boolean),
    public.vigencia_de_lineas(uuid[]), public.trazas_de_linea(uuid, uuid, integer)
    from public, anon, authenticated;
grant execute on function public.votar_vigencia(uuid, uuid, uuid, boolean) to authenticated;
grant execute on function public.vigencia_de_lineas(uuid[]), public.trazas_de_linea(uuid, uuid, integer)
    to anon, authenticated;

commit;
