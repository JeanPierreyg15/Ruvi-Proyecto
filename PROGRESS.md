# Roadmap y Estado de Avance - Ruvi

> Fuente de verdad técnica: `@AGENTS.md`. Este archivo rastrea las tareas pendientes de código, el historial de verificaciones completadas y los criterios de cierre del MVP.

---

## Verificaciones manuales completadas

- [x] **Supabase alojado (C1 + C2):** Migraciones `20261203000100_vigencia_lineas.sql` (migración 9) y `20261203000200_moderacion.sql` (migración 10) aplicadas y verificadas en el proyecto alojado.
- [x] **Prueba con dos cuentas (C1 + C2):** Votos de vigencia, reportes, propuestas de fusión y aprobación como `es_admin = true` verificados en el emulador (`Medium Phone API 37.0`).
- [x] **Revisión manual de UI (U5–U9):** Validación de nombre/tipo en `FormularioRuta`, estados sin conexión, contraste claro/oscuro, texto grande y navegación con TalkBack verificados en el emulador.
- [x] **Renovación UI/UX de siete vistas:** Mapa, Mis rutas, Ajustes, detalles de ruta y línea, acceso y registro revisados en `Medium Phone API 37.0`; menús, accesos, estados vacíos, iconografía y temas verificados sin alterar los flujos de negocio.

---

## Fase C: Participación (implementada)

- [x] **C1:** Votos de vigencia y detalle de línea (implementado y verificado; `5.sqm` + 60 pruebas pasando).
- [x] **C2:** Reportes y fusión de duplicados (implementado y verificado; `6.sqm` + 64 pruebas pasando).
- [x] **C3: Cuenta, privacidad y legal**
  - **Objetivo:** Implementar la gestión completa de cuenta (eliminación/baja de cuenta o datos personales según políticas de tiendas móviles), política de privacidad y términos legales accesibles desde `PantallaAjustes` y `PantallaAcceso`.
  - **Restricciones:** Código compartido en `shared/src/commonMain/kotlin/com/jeanpierre/ruvi/`, cumplimiento estricto de RLS y eliminación/anonimización segura en Supabase si aplica, textos de interfaz en español, pruebas unitarias en `commonTest` y validación con `gradlew.bat :androidApp:assembleDebug :shared:testAndroidHostTest`.
  - **Verificación:** 66 pruebas de host aprobadas y baja comprobada en PostgreSQL/PostGIS local. En Supabase alojado, el MCP confirmó en modo de solo lectura los objetos de la migración `20261203000300_baja_cuenta.sql` (11) y la Edge Function `eliminar-cuenta` activa. El historial de migraciones que expone el MCP está vacío; la comprobación se hizo contra el catálogo de la base.
  - **Pendiente de validación en el entorno alojado:** Publicar el formulario web de baja y comprobar el flujo completo con cuentas desechables.

### Límites de subida de trazas (verificados en local)

- [`20261204000100_limites_subida_trazas.sql`](supabase/migrations/20261204000100_limites_subida_trazas.sql) conserva la firma de `subir_traza` y `borrar_traza` para los APK instalados. Una subida admite **2–2500 puntos** (Android sigue enviando hasta 2000), **60 km** y **4 horas** como máximo, con margen para un viaje urbano largo. Los roles de la app escriben trazas por RPC; conservan la lectura pública. Las restricciones también se aplican a escrituras administrativas.
- Cada cuenta puede hacer **12 subidas efectivas en una hora móvil**. El bloqueo transaccional por cuenta serializa el cupo. Un reenvío idéntico no consume cupo; una edición sí. Borrar una traza no consume ni devuelve cupo, y la baja elimina el registro privado de la cuenta. `PT429` incluye los segundos de espera: Android persiste la demora sin gastar un intento, con una hora de respaldo si el dato no es válido. SQLite actualiza con `7.sqm`.
- **Verificación:** PostgreSQL 19.0/PostGIS 3.7.0 local (PGlite, con esquemas de prueba para Auth y Storage) ejecutó las 12 migraciones y [`supabase/tests/limites_subida_trazas.sql`](supabase/tests/limites_subida_trazas.sql). Se verificaron los bordes, permisos, autoría, reenvíos, expiración, borrado y baja. Las filas válidas del seed se conservaron; con una fila histórica fuera de rango se revirtió toda la migración sin modificarla. En PostgreSQL nativo 18.1 se probó la función de cupo con sesiones concurrentes: la 12.ª operación obtuvo el cupo, la 13.ª esperó y recibió `PT429`, y otra cuenta pudo avanzar durante esa espera. El build Android y **78 pruebas de host** pasaron, incluida la migración SQLite desde B3 y el reintento luego de `PT429`.
- **Aplicación posterior (pendiente):** con autorización, comprobar primero que las migraciones anteriores están registradas y ejecutar este prechequeo de solo lectura:

  ```sql
  select count(*) as trazas_fuera_de_limite
  from public.trazas
  where extensions.st_npoints(geom) > 2500 or distancia_m > 60000 or duracion_s > 14400;
  ```

  Si da cero, revisar `supabase db push --dry-run --remote` y aplicar con `supabase db push --remote` solo si la lista contiene únicamente `20261204000100`, en una ventana de baja actividad. Si el historial no refleja el esquema instalado o hay filas fuera de límite, resolver ese caso antes de desplegar. El `VALIDATE CONSTRAINT` en la migración aborta la transacción si aparece un dato fuera de rango. Esta tarea no consultó ni aplicó cambios en el proyecto alojado.
- **Prueba manual pendiente:** con dos cuentas desechables en el entorno de prueba, subir una ruta normal desde un APK previo y otra desde el nuevo. Con el APK nuevo, agotar el cupo de la primera cuenta y comprobar que la siguiente ruta se conserva y se reintenta al vencer la espera, que el borrado aún se sincroniza y que la segunda cuenta puede publicar.

---

## Preparación del APK para testers

- [x] **Firma, versión y respaldo** (`16747f9`): versión `1.0.1` (`versionCode 2`), firma de release obligatoria y respaldo desactivado. Debug y 75 pruebas pasaron; release sin claves dio el mensaje esperado. Pendiente: instalar una actualización firmada con la misma keystore sobre un APK anterior.
- [x] **Migraciones SQLite** (`9782873`): prueba de migración desde B3 con el driver real de SQLite y regla de migraciones en `AGENTS.md`. Pasaron 76 pruebas. Pendiente: comprobar en el celular que una actualización conserva rutas, borradores y preferencias.
- [x] **Límites de subida** (`95735c8`): 78 pruebas de host y verificación local de PostgreSQL/PostGIS. Pendientes el despliegue y las pruebas con dos cuentas según el prechequeo anterior.
- [x] **Estados de Mis rutas** (`0f445ab`): mensaje sin conexión para subidas pendientes, motivos de errores visibles y reintento existente conservado. Pasaron 81 pruebas. Pendiente: grabar en modo avión y comprobar la subida al volver a tener internet.
- [x] **Arranque del GPS** (`12b794e`): primer punto con precisión de hasta 15 m durante 10 s y hasta 20 m tras la espera; 20 m es el máximo general. Pasaron 82 pruebas. Pendiente: comparar los inicios de recorridos reales con buena señal y señal débil.
- [x] **Nombre de línea nueva** (`4b0cc90`): mínimo de tres caracteres y una letra o número, con un ejemplo en el formulario. Pasaron 84 pruebas. Pendiente: probar nombres cortos o de solo signos y elegir una línea existente en el celular.

---

## Fase D: Offline y datos reales

- [x] **D1: Descarga de la ciudad de Ica para mapa offline**
  - **Proveedor confirmado:** La [guía móvil](https://openfreemap.org/quick_start/#mobile-apps) y los [términos de OpenFreeMap](https://openfreemap.org/tos/) permiten descargas iniciadas por el usuario, con topes de 3 000 teselas y 50 MB por descarga, hasta 4 solicitudes paralelas y un `User-Agent` que identifique a Ruvi.
  - **Implementación Android:** Dos estilos 2D secuenciales para el mismo recuadro de Ica (zoom 10–15). `OfflineStorage` usa un [`MapResourceProvider`](https://maplibre.org/maplibre-compose/requests/) separado del mapa visual, con límites persistentes, `User-Agent` versionado y confirmación sin Wi-Fi. Ajustes muestra la estimación, el progreso y los recursos guardados, permite pausar o borrar y acepta una URL alternativa de estilos.
  - **Verificación:** Compilación Android y 75 pruebas de host aprobadas. En `Medium Phone API 37.0`, con Wi-Fi y una base de mapa nueva: 206 solicitudes de teselas, 5,64 MB contabilizados por el transporte, 3,91 MB de recursos guardados y 22 s para ambos estilos. Tras reabrir en modo avión con Wi-Fi apagado se vieron calles y rutas guardadas en ambos temas; al borrar volvieron al fondo simple.
  - **Captura de red:** Un proxy HTTPS temporal en el host, conectado mediante `adb reverse` y con reenvío a OpenFreeMap, recibió un único `User-Agent: Ruvi/1.0` y registró un máximo de cuatro solicitudes simultáneas. Al pulsar **Pausar** con cuatro en vuelo, las cuatro se desconectaron y el contador llegó a cero en menos de 0,11 s. Continuar descargó ambos estilos. Se restauró la URL de OpenFreeMap y se retiró la configuración de prueba. Véase la [guía offline](docs/offline.md).
- [ ] **D2: Carga de datos reales iniciales (arranque en frío)**
  - Cargar entre 5 y 10 rutas reales de Ica (micros, combis o colectivos) grabadas a mano para resolver el estado vacío inicial del mapa.
- [ ] **D3: Pruebas en dispositivo físico Android**
  - Validar consumo de batería en grabación continua con pantalla apagada, precisión GPS real, restricciones en segundo plano de fabricantes agresivos (Xiaomi, Huawei, Oppo) y compatibilidad con arquitectura de 32 bits (`armeabi-v7a`).

---

## Fase E: iOS (bloqueada — requiere Mac con Xcode)

- [ ] **E1: Implementación y compilación iOS** *(No iniciar en Windows)*
  - Implementar `UbicacionProvider` con `CLLocationManager` en `iosMain`, configurar MapLibre Compose para iOS (CocoaPods), actualizar `MainViewController.kt` para pasar los argumentos actuales de `App()` y verificar `DriverFactory.ios.kt` y `MotorMapa.ios.kt`.

---

## Criterios de MVP terminado (Checklist final)

- [x] Se puede grabar un viaje real de punta a punta sin perder datos, incluso con la pantalla apagada.
- [x] La ruta aparece en el mapa de otro teléfono tras sincronizar.
- [x] Un segundo usuario puede votar su vigencia.
- [ ] La app abre y muestra rutas descargadas sin internet.
- [ ] Hay al menos 5 líneas reales de Ica cargadas.
