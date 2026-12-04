-- Ejecutar con psql -X -v ON_ERROR_STOP=1 en una base local de pruebas
-- con todas las migraciones instaladas. No deja filas de prueba.
begin;
set local plpgsql.check_asserts = on;

insert into auth.users (id) values
    ('84000000-0000-4000-8000-000000000001'),
    ('84000000-0000-4000-8000-000000000002');

create function pg_temp.subir(
    traza uuid, metros double precision default 400, segundos bigint default 180,
    puntos jsonb default '[[-75.731,-14.067],[-75.728,-14.065]]',
    linea uuid default '84000000-0000-4000-8000-000000000010',
    tarifa numeric default 1.50
) returns void language sql as $$
    select public.subir_traza(
        p_usuario_id => auth.uid(), p_traza_id => traza, p_linea_id => linea,
        p_nombre => 'Combi de prueba local', p_tipo => 'combi', p_tarifa => tarifa,
        p_sentido => 'ida', p_distancia_m => metros, p_duracion_s => segundos, p_puntos => puntos
    )
$$;

set local role authenticated;
set local request.jwt.claim.sub = '84000000-0000-4000-8000-000000000001';
do $$
declare
    primera constant uuid := '84000000-0000-4000-8000-000000000011';
    puntos_tope jsonb;
    espera text;
begin
    assert not has_table_privilege('public.trazas', 'INSERT, UPDATE, DELETE, TRUNCATE');
    assert not has_any_column_privilege('public.trazas', 'INSERT, UPDATE');
    assert not has_schema_privilege('ruvi_privado', 'USAGE');
    assert not has_function_privilege('anon',
        'public.subir_traza(uuid,uuid,uuid,text,text,numeric,text,double precision,bigint,jsonb)', 'EXECUTE');
    begin
        perform public.subir_traza(
            '84000000-0000-4000-8000-000000000002', primera,
            '84000000-0000-4000-8000-000000000010', 'Combi de prueba local',
            'combi', 1.50, 'ida', 400, 180, '[[-75.731,-14.067],[-75.728,-14.065]]'
        );
        raise exception 'Se aceptó publicar como otra cuenta';
    exception when insufficient_privilege then null; end;

    select jsonb_agg(jsonb_build_array(-75.731 + n * 0.000001, -14.067) order by n)
    into puntos_tope from generate_series(1, 2500) n;

    begin
        perform pg_temp.subir(primera, puntos => puntos_tope || '[[-75.728,-14.065]]'::jsonb);
        raise exception 'Se aceptaron 2501 puntos';
    exception when sqlstate '22023' then null; end;
    begin
        perform pg_temp.subir(primera, metros => 60001);
        raise exception 'Se excedió la distancia';
    exception when sqlstate '22023' then null; end;
    begin
        perform pg_temp.subir(primera, metros => 'NaN');
        raise exception 'Se aceptó NaN';
    exception when sqlstate '22023' then null; end;
    begin
        perform pg_temp.subir(primera, segundos => 14401);
        raise exception 'Se excedió la duración';
    exception when sqlstate '22023' then null; end;
    begin
        perform pg_temp.subir(primera, puntos => '[[-75.731,-14.067],{}]');
        raise exception 'Se aceptó una coordenada mal formada';
    exception when sqlstate '22023' then null; end;

    perform pg_temp.subir(primera, 60000, 14400, puntos_tope);
    assert (select extensions.st_npoints(geom) from public.trazas where id = primera) = 2500;
    assert (select distancia_m = 60000 and duracion_s = 14400 from public.trazas where id = primera);
    perform pg_temp.subir(primera, 60000, 14400, puntos_tope); -- respuesta perdida
    begin
        perform pg_temp.subir(gen_random_uuid(), tarifa => -1);
        raise exception 'Se aceptó una tarifa inválida';
    exception when check_violation then null; end;
    for n in 1..11 loop
        perform pg_temp.subir(gen_random_uuid());
    end loop;
    perform pg_temp.subir(primera, 60000, 14400, puntos_tope); -- el cupo ya está lleno
    begin
        perform pg_temp.subir(primera, 59999, 14400, puntos_tope);
        raise exception 'Un cambio sobre el mismo UUID eludió la cuota';
    exception when sqlstate 'PT429' then
        get stacked diagnostics espera = pg_exception_detail;
        assert espera::integer between 1 and 3600;
    end;
    perform public.borrar_traza(auth.uid(), primera);
    begin
        perform pg_temp.subir(primera);
        raise exception 'La traza borrada reapareció';
    exception when sqlstate '22023' then null; end;
    begin
        perform pg_temp.subir(gen_random_uuid());
        raise exception 'Borrar liberó un cupo';
    exception when sqlstate 'PT429' then null; end;
end;
$$;

set local request.jwt.claim.sub = '84000000-0000-4000-8000-000000000002';
select pg_temp.subir('84000000-0000-4000-8000-000000000012', tarifa => 9);
do $$
begin
    assert (select tarifa from public.lineas where id = '84000000-0000-4000-8000-000000000010') = 1.50;
    begin
        perform pg_temp.subir((select id from public.trazas
                              where usuario_id = '84000000-0000-4000-8000-000000000001' limit 1));
        raise exception 'Se aceptó editar la traza de otra cuenta';
    exception when insufficient_privilege then null; end;
end;
$$;

reset role;
do $$
begin
    update public.trazas set linea_id = linea_id where id = '84000000-0000-4000-8000-000000000012';
    assert found;
    begin
        update public.trazas set duracion_s = 14401 where id = '84000000-0000-4000-8000-000000000012';
        raise exception 'La escritura administrativa no respetó el máximo de duración';
    exception when check_violation then null; end;
end;
$$;
update ruvi_privado.cupo_subida_trazas
set subidas = array_fill(clock_timestamp() - interval '1 hour', array[12])
where usuario_id = '84000000-0000-4000-8000-000000000001';
set local role authenticated;
set local request.jwt.claim.sub = '84000000-0000-4000-8000-000000000001';
select pg_temp.subir(gen_random_uuid());

reset role;
select * from public.preparar_baja_cuenta('84000000-0000-4000-8000-000000000001');
select public.finalizar_baja_cuenta('84000000-0000-4000-8000-000000000001', gen_random_uuid());
do $$
begin
    assert not exists (select 1 from ruvi_privado.cupo_subida_trazas
                       where usuario_id = '84000000-0000-4000-8000-000000000001');
    assert exists (select 1 from public.trazas where id = '84000000-0000-4000-8000-000000000012');
    assert (select count(*) from pg_constraint where conrelid = 'public.trazas'::regclass
            and convalidated and conname in (
                'trazas_maximo_puntos', 'trazas_maxima_distancia', 'trazas_maxima_duracion'
            )) = 3;
end;
$$;
rollback;
