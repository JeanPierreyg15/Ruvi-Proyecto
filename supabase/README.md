# Esquema de Ruvi en Supabase

El proyecto de Supabase ya debe existir. Para estos pasos solo necesitas el Dashboard; no necesitas pegar claves en el SQL Editor ni instalar la CLI.

## Aplicar las migraciones

1. Abre el proyecto correcto en el **Dashboard de Supabase**. Si vas a cargar los datos ficticios, usa un proyecto de desarrollo.
2. En la barra lateral, entra a **SQL Editor → New query**. Abre el primer archivo de la tabla de abajo en el repositorio, copia todo su contenido al editor y pulsa **Run**. Si aparece un error, detente antes de aplicar el siguiente archivo. Cada migración está dentro de una transacción.
3. Abre una consulta nueva y repite el proceso para cada archivo, en este orden:

   | Orden | Archivo | Qué instala |
   |---|---|---|
   | 1 | [`20261201000100_postgis.sql`](migrations/20261201000100_postgis.sql) | Extensión PostGIS en `extensions`. |
   | 2 | [`20261201000200_tablas_y_rls.sql`](migrations/20261201000200_tablas_y_rls.sql) | `perfiles`, `lineas`, `trazas`, `votos`, índices y políticas de acceso. |
   | 3 | [`20261201000300_perfil_al_registrarse.sql`](migrations/20261201000300_perfil_al_registrarse.sql) | Perfil automático para cada alta en Auth y perfiles para las cuentas anteriores. |
   | 4 | [`20261201000400_trazas_en_recuadro.sql`](migrations/20261201000400_trazas_en_recuadro.sql) | RPC `trazas_en_recuadro`, con geometría en GeoJSON. |
   | 5 | [`20261201000500_sentido_de_traza.sql`](migrations/20261201000500_sentido_de_traza.sql) | Sentido opcional en trazas y en el resultado de la RPC. |
   | 6 | [`20261201000600_sincronizar_trazas.sql`](migrations/20261201000600_sincronizar_trazas.sql) | RPC `subir_traza` y `borrar_traza`, más el registro de borrados. Si ya aplicaste hasta la 5, ejecuta solo la 6 para B4a. |
   | 7 | [`20261201000700_descargar_trazas.sql`](migrations/20261201000700_descargar_trazas.sql) | Lectura paginada y simplificada del recuadro, y cursor público de borrados. Si ya aplicaste hasta la 6, ejecuta solo la 7 para B4b. |
   | 8 | [`20261202000100_fotos_linea.sql`](migrations/20261202000100_fotos_linea.sql) | Bucket de las fotos, catálogo y cupos por línea y usuario. Si ya aplicaste hasta la 7, ejecuta solo la 8 para B5. |
   | 9 | [`20261203000100_vigencia_lineas.sql`](migrations/20261203000100_vigencia_lineas.sql) | Voto privado por cuenta y línea, agregados públicos y trazas por línea. Si ya aplicaste hasta la 8, ejecuta solo la 9 para C1. |
   | 10 | [`20261203000200_moderacion.sql`](migrations/20261203000200_moderacion.sql) | Reportes, propuestas de fusión y auditoría privada. Si ya aplicaste hasta la 9, ejecuta solo la 10 para C2. |
   | 11 | [`20261203000300_baja_cuenta.sql`](migrations/20261203000300_baja_cuenta.sql) | Baja de cuenta, comprobantes sin identificación y bloqueo de nuevas subidas de fotos durante la baja. Si ya aplicaste la 10, ejecuta solo la 11 para C3. |

4. Opcional en desarrollo: ejecuta [`seed.sql`](seed.sql) de la misma forma. Agrega dos líneas y dos recorridos **ficticios** en Ica. El seed se puede repetir sin duplicar esas filas. Los ejemplos no tienen dueño y solo se editan como administrador.

Si el primer archivo indica que PostGIS existe en otro esquema, no lo desinstales: puede tener dependencias. Consulta la [guía de PostGIS de Supabase](https://supabase.com/docs/guides/database/extensions/postgis#moving-postgis-to-a-different-schema) antes de seguir. Si las tablas de Ruvi ya existen, revisa el historial antes de ejecutar: las migraciones no sobrescriben tablas.

El SQL Editor no registra estos archivos en el historial de la CLI. Si más adelante administras este mismo proyecto con `supabase db push`, registra primero las versiones aplicadas con [`supabase migration repair`](https://supabase.com/docs/reference/cli/supabase-migration-repair).

## C3: activar y comprobar la baja de cuenta

1. Aplica la migración 11 en un proyecto de pruebas. Despliega `eliminar-cuenta` desde la raíz:
   `supabase functions deploy eliminar-cuenta --project-ref <referencia> --no-verify-jwt`.
   El formulario público no tiene sesión; la función verifica las credenciales directamente con Auth
   antes de usar la clave de servidor suministrada por Supabase. No añadas esa clave a la app o al sitio.
2. Publica una copia de [`web/privacidad.html`](web/privacidad.html) en un sitio HTTPS. En la copia,
   reemplaza las dos apariciones de `https://eliminar-cuenta.example.invalid/functions/v1/eliminar-cuenta`
   por la URL HTTPS de la función desplegada y
   `CORREO_DE_CONTACTO_PRIVADO` por un buzón atendido por el responsable de Ruvi. Verifica las políticas
   de retención del proyecto (copias de seguridad y registros del proveedor) e incorpora los plazos que
   apliquen a los avisos antes de distribuir la app. Usa la página como URL de privacidad y
   su ancla `#eliminar-cuenta` para la solicitud de baja de la ficha de Google Play.
3. Con dos cuentas **desechables**, publica recorridos, fotos, votos y reportes. En el emulador,
   desde **Ajustes → Cuenta → Eliminar cuenta**, prueba Cancelar, una contraseña incorrecta y modo avión.
   Confirma luego con la contraseña válida. Comprueba el modo invitado, que la cuenta y sus aportes
   ya no estén en Supabase, que la URL pública de la foto no se pueda consultar tras expirar su caché
   y que la otra cuenta y los recorridos que aportó a la misma línea se conserven. En su mapa, pulsa
   **Actualizar mapa** para comprobar que el registro de borrados quita la traza retirada.
4. Repite con el formulario web desde un navegador sin sesión y con otra cuenta desechable.

La baja conserva las líneas comunitarias sin autor, quita los votos de la cuenta de los archivos de
fusión y marca los UUID de sus recorridos borrados para que desaparezcan de las cachés. Storage se
limpia mediante su API antes de retirar Auth. Si hay un fallo en ese paso, vuelve a confirmar con
la misma cuenta para continuar; sus nuevas subidas de fotos ya estarán bloqueadas. Si el servidor
completó la baja pero Android perdió la respuesta, Ruvi usa un comprobante aleatorio para terminar
de limpiar los datos locales al volver a conectarse, sin guardar la contraseña.

## Verificar RLS y los datos

En una consulta nueva del SQL Editor, ejecuta:

```sql
select tablename, rowsecurity as rls_activo
from pg_catalog.pg_tables
where schemaname = 'public'
  and tablename in ('perfiles', 'lineas', 'trazas', 'votos')
order by tablename;

select tablename, policyname, cmd, roles
from pg_catalog.pg_policies
where schemaname = 'public'
  and tablename in ('perfiles', 'lineas', 'trazas', 'votos')
order by tablename, cmd;
```

La primera consulta debe devolver cuatro filas con `rls_activo = true`. La segunda muestra las políticas vigentes. Desde C1 los votos se leen solo por dueño y se escriben por RPC; desde C2 los perfiles se leen solo por dueño. Los dueños se comprueban con `auth.uid()`: contra `id` en perfiles, `creado_por` en líneas y `usuario_id` en trazas y votos.

El rol administrativo del SQL Editor puede saltarse RLS. Para probar la lectura pública como visitante y el recuadro de Ica:

```sql
begin;
set local role anon;
select id, nombre from public.lineas where ciudad = 'Ica';
select id, linea_id, geom, sentido from public.trazas_en_recuadro(-75.75, -14.09, -75.71, -14.05);
select has_table_privilege(current_user, 'public.lineas', 'INSERT') as anon_puede_insertar;
rollback;
```

## C2: reportes y fusión de duplicados

Aplica [`20261203000200_moderacion.sql`](migrations/20261203000200_moderacion.sql) después de la migración 9. El APK se instala encima de C1; SQLite aplica `6.sqm` al abrir la app.

Cada cuenta puede enviar **cinco solicitudes nuevas por día UTC**, entre reportes y propuestas. Un reenvío con el mismo UUID no consume cupo. Solo se admite un reporte por cuenta y contenido; el comentario es opcional y admite hasta 280 caracteres. Un reporte por duplicado y una propuesta pendiente de la misma cuenta sobre la misma línea de origen se vinculan aunque lleguen en distinto orden. El envío queda en cola si no hay conexión. El servidor valida la cuenta, el cupo y la unicidad; la cola reintenta un rechazo por cupo al comenzar el siguiente día UTC.

Reportes y propuestas son visibles para su autor y la administración. Las cuentas invitadas no pueden leerlos. **Ajustes → Moderación → Revisar pendientes** es de solo lectura; el servidor comprueba `es_admin` al cargar cada página. Reportar o proponer no cambia la visibilidad ni modifica las líneas.

### Nombrar a una cuenta administradora

En **Authentication → Users**, copia el **User UID** de la cuenta. En una consulta nueva del **SQL Editor** con el rol predeterminado, sustituye `UUID-ADMIN` por ese ID y comprueba que el `UPDATE` devuelve una fila:

```sql
update public.perfiles set es_admin = true
where id = 'UUID-ADMIN'::uuid
returning id, es_admin;
```

Para retirar el permiso, repite con `es_admin = false`. La app no tiene permiso para modificar esa columna.

### Revisar y resolver desde SQL Editor

En el SQL Editor, ejecuta las RPC bajo el rol `authenticated` identificando a la cuenta administradora. Sustituye los UUID y ejecuta **una sola** de las acciones comentadas cuando hayas revisado el caso. `resuelto` y `descartado` cierran el reporte; no borran el contenido.

```sql
begin;
set local role authenticated;
set local request.jwt.claim.sub = 'UUID-ADMIN';
select * from public.reportes where estado = 'pendiente' order by creado_en;
select * from public.propuestas_fusion where estado = 'pendiente' order by creada_en;
-- select public.admin_resolver_reporte('UUID-REPORTE', 'resuelto', 'Nota de revisión');
-- select public.admin_resolver_reporte('UUID-REPORTE', 'descartado', 'Nota de revisión');
-- select public.admin_rechazar_fusion('UUID-PROPUESTA', 'Nota de revisión');
-- select public.admin_fusionar('UUID-PROPUESTA');
commit;
```

La fusión reasigna trazas, fotos y votos a la línea de destino en una transacción. Conserva los UUID de las trazas y fotos, y las rutas de Storage. Las fotos existentes se conservan aunque el total por cuenta supere tres; no se admiten nuevas hasta que haya menos de tres. Si una cuenta votó en ambas líneas, queda activo su voto más reciente (en empate, el de destino) y el otro queda en **auditoría privada**. El ID absorbido redirige al destino, de modo que las subidas atrasadas no recrean el duplicado.

### Prueba de C2 con dos cuentas

1. Prepara dos líneas de prueba cercanas, del mismo tipo y con al menos un recorrido publicado cada una. Vota con A en ambas (separa los cambios por tres segundos); añade una foto de prueba en la línea que vas a absorber. Anota los UUID de trazas, fotos y votos para compararlos tras la fusión.
2. Con **A**, abre la línea a absorber, repórtala como **Duplicada** y luego usa **Proponer fusión** para elegir el destino. Comprueba la vista previa y **Mis solicitudes**. Repite el reporte para verificar el rechazo por duplicado. Con B puedes probar **Reportar foto** sobre la foto ajena. Para probar la cola, guarda una solicitud en modo avión y vuelve a conectarte con la misma cuenta.
3. Antes de promover a **B**, ejecuta el bloque siguiente. Las consultas de A deben devolver cero filas y las RPC administrativas deben estar restringidas. El bloque comprueba la denegación de fusión sin ejecutar cambios permanentes:

```sql
begin;
set local role authenticated;
set local request.jwt.claim.sub = 'UUID-B';
select id from public.reportes where usuario_id = 'UUID-A'::uuid;
select id from public.propuestas_fusion where usuario_id = 'UUID-A'::uuid;
do $$
begin
    perform public.admin_fusionar('UUID-PROPUESTA'::uuid);
    raise exception 'La fusión no debió estar autorizada';
exception when insufficient_privilege then
    raise notice 'Fusión denegada para la cuenta normal';
end;
$$;
rollback;
```

4. Promueve **B**, vuelve a **Ajustes** en Ruvi y comprueba que aparece **Moderación**. Ejecuta `admin_fusionar` desde el SQL Editor con el UUID de B. Comprueba que se devuelve el destino, que la propuesta queda `aprobada` y que el reporte vinculado queda `resuelto`. Repetir la misma aprobación debe devolver el mismo destino sin duplicar la auditoría.
5. Comprueba los datos con estas consultas y verifica que las fotos siguen descargando desde la galería del destino. En el mapa, pulsa **Actualizar mapa** y abre el destino.

```sql
select id, linea_id from public.trazas
where linea_id in ('UUID-ORIGEN', 'UUID-DESTINO');
select id, linea_id, ruta_storage, publicada from public.fotos_linea
where linea_id in ('UUID-ORIGEN', 'UUID-DESTINO');
select id, linea_id, usuario_id, vigente, creado_en from public.votos
where linea_id in ('UUID-ORIGEN', 'UUID-DESTINO');
select accion, detalle from public.auditoria_moderacion
where objetivo_id = 'UUID-PROPUESTA'::uuid;
select id, fusionada_en from public.lineas where id = 'UUID-ORIGEN'::uuid;
```

Para probar el cupo, usa una cuenta de prueba sin envíos previos del día y seis contenidos distintos, o combina reportes con propuestas. Los cinco primeros deben enviarse; el sexto debe quedar pendiente de reintento por cupo. No uses líneas reales para la prueba de fusión.

## Comprobar el catálogo y la propiedad de aportes

Con el seed y la consulta pública de [verificación de RLS](#verificar-rls-y-los-datos) deben aparecer las dos líneas y trazas de ejemplo, y `anon_puede_insertar` debe ser `false`. La RPC recibe `oeste, sur, este, norte` en grados WGS84. Devuelve trazas completas que intersectan el recuadro, incluso si solo un segmento lo cruza. El sentido puede ser `ida` (por defecto), `vuelta`, `circular` o `NULL`.

Para comprobar el alta automática, crea una cuenta de prueba en **Authentication → Users** y comprueba en **Table Editor → perfiles** que aparece una fila con el mismo UUID. El trigger nunca copia el correo. Para probar RLS con dos cuentas, sustituye los UUID en este bloque por los de tus dos cuentas de prueba:

```sql
begin;
set local role authenticated;
set local request.jwt.claim.sub = 'UUID-DE-LA-PRIMERA-CUENTA';
-- Debe devolver una fila; rollback deja el nombre original.
update public.perfiles set nombre = 'Prueba del dueño'
where id = 'UUID-DE-LA-PRIMERA-CUENTA' returning id;
-- Debe devolver cero filas.
update public.perfiles set nombre = 'Prueba ajena'
where id = 'UUID-DE-LA-SEGUNDA-CUENTA' returning id;
rollback;
```

Una línea con trazas o votos asociados no se puede borrar directamente: así el dueño de la línea no puede borrar aportes de otras personas en cascada.

Para probar un aporte de otra persona, usa los mismos dos UUID de prueba. La segunda cuenta debe poder aportar su traza sin poder cambiar la tarifa de la línea:

```sql
begin;
set local role authenticated;
set local request.jwt.claim.sub = 'UUID-DE-LA-PRIMERA-CUENTA';
insert into public.lineas (id, nombre, tipo, tarifa, creado_por)
values ('83000000-0000-4000-8000-000000000001', 'Línea de prueba RLS', 'combi', 1.50, auth.uid());

set local request.jwt.claim.sub = 'UUID-DE-LA-SEGUNDA-CUENTA';
-- La RPC debe completar la subida y conservar la tarifa de la primera cuenta.
select public.subir_traza(
    auth.uid(), gen_random_uuid(), '83000000-0000-4000-8000-000000000001',
    'Línea de prueba RLS', 'combi', 3.00, 'ida', 400, 180,
    '[[-75.731,-14.067],[-75.728,-14.065]]'::jsonb
);
select tarifa from public.lineas where id = '83000000-0000-4000-8000-000000000001'; -- 1.50

-- Debe devolver cero filas.
update public.lineas set tarifa = 3.00
where id = '83000000-0000-4000-8000-000000000001' returning id;
rollback;
```

## Configuración de la app

`local.properties.example` muestra `SUPABASE_URL` y `SUPABASE_PUBLISHABLE_KEY` vacías. Pon los valores reales solo en el `local.properties` ignorado por Git. La **publishable key** identifica al cliente público; las políticas de la base controlan el acceso. La clave secreta nunca va en Android.

## Comprobar B4a

1. Instala el APK encima de B3. Como invitado, graba y guarda una ruta con un nombre de prueba. En **Mis rutas** debe aparecer **Solo en este teléfono**, y aún no habrá filas para esa ruta en Supabase.
2. En **Ajustes → Cuenta**, inicia sesión con conexión. La ruta debe pasar a **Subida** (el estado **Subiendo…** puede ser breve). En **Table Editor → lineas** debe aparecer una fila con el nombre, tipo, tarifa y `creado_por` de la cuenta. En **trazas** debe aparecer una fila con `linea_id` igual al UUID de la línea, `usuario_id` igual al UUID de la cuenta, `geom` como `LineString` de SRID 4326, `distancia_m`, `duracion_s` y el sentido elegido. `grabada_en` se genera en el servidor al crear la fila. La subida no incluye tiempos ni precisión de cada punto.
3. Con la misma sesión, activa modo avión y apaga el Wi‑Fi. Guarda otro recorrido de esa línea: debe quedar local y subirse al recuperar conexión. En Supabase habrá dos trazas y una sola línea, aunque una solicitud se reintente.
4. Vuelve a activar modo avión con Wi‑Fi apagado. Abre una traza subida y confirma **Eliminar recorrido**. Debe salir del mapa local y figurar como **Borrado pendiente** en **Mis rutas**. Mientras no haya conexión, su fila sigue en `trazas`. Al reconectar con la misma cuenta, desaparece de ambos sitios; `lineas` conserva la línea y `trazas_borradas` registra el par `usuario_id`/`traza_id` que impide que una subida atrasada la recree. Comprueba que el otro recorrido sigue disponible. Con otra cuenta, Ruvi no ofrece borrar el recorrido de la primera.

## Comprobar B4b

1. Ejecuta la migración 7 e instala el APK encima de B4a. Con la cuenta A en el primer emulador o teléfono, graba y sube dos recorridos de una línea de prueba. Confirma que estén **Subidos**.
2. En otro dispositivo o emulador, abre el mapa de Ica como invitado o con la cuenta B. Acércate a la zona de grabación y pulsa **Actualizar mapa**. Los dos recorridos deben aparecer una vez cada uno. Al tocar uno, debe decir **Otra persona** y mostrar nombre, tipo, tarifa y distancia sin acciones de edición o borrado. Comprueba que el filtro del tipo correspondiente también los oculta.
3. Con B y las rutas ya visibles, activa modo avión, apaga el Wi‑Fi y vuelve a abrir Ruvi. Debe mostrar el aviso **Sin conexión** y dibujar las rutas en caché sobre un fondo liso. El mapa base de calles no se descarga para uso sin conexión en B4b.
4. Con A y conexión, borra uno de los recorridos. En **Table Editor → trazas**, su fila debe desaparecer. En `trazas_borradas` debe haber una fila con su `traza_id` y `orden`; `lineas` y la segunda traza se conservan. Vuelve a conectar B y pulsa **Actualizar mapa** para saltar los 15 minutos de vigencia: debe desaparecer la misma traza. Prueba modo avión otra vez y verifica que la traza borrada no reaparezca.
5. Con B, graba un recorrido cuyos dos extremos estén a menos de 150 m de la traza que queda. En **Guardar ruta**, revisa que se sugiera la línea de A y guarda como **Existente**. En **Table Editor → trazas** debe aparecer un UUID de traza nuevo, con el `usuario_id` de B y el mismo `linea_id`; no debe crearse otra línea.

## Acceso público al registro de borrados

B4c no requiere SQL nuevo en Supabase. La migración 7 activa RLS de lectura para `anon` y `authenticated`, y los permisos por columna limitan el feed a `orden` y `traza_id`. Comprueba ambos roles desde el SQL Editor:

```sql
select rol,
       has_column_privilege(rol, 'public.trazas_borradas', 'orden', 'SELECT') as lee_orden,
       has_column_privilege(rol, 'public.trazas_borradas', 'traza_id', 'SELECT') as lee_traza,
       has_column_privilege(rol, 'public.trazas_borradas', 'usuario_id', 'SELECT') as lee_cuenta
from (values ('anon'), ('authenticated')) as roles(rol);
```

Para ambos roles, deben salir `true`, `true` y `false`. El Table Editor usa permisos administrativos y puede mostrar columnas que la app no puede leer.

## B5: fotos de líneas

Aplica [`20261202000100_fotos_linea.sql`](migrations/20261202000100_fotos_linea.sql) en **SQL Editor** después de B4b. Crea el bucket público `fotos-lineas`, limitado a JPEG de 300 000 bytes, y `fotos_linea`. Cada cuenta reserva hasta tres UUID por línea, sube el archivo a su carpeta y publica la fila cuando el archivo existe. Solo el dueño puede reservar, publicar o borrar sus fotos. Para borrar, elimina primero el archivo mediante la API de Storage y después su fila; no borres archivos con SQL.

### Comprobar B5 en el emulador

1. Instala encima de B4c; SQLite se actualiza automáticamente. Con la cuenta A, graba una ruta y adjunta una imagen con **Elegir foto**. Guarda y abre **Ver fotos de la línea** desde Mis rutas o el mapa. Agrega otra con **Tomar foto**. Android abre el selector y la cámara del sistema sin pedir permisos generales de galería o de cámara.
2. Confirma que ambas pasan a **Subida**. En **Table Editor → fotos_linea**, cada foto debe tener su UUID, el `linea_id` compartido y el `usuario_id` de A. Para cada fila con `publicada = true`, debe existir un JPEG en **Storage → fotos-lineas**, en `ruta_storage`. Con una tercera foto de A, Ruvi debe impedir agregar una cuarta a esa línea; otra cuenta tiene su propio cupo.
3. En modo avión, con el Wi‑Fi apagado, agrega una foto donde quede cupo. Debe quedar **Pendiente** incluso si cierras y abres Ruvi. Al reconectar con A, debe subirse una vez. Si la foto acompaña una línea nueva, se sube después del recorrido que publica la línea.
4. Abre la línea como invitado o con B. Deben aparecer las fotos publicadas; B puede agregar, pero no eliminar las de A. Sin conexión se muestran las miniaturas ya almacenadas y un marcador para las que falten.
5. Con A, en modo avión confirma **Eliminar foto** en una foto subida. Debe quedar como **Borrado pendiente**. Reconecta con A y comprueba que desaparezcan el objeto y su fila. En B, vuelve a abrir la galería con conexión para comprobar que ya no se lista.

### Tamaño observado

El procesador de Android produjo una media de **197 kB** por foto en cinco imágenes de prueba en el emulador API 37 (rango: 65–286 kB). Es una muestra pequeña. El [plan Free de Supabase](https://supabase.com/docs/guides/platform/billing-on-supabase#variable-usage-fees-and-quotas) incluye **1 GB de Storage por organización**: aproximadamente 5 000 fotos a la media observada, o 3 300 si todas rozan 300 kB, antes de contar otros archivos. La transferencia se mide aparte.

## C1: votos de vigencia

Aplica solo [`20261203000100_vigencia_lineas.sql`](migrations/20261203000100_vigencia_lineas.sql) después de B5. Instala el APK encima de B5: SQLite aplica `5.sqm` sin borrar las rutas. `votar_vigencia` escribe únicamente para la cuenta autenticada, con fecha del servidor. El mismo voto puede reenviarse sin duplicarlo ni renovar su fecha; invertirlo conserva el UUID. El límite por cuenta es de un cambio efectivo cada tres segundos, entre todas las líneas.

`vigencia_de_lineas` devuelve los agregados de la ventana de 90 días. Dos o más votos con al menos 60 % a favor producen **Vigente**; por debajo del 60 % producen **Dudosa**; con menos de dos votos se muestra **Sin confirmar**. El resumen en caché deja de usarse cuando caduca el primero de sus votos, hasta la próxima consulta. `trazas_de_linea` devuelve recorridos paginados con sentido, geometría y distancia, sin datos del autor.

### Prueba con dos cuentas

1. Publica una línea de prueba sin votos. Como invitado, abre **Ver línea y votar** en el mapa: debe aparecer **Sin confirmar** y al votar debe pedir inicio de sesión. En el detalle, verifica las fotos y los filtros de sentido.
2. Entra con **A** y elige **Sigue vigente**: con un voto sigue **Sin confirmar**. Con **B**, elige **Sigue vigente** y comprueba **Vigente** con dos votos. Espera al menos tres segundos antes de elegir **Ya no** con B: debe pasar a **Dudosa**, conservar dos votos y actualizar la fecha del último. Con A, pulsa **Actualizar línea**: el agregado cambia, pero la selección propia de A sigue siendo **Sigue vigente**. En el mapa, comprueba el trazo discontinuo y **Ocultar dudosas**; puedes forzar el refresco con **Actualizar mapa**.
3. Con A, activa modo avión con Wi‑Fi apagado y cambia el voto. Debe verse **Voto pendiente** incluso tras reabrir. Al reconectar con A, debe quedar registrado, con una sola fila para el par cuenta/línea. La fecha corresponde al envío al servidor.
4. En el **SQL Editor**, sustituye los UUID y simula a B para probar RLS. La primera consulta debe devolver solo el voto de B y la segunda un agregado con ambos votos. El Table Editor como administrador puede ver todas las filas y no sirve para comprobar esta restricción.

```sql
begin;
set local role authenticated;
set local request.jwt.claim.sub = 'UUID-DE-B';
select usuario_id, vigente from public.votos where linea_id = 'UUID-DE-LA-LINEA';
select linea_id, cantidad, estado, ultimo_voto
from public.vigencia_de_lineas(array['UUID-DE-LA-LINEA'::uuid]);
rollback;
```
