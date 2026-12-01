# Ruvi: plan del proyecto para el agente de código

Este archivo describe el proyecto, su estado actual, las reglas de trabajo y las tareas pendientes en orden. Léelo completo antes de tocar código. Si algo de aquí contradice lo que ves en el repositorio, **manda el repositorio**: avisa de la diferencia y sigue con lo que hay.

## 1. Qué es Ruvi

App móvil colaborativa de **transporte público informal** para Ica, Perú (micros, combis, colectivos). No existen paraderos ni horarios oficiales, así que los datos los crea la comunidad: una persona graba el recorrido de una línea con GPS, lo sube, y otros lo ven en un mapa y votan si sigue vigente.

Más adelante (fuera del MVP): buscador "de A a B", estimador de tarifa justa para taxis y mototaxis, reputación de usuarios.

Objetivo del MVP:

> Una persona graba una ruta de combi, micro o colectivo en Ica, la sube a la nube, y otras personas la ven en un mapa y pueden confirmar si sigue vigente. Debe poder grabar sin internet y sincronizar después.

Autor: Jean Pierre (GitHub `JeanPierreyg15`). Tiene experiencia previa con Ionic y React Native, **poca con Kotlin**. Explica brevemente las decisiones no obvias en los commits o en comentarios cortos.

## 2. Reglas de trabajo

1. **Pasos pequeños.** Una tarea por vez, un commit por tarea, con mensaje claro en español.
2. **El build debe pasar siempre.** Antes de dar una tarea por terminada ejecuta `gradlew.bat :androidApp:assembleDebug` (el entorno es Windows) y corrige los errores.
3. **Código compartido en `commonMain`.** Todo lo que no sea estrictamente de plataforma va en `shared/src/commonMain`. Lo específico de Android va en `androidMain` o `androidApp`, detrás de interfaces o `expect/actual`.
4. **No tocar `iosApp/` ni `iosMain/`** salvo que se pida. El desarrollo es en Windows y iOS no se puede compilar aquí. Mantén los `actual` de iOS coherentes con los de Android cuando agregues un `expect`, pero no puedes verificarlos.
5. **Verifica las APIs contra la documentación oficial** antes de usar una librería. En este proyecto ya hubo fallos por usar APIs desactualizadas (ver sección 6). Si no estás seguro de un nombre o firma, consulta la documentación y no lo inventes.
6. **No subas secretos.** `local.properties` está ignorado por git. La URL y la `anon key` de Supabase pueden ir en la app. La `service_role key` **nunca** va al repositorio.
7. **No cambies versiones de dependencias, de Kotlin, de Compose ni de AGP** sin avisar. El IDE muestra avisos de "Project update recommended / AGP Upgrade Assistant": ignóralos.
8. **Convenciones:** identificadores y textos de la interfaz en español, como el código existente (`PuntoGps`, `Grabador`, `RutaRepository`). Package base: `com.jeanpierre.ruvi`.
9. **Pruebas:** agrega pruebas unitarias en `commonTest` para la lógica pura (distancias, filtros, algoritmos).
10. **Cambios de esquema de SQLDelight:** mientras no haya usuarios reales basta con desinstalar la app del emulador. Antes de publicar, usar migraciones `.sqm`.

## 3. Entorno y stack

- Sistema: Windows. IDE: Android Studio. Emulador: Medium Phone API 37.0 (x86_64). Repo local `C:\Users\OMEN\Desktop\Ruvi`, remoto `https://github.com/JeanPierreyg15/Ruvi-Proyecto`, rama `main`.
- Módulos Gradle: `androidApp` (contenedor Android), `shared` (todo el código Kotlin), `iosApp` (proyecto Xcode, no compilable aquí).
- Versiones (en `gradle/libs.versions.toml`): Kotlin 2.4.21, Compose Multiplatform 1.12.2, SQLDelight 2.4.1, MapLibre Compose 0.20.0.

| Capa | Tecnología | Estado |
|---|---|---|
| UI | Compose Multiplatform + Material 3 | En uso |
| Base local | SQLDelight 2.4.1 | En uso |
| GPS | `FusedLocationProviderClient` (Play Services 21.3.0) en `androidMain` | En uso |
| Segundo plano | Servicio en primer plano (`GrabacionService`) | En uso |
| Mapa | MapLibre Compose (`org.maplibre.compose`) + estilos de OpenFreeMap | **Pendiente de verificar** (tarea A1) |
| Backend | Supabase (PostgreSQL + PostGIS + Auth + Storage), librería `supabase-kt` | Pendiente |
| Inyección de dependencias | Koin | Pendiente (hoy se usa `RuviApp` como contenedor manual) |
| Navegación | Hoy un `if` en `App.kt` | Pendiente |

## 4. Estado actual del código

Ruta base: `shared/src/commonMain/kotlin/com/jeanpierre/ruvi/`

```
domain/
  PuntoGps.kt          data class (lat, lon, tiempoMs, precisionM?)
  Ruta.kt              data class (id, puntos, distanciaM, duracionS)
  UbicacionProvider.kt interfaz: iniciar(onPunto), detener()
  Grabador.kt          estado de la grabación: puntos (mutableStateListOf), grabando,
                       pendiente (Ruta? en memoria), iniciar(), detener(), distanciaM()
                       Descarta puntos con precisión peor a 50 m.
data/
  DriverFactory.kt     expect class (crear(): SqlDriver)
  RutaRepository.kt    guardar, listar, puntos, eliminar (+ data class RutaResumen)
ui/
  RutaCanvas.kt        dibuja la ruta con Canvas (inicio verde, fin rojo). Es el RESPALDO sin mapa.
  FormularioRuta.kt    diálogo post-grabación: nombre, tipo (micro/combi/colectivo), tarifa
  DetalleRuta.kt       detalle de una ruta guardada (+ botones Volver y Eliminar)
  MapaRuta.kt          mapa MapLibre con la ruta encima (ver tarea A1)
util/
  Geo.kt               Haversine: distanciaMetros, distanciaTotalMetros
  Formato.kt           formatoSoles, formatoDuracion, formatoDistancia
App.kt                 pantalla principal: grabar, lista "Mis aportes", detalle
sqldelight/com/jeanpierre/ruvi/db/Ruvi.sq   esquema y consultas
```

`androidMain` (en `shared`): `UbicacionProviderAndroid.kt`, `DriverFactory.android.kt`.
`iosMain`: `DriverFactory.ios.kt` (no verificado).
`androidApp`: `RuviApp.kt` (Application; dueña de `Grabador` y `RutaRepository`), `MainActivity.kt` (pide permisos, arranca y detiene el servicio), `GrabacionService.kt` (servicio en primer plano con notificación y botón Detener), `AndroidManifest.xml`.

Flujo actual:
1. El usuario pulsa Iniciar, se piden permisos (ubicación y notificaciones en Android 13 o superior) y se inicia `GrabacionService`.
2. El servicio inicia el `Grabador`, que recibe puntos del GPS.
3. Al detener (desde la app o desde la notificación) se crea `grabador.pendiente`, y `App.kt` muestra `FormularioRuta`.
4. Al guardar, `RutaRepository.guardar` persiste ruta y puntos en SQLite con `estado_sync = 'pendiente'`.
5. La lista "Mis aportes" muestra las rutas; tocar una abre `DetalleRuta`.

Esquema SQLDelight actual (`Ruvi.sq`):
- `RutaGuardada(id, nombre, tipo, tarifa, distancia_m, duracion_s, grabada_en, estado_sync)`
- `PuntoGuardado(ruta_id, orden, lat, lon, tiempo_ms, precision_m)`, con `ON DELETE CASCADE`
- Consultas: `insertarRuta`, `insertarPunto`, `eliminarPuntos`, `listarRutas`, `puntosDeRuta`, `eliminarRuta`

Permisos del manifest: `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, `POST_NOTIFICATIONS`. **Falta confirmar `INTERNET`** (tarea A1).

## 5. Lo aprendido (para no repetir errores)

- **MapLibre Compose cambió su API** entre versiones. Con la 0.20.0 se usa `rememberMapState(baseStyle = BaseStyle.Uri(...), initialCameraPosition = CameraPosition(center = Position(...), zoom = ...)) { ...capas... }` y luego `MaplibreMap(state = estado, modifier = ...)`. `CameraPosition` usa `center`, `bearing`, `pitch`, `padding` (no `target`). Ya **no existe** `rememberCameraState`. Los paquetes empiezan con `org.maplibre.compose...` (no `dev.sargunv...`). Los tipos `LineString` y `Position` vienen de `org.maplibre.spatialk.geojson`.
- **El mapa necesita un runtime nativo aparte en Android.** Sin él la app se cierra con `UnsatisfiedLinkError: libmaplibre-native-c.so not found`. Hay que agregar `runtimeOnly` de `org.maplibre.compose:maplibre-compose-runtime-opengl-android` con **la misma versión** que la librería. Se eligió OpenGL por compatibilidad con el emulador.
- **El emulador arranca ubicado en California.** Antes de grabar, fijar la ubicación en Ica (`-14.0678, -75.7286`) en Extended controls → Location, o la ruta tendrá un salto de miles de kilómetros.
- **Cambios en `Ruvi.sq` no migran la base existente.** Desinstalar la app del emulador tras cambiar el esquema.
- **Android 12 o superior** no permite arrancar un servicio de ubicación desde segundo plano: la grabación solo se inicia con la app visible.
- **Fabricantes como Xiaomi, Huawei u Oppo** pueden matar el servicio por ahorro de batería. Hay que avisar al usuario que excluya Ruvi de la optimización.
- **Binarios de 32 bits (armeabi-v7a):** versiones anteriores del motor de MapLibre no los incluían. La 0.20.0 parece incluirlos (confirmar en un celular real).
- Los avisos amarillos del IDE (parámetros sin usar, `expect` sin verificar para iOS) no son errores.

## 6. Tareas pendientes, en orden

Cada tarea indica el **criterio de aceptación**. No pases a la siguiente sin cumplirlo.

### Fase A: terminar el MVP local (sin backend)

**A1. Hacer que el mapa funcione (bloqueante).**
- En `libs.versions.toml` agregar `maplibre-compose-runtime-opengl-android` con `version.ref = "maplibreCompose"`.
- En `shared/build.gradle.kts`, en `androidMain.dependencies`, agregar `runtimeOnly(libs.maplibre.compose.runtime.opengl.android)`.
- Confirmar que `AndroidManifest.xml` tenga `<uses-permission android:name="android.permission.INTERNET" />`.
- Criterio: al abrir el detalle de una ruta guardada se ve el mapa de Ica con la ruta dibujada encima, y la app no se cierra.

**A2. Respaldo si el mapa falla.**
- `UnsatisfiedLinkError` es un `Error`, no una `Exception`: un `catch (e: Exception)` no lo atrapa. Crear una comprobación de plataforma (`expect/actual` o interfaz) que indique si el motor del mapa se puede cargar y, si no, mostrar `RutaCanvas`.
- Criterio: simulando el fallo, el detalle muestra el Canvas y la app no se cierra.

**A3. Ajustar la cámara a la ruta.**
- Reemplazar la estimación manual del zoom por `fitCameraToBounds` (consultar la documentación de la sección de cámara de MapLibre Compose).
- Criterio: rutas cortas y largas quedan completas y centradas en el mapa.

**A4. Tema claro y oscuro.**
- Preferencia del usuario: Sistema, Claro u Oscuro, guardada de forma persistente (tabla pequeña en SQLDelight, o `multiplatform-settings` si se justifica).
- `MaterialTheme` con `lightColorScheme` y `darkColorScheme`.
- Mapa: estilo claro `https://tiles.openfreemap.org/styles/liberty` y oscuro `https://tiles.openfreemap.org/styles/dark`. Los estilos Dark y Fiord de OpenFreeMap están poco pulidos: si se ven mal, evaluar editar un estilo o cambiar de proveedor.
- Colores de la línea de ruta distintos por tema.
- Criterio: cambiar el tema actualiza app y mapa sin reiniciar, y la preferencia se conserva al cerrar la app.

**A5. Modo 2D y 3D.**
- Botón 2D/3D. 2D: `pitch = 0`. 3D: `pitch` de 45 a 60. El estilo Liberty ya incluye edificios extruidos. No hay relieve del terreno.
- Criterio: el botón inclina y endereza la cámara sin perder la ruta.

**A6. Navegación y botón atrás.**
- Hoy `App.kt` alterna pantallas con variables. Introducir navegación adecuada (Navigation Compose multiplataforma o una librería KMP como Voyager o Decompose; verificar compatibilidad con Kotlin 2.4.21 y Compose 1.12.2).
- Pantallas: Principal (mapa), Grabar, Detalle de ruta, Mis aportes, Ajustes.
- Criterio: el botón atrás del sistema vuelve a la pantalla anterior y no cierra la app desde el detalle.

**A7. Persistir el borrador de la grabación.**
- Hoy `grabador.pendiente` y `grabador.puntos` viven en memoria: si Android mata el proceso, se pierde todo.
- Guardar los puntos en SQLite mientras se graba (tabla `grabacion_en_curso`) y recuperarlos al reabrir la app.
- Criterio: matar el proceso durante una grabación y reabrir permite recuperar o guardar la ruta.

**A8. Filtro de calidad del GPS.**
- Además del filtro de precisión, descartar saltos imposibles (velocidad mayor a 40 m/s entre puntos consecutivos), cuidando que el primer punto erróneo no haga rechazar todos los siguientes.
- Simplificar la traza con Douglas-Peucker antes de guardarla o subirla.
- Criterio: pruebas unitarias en `commonTest` para ambos algoritmos.

**A9. Mapa principal con todas las rutas.**
- Mostrar todas las rutas guardadas, con color por tipo y filtro por tipo (micro, combi, colectivo). Tocar una ruta abre su detalle.
- Mostrar el mapa también durante la grabación, siguiendo la posición del usuario.
- Criterio: varias rutas visibles a la vez, con filtro funcional.

**A10. Aviso de optimización de batería.**
- Explicar al usuario que debe excluir Ruvi de la optimización de batería y llevarlo a la configuración del sistema.

### Fase B: backend con Supabase

**B1. Proyecto y esquema.** Crear la carpeta `supabase/migrations/` (con Supabase CLI: `supabase init`) y escribir las migraciones SQL.
- Habilitar PostGIS.
- Tablas: `perfiles` (id = `auth.uid()`, nombre, creado_en), `lineas` (id, nombre, tipo, color, tarifa, ciudad, creado_por, creado_en), `trazas` (id, linea_id, usuario_id, `geom` LineString PostGIS, distancia_m, duracion_s, grabada_en), `votos` (id, linea_id, usuario_id, vigente, creado_en; único por usuario y línea).
- **RLS activado en todas las tablas:** lectura pública, escritura solo del dueño (`auth.uid() = usuario_id`).
- Función RPC para consultar rutas dentro de un recuadro geográfico.

**B2. Refactor del modelo local.** Hoy `RutaGuardada` mezcla línea y traza. Separar en `Linea` y `Traza` (una línea puede tener varias trazas), usar UUID generados en el cliente, y mantener `estado_sync` (`pendiente`, `sincronizado`) en trazas y votos.

**B3. Autenticación** con `supabase-kt` (correo y, si es viable, Google). Pantalla de login y registro.

**B4. Sincronización.**
- Cola de pendientes que se sube cuando hay conexión, con reintentos.
- Descarga de rutas de otros usuarios por zona visible, con caché local para verlas sin internet.
- Conflictos: gana el último en escribir (suficiente para el MVP).

**B5. Fotos opcionales** de la línea con Supabase Storage.

### Fase C: participación

**C1. Detalle de línea:** recorrido, tarifa, última actualización, número de votos.
**C2. Votos de vigencia** ("Sigue vigente" o "Ya no") con fecha, uno por usuario y línea.
**C3. Reportar** rutas incorrectas o abusivas.

### Fase D: offline y datos reales

**D1. Descarga de la región de Ica** para ver el mapa sin internet. Antes de implementarla, **comprobar que los términos de OpenFreeMap permiten la descarga masiva** para uso offline. Si no, evaluar otro proveedor o un archivo PMTiles propio.
**D2. Cargar al menos 5 a 10 rutas reales de Ica** grabadas a mano para resolver el arranque en frío.
**D3. Pruebas en celular real:** batería, precisión del GPS, fabricantes agresivos, arquitectura de 32 bits.

### Fase E: iOS (requiere Mac con Xcode)

Implementar `UbicacionProvider` con `CLLocationManager`, configurar MapLibre Compose para iOS (CocoaPods) y verificar los `actual` de `iosMain`. No empezar sin acceso a una Mac.

## 7. Criterios de MVP terminado

- Se puede grabar un viaje real de punta a punta sin perder datos, incluso con la pantalla apagada.
- La ruta aparece en el mapa de otro teléfono tras sincronizar.
- Un segundo usuario puede votar su vigencia.
- La app abre y muestra rutas descargadas sin internet.
- Hay al menos 5 líneas reales de Ica cargadas.

## 8. Cómo reportar el avance

Al terminar cada tarea indica: qué cambiaste, cómo probarlo en el emulador, qué quedó pendiente o dudoso, y si hiciste una suposición que haya que confirmar. Si una tarea no se puede completar como está escrita (por una incompatibilidad de versiones, por ejemplo), explica el motivo y propón una alternativa antes de continuar.
