# Roadmap y Estado de Avance - Ruvi

> Fuente de verdad técnica: `@AGENTS.md`. Este archivo rastrea las tareas pendientes de código, el historial de verificaciones completadas y los criterios de cierre del MVP.

---

## Verificaciones manuales completadas

- [x] **Supabase alojado (C1 + C2):** Migraciones `20261203000100_vigencia_lineas.sql` (migración 9) y `20261203000200_moderacion.sql` (migración 10) aplicadas y verificadas en el proyecto alojado.
- [x] **Prueba con dos cuentas (C1 + C2):** Votos de vigencia, reportes, propuestas de fusión y aprobación como `es_admin = true` verificados en el emulador (`Medium Phone API 37.0`).
- [x] **Revisión manual de UI (U5–U9):** Validación de nombre/tipo en `FormularioRuta`, estados sin conexión, contraste claro/oscuro, texto grande y navegación con TalkBack verificados en el emulador.

---

## Fase C: Participación (implementada)

- [x] **C1:** Votos de vigencia y detalle de línea (implementado y verificado; `5.sqm` + 60 pruebas pasando).
- [x] **C2:** Reportes y fusión de duplicados (implementado y verificado; `6.sqm` + 64 pruebas pasando).
- [x] **C3: Cuenta, privacidad y legal**
  - **Objetivo:** Implementar la gestión completa de cuenta (eliminación/baja de cuenta o datos personales según políticas de tiendas móviles), política de privacidad y términos legales accesibles desde `PantallaAjustes` y `PantallaAcceso`.
  - **Restricciones:** Código compartido en `shared/src/commonMain/kotlin/com/jeanpierre/ruvi/`, cumplimiento estricto de RLS y eliminación/anonimización segura en Supabase si aplica, textos de interfaz en español, pruebas unitarias en `commonTest` y validación con `gradlew.bat :androidApp:assembleDebug :shared:testAndroidHostTest`.
  - **Verificación:** 66 pruebas de host aprobadas y baja comprobada en PostgreSQL/PostGIS local. En Supabase alojado, el MCP confirmó en modo de solo lectura los objetos de la migración `20261203000300_baja_cuenta.sql` (11) y la Edge Function `eliminar-cuenta` activa. El historial de migraciones que expone el MCP está vacío; la comprobación se hizo contra el catálogo de la base.
  - **Pendiente de validación en el entorno alojado:** Publicar el formulario web de baja y comprobar el flujo completo con cuentas desechables.

---

## Fase D: Offline y datos reales

- [ ] **D1: Descarga de la región de Ica para mapa offline**
  - **Paso previo obligatorio (detener y consultar antes de codificar):** Revisar los términos de servicio de OpenFreeMap para confirmar si permiten descarga masiva de teselas/estilos para uso offline. Si no lo permiten, proponer una alternativa o un archivo PMTiles propio antes de implementar.
  - **Consulta realizada:** Los [términos de OpenFreeMap](https://openfreemap.org/tos/) permiten descargas iniciadas por el usuario de hasta 3 000 teselas y 50 MB por descarga, con hasta 4 solicitudes paralelas y un `User-Agent` que identifique a Ruvi. La [FAQ técnica](https://github.com/hyperknot/openfreemap#tile-versions) documenta la caducidad de la caché de teselas según la URL, pero no aclara cómo se aplica al almacenamiento persistente de un paquete offline con varios estilos.
  - **Pendiente antes de implementar:** Confirmar con OpenFreeMap la retención del paquete y cómo contabilizar los recursos de todos los estilos bajo un solo botón de descarga. Alternativa sin servidor propio: generar un PMTiles regional con esquema OpenMapTiles y distribuirlo como archivo estático, junto con los estilos, fuentes e iconos compatibles.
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
