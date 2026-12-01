-- Datos ficticios de prueba. Ejecutar como administrador en un proyecto de desarrollo.
begin;

insert into public.lineas (id, nombre, tipo, color, tarifa, ciudad)
values
    ('81000000-0000-4000-8000-000000000001', 'Demo Centro', 'combi', '#934400', 1.50, 'Ica'),
    ('81000000-0000-4000-8000-000000000002', 'Demo San Joaquín', 'micro', '#0066A1', 2.00, 'Ica')
on conflict (id) do nothing;

with recorridos (id, linea_id, geom, duracion_s) as (
    values
        ('82000000-0000-4000-8000-000000000001'::uuid, '81000000-0000-4000-8000-000000000001'::uuid,
         extensions.st_geomfromtext('LINESTRING(-75.7307 -14.0678,-75.7290 -14.0664,-75.7273 -14.0658)', 4326), 240),
        ('82000000-0000-4000-8000-000000000002'::uuid, '81000000-0000-4000-8000-000000000002'::uuid,
         extensions.st_geomfromtext('LINESTRING(-75.7417 -14.0629,-75.7382 -14.0634,-75.7332 -14.0650)', 4326), 390)
)
insert into public.trazas (id, linea_id, geom, distancia_m, duracion_s)
select id, linea_id, geom, extensions.st_length(geom::extensions.geography), duracion_s
from recorridos
on conflict (id) do nothing;

commit;
