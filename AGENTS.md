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
2. **El build y las pruebas de Android deben pasar.** Antes de cerrar una tarea ejecuta `gradlew.bat :androidApp:assembleDebug :shared:testAndroidHostTest` en Windows y corrige los errores.
3. **Código compartido en `commonMain`.** Todo lo que no sea estrictamente de plataforma va en `shared/src/commonMain`. Lo específico de Android va en `androidMain` o `androidApp`, detrás de interfaces o `expect/actual`.
4. **No tocar `iosApp/` ni `iosMain/`** salvo que se pida. El desarrollo es en Windows y iOS no se puede compilar aquí. Mantén los `actual` de iOS coherentes con los de Android cuando agregues un `expect`, pero no puedes verificarlos.
5. **Verifica las APIs contra la documentación oficial** antes de usar una librería. En este proyecto ya hubo fallos por usar APIs desactualizadas (ver sección 5). Si no estás seguro de un nombre o firma, consulta la documentación y no lo inventes.
6. **No subas credenciales.** Configura `SUPABASE_URL` y `SUPABASE_PUBLISHABLE_KEY` (la **publishable key**, reemplazo de la antigua anon key) en `local.properties`, ignorado por git. Sus valores no van en archivos versionados ni en logs. La clave secreta o `service_role` nunca se usa en la app.
7. **No cambies versiones de dependencias, de Kotlin, de Compose ni de AGP** sin avisar. El IDE muestra avisos de "Project update recommended / AGP Upgrade Assistant": ignóralos.
8. **Convenciones:** identificadores y textos de la interfaz en español, como el código existente (`PuntoGps`, `Grabador`, `RutaRepository`). Package base: `com.jeanpierre.ruvi`.
9. **Pruebas:** agrega pruebas unitarias en `commonTest` para la lógica pura (distancias, filtros, algoritmos).
10. **Cambios en `Ruvi.sq`:** todo cambio exige una migración `.sqm` y una prueba de migración que compruebe la conservación de datos.

## 3. Entorno y stack

- Sistema: Windows. IDE: Android Studio. Emulador: Medium Phone API 37.0 (x86_64). Repo local `C:\Users\OMEN\Desktop\Ruvi`, remoto `https://github.com/JeanPierreyg15/Ruvi-Proyecto`, rama `main`.
- Módulos Gradle: `androidApp` (contenedor Android), `shared` (todo el código Kotlin), `iosApp` (proyecto Xcode, no compilable aquí).
- Versiones (en `gradle/libs.versions.toml`): Kotlin 2.4.21, Compose Multiplatform 1.12.2, SQLDelight 2.4.1, MapLibre Compose 0.20.0.

| Capa | Tecnología | Estado |
|---|---|---|
| UI | Compose Multiplatform + Material 3 | En uso con el sistema visual Ruvi (Fase U) |
| Base local | SQLDelight 2.4.1 | En uso |
| GPS | `FusedLocationProviderClient` (Play Services 21.3.0) en `androidMain` | En uso |
| Segundo plano | Servicio en primer plano (`GrabacionService`) | En uso |
| Mapa | MapLibre Compose (`org.maplibre.compose`) + estilos de OpenFreeMap | En uso |
| Backend | Supabase (PostgreSQL + PostGIS + Auth) | Fase B, C1 y C2 verificadas en el proyecto alojado; C3 implementada y verificada en local |
| Inyección de dependencias | Koin | Pendiente (hoy se usa `RuviApp` como contenedor manual) |
| Navegación | `Navegador` propio y barra Material 3 (`ui/MarcoNavegacion.kt`) | Pestañas Mapa, Mis rutas y Ajustes |

## 4. Estado actual del código

Ruta base: `shared/src/commonMain/kotlin/com/jeanpierre/ruvi/`

```
domain/
  PuntoGps.kt          data class (lat, lon, tiempoMs, precisionM?)
  Ruta.kt              data class (id, puntos, distanciaM, duracionS)
  Linea.kt             catálogo local (nombre, tipo y tarifa) y destino de guardado
  Traza.kt             metadatos del recorrido, estado y sentido opcional
  UbicacionProvider.kt interfaz: iniciar(onPunto), detener()
  Grabador.kt          estado de la grabación: puntos, grabando, pendiente, iniciar(),
                       detener(), descartar(), recuperarBorrador(), distanciaM()
  BorradorGrabacion.kt interfaz para persistir el borrador de la grabación
  Tema.kt              enum Tema (SISTEMA, CLARO, OSCURO) + clave/etiqueta
  AuthRepository.kt    contrato de autenticación y estado observable de sesión
data/
  DriverFactory.kt     expect class (crear(): SqlDriver)
  RutaRepository.kt    guardar (simplifica y recalcula), observar rutas, consultar puntos
  VotoRepository.kt    voto por cuenta y línea, cola, reintentos y caché de vigencia
  ModeracionRepository.kt cola por cuenta para reportes y propuestas de fusión
  AuthRepositorySupabase.kt cliente de acceso por correo con persistencia de sesión
  SincronizacionRepositorySupabase.kt cola SQLite y RPC de subida, borrado y descarga
  DescargaMapa.kt      paginación por zona, vigencia de caché y aplicación de borrados
  GeometriaSubida.kt   Douglas-Peucker y tope de 2000 pares longitud/latitud
  AjustesRepository.kt leerTema, guardarTema
  BorradorRepository.kt implementa BorradorGrabacion sobre SQLite
ui/
  RutaCanvas.kt        dibujo con Canvas; RESPALDO cuando el motor del mapa no carga
  FormularioRuta.kt    hoja de guardado con vista previa, tipo, nombre validado y tarifa
  DetalleRuta.kt       mapa o Canvas, estadísticas y borrado con confirmación
  DetalleLinea.kt      galería, vigencia, voto propio y recorridos por sentido
  PantallaSolicitudes.kt estado de envío de reportes y propuestas de este teléfono
  PantallaRevisionModeracion.kt pendientes de moderación de solo lectura
  MapaRuta.kt          mapa de una ruta con cámara ajustada y botón 2D/3D
  MapaRutas.kt         mapa principal: trazas con nombre; tocar una abre el resumen
  MapaGrabacion.kt     mapa en vivo durante la grabación (sigue la posición)
  MapaComun.kt         estilos/colores por tema y tipo, caja de bounds
  CreditosMapa.kt     atribución enlazada junto al logo, por encima de Grabar
  MotorMapa.kt         expect fun motorMapaDisponible()
  Navegador.kt         pestañas principales y pila para las pantallas secundarias
  MarcoNavegacion.kt  barra inferior compartida de las tres pestañas
  PantallaPrincipal.kt mapa a pantalla completa, filtros flotantes y resumen de ruta
  PantallaGrabar.kt    cronómetro, distancia, calidad del GPS y mapa en vivo
  PantallaMisAportes.kt tarjetas de rutas locales con estado sin conexión, errores y reintento cuando corresponde
  PantallaAjustes.kt   tarjetas de Cuenta, Apariencia y Batería
  PantallaAcceso.kt    inicio de sesión y registro por correo y contraseña
  PresentacionRuta.kt nombres, tarifas, fechas y estados para mostrar en pantalla
  AvisosRuvi.kt        bienvenida antes de pedir permisos y aviso sin conexión
  tema/                paletas Ruvi, tipografía, formas, espaciado e íconos de transporte
util/
  Geo.kt               Haversine: distanciaMetros, distanciaTotalMetros
  Formato.kt           formatoSoles, formatoDuracion, formatoDistancia
  FiltroGps.kt         precisión, saltos > 40 m/s y reanclaje
  Simplificacion.kt    Douglas-Peucker (simplificarRuta)
  SugerenciaLinea.kt   aproxima ambos extremos a una misma traza local o descargada
  NombreLinea.kt       validación de nombres nuevos, búsqueda normalizada y detección de nombres parecidos
  ValidacionAcceso.kt  formato de correo y contraseña de al menos 8 caracteres
App.kt                 tema, navegación, bienvenida y hoja de guardado
sqldelight/com/jeanpierre/ruvi/db/Ruvi.sq   esquema y consultas
```

`androidMain` (en `shared`): `UbicacionProviderAndroid.kt`, `DriverFactory.android.kt`, `ui/MotorMapa.android.kt` (carga `libmaplibre-native-c.so`).
`ui/AvisosRuvi.android.kt` observa la conectividad y consulta los permisos para la interfaz; también ajusta el contraste de las barras del sistema.
`iosMain`: `DriverFactory.ios.kt` y `ui/MotorMapa.ios.kt` (no verificados; `MainViewController.kt` sigue llamando `App()` sin argumentos, desajuste previo que no afecta el build de Android).
`androidApp`: `RuviApp.kt` (Application; dueña de `Grabador`, `RutaRepository`, `AjustesRepository` y `Navegador`), `MainActivity.kt` (permisos, servicio, botón atrás y ajustes de batería), `GrabacionService.kt` (servicio en primer plano), `AndroidManifest.xml` y `src/main/res/` (ícono y pantalla de arranque).

Distribución Android: versión `1.0.1` (`versionCode 2`). Release exige firma configurada en `local.properties`. El manifiesto desactiva el respaldo de la app. Para actualizar sobre una instalación anterior se requiere la misma firma.

Flujo actual:
1. Al arrancar, `Grabador` intenta recuperar un borrador de `BorradorPunto`; si hay al menos 2 puntos, deja la ruta en `pendiente` y `App.kt` muestra `FormularioRuta`.
2. Al pulsar Iniciar, si faltan permisos, Ruvi explica primero para qué sirven. Al continuar, Android solicita ubicación y, desde Android 13, notificaciones. Con ubicación precisa concedida se inicia `GrabacionService`.
3. El servicio inicia el `Grabador`; `FiltroGps` exige hasta 15 m de precisión al primer punto durante 10 s y luego admite hasta 20 m. Los puntos aceptados se guardan en `BorradorPunto`. Los umbrales se mantienen en `ParametrosGps`.
4. Al detener (desde la app o desde la notificación) se crea `grabador.pendiente`, y `App.kt` muestra `FormularioRuta`.
5. El formulario permite usar una línea existente, local o descargada, o crear otra. El repositorio conserva el UUID de la línea seleccionada, simplifica la traza, recalcula distancia/duración y escribe los puntos con `estado_sync = 'pendiente'`. Guarda y limpia el borrador en la misma transacción. La tarifa solo se escribe al crear la línea.
6. En Mapa, las trazas locales y descargadas comparten filtros. Tocar una abre una hoja con nombre, tipo, tarifa, distancia y autoría («Tuya» u «Otra persona»). «Ver detalle» está disponible desde el mapa para las trazas propias grabadas en ese teléfono; Mis rutas sigue mostrando las grabaciones locales.
7. `PantallaAjustes` cambia el tema (persistido en `Preferencia`) y ofrece abrir los ajustes de batería del sistema.
8. Leer el mapa, grabar y guardar son acciones de invitado. La primera cuenta que inicia sesión adopta las trazas de invitado, aunque todavía no pueda subirlas. Mis rutas muestra solo las trazas de esa cuenta y las de invitado. Los aportes de otra cuenta permanecen guardados; su copia pública, si ya se descargó, se puede ver en el mapa. Si se cierra sesión con rutas sin subir, Ruvi pide confirmación. Votar requiere una cuenta y admite envío diferido.

Esquema SQLDelight actual (`Ruvi.sq`):
- `Linea(id, nombre, tipo, tarifa)` tiene cero o más recorridos.
- `Traza` pertenece a una línea y tiene `usuario_id` nullable: `NULL` indica invitado. El sentido es opcional y el valor por defecto es `ida`. El modelo local guarda cada ruta como una traza, sin una tabla `Ruta` separada.
- `SincronizacionTraza` guarda el estado efectivo, intentos, el próximo intento, el último error, si es permanente y el borrado pendiente. `7.sqm` añade la espera por cupo para aplazar automáticamente una subida tras `PT429`. El dueño de `Traza` es la fuente para seleccionar trabajos y mostrar aportes. La migración Supabase de límites está probada en local y pendiente de aplicar al proyecto alojado.
- `TrazaRemota` guarda geometrías descargadas por UUID, separadas de las grabaciones y sin tiempos ni precisión de los puntos. `ZonaDescargada` guarda la vigencia por zona y sesión. `BorradoTrazaLocal` impide que una respuesta atrasada vuelva a mostrar una traza borrada desde el teléfono. El cursor global de borrados se guarda en `Preferencia`.
- `PuntoTraza(traza_id, orden, lat, lon, tiempo_ms, precision_m)`, con `ON DELETE CASCADE`. Borrar una traza conserva la línea.
- `Voto` conserva una fila por cuenta y línea, con revisión local y estado de cola. `VigenciaCache` conserva los agregados públicos y su próxima caducidad.
- `ModeracionPendiente` conserva los reportes y propuestas por cuenta con UUID estable y reintentos. `Linea.fusionada_en` registra redirecciones del catálogo.
- `Preferencia(clave, valor)` para el tema y otras preferencias simples
- `BorradorPunto(orden, lat, lon, tiempo_ms, precision_m)` para recuperar la grabación en curso

Permisos del manifest: `INTERNET`, `ACCESS_NETWORK_STATE` (aviso visual de conectividad; no pide confirmación), `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, `POST_NOTIFICATIONS`.

La prueba de migración en `androidHostTest` abre una base SQLite con el esquema histórico de B3, migra hasta la versión actual y verifica que conserva los datos.

## 5. Lo aprendido (para no repetir errores)

- **MapLibre Compose cambió su API** entre versiones. Con la 0.20.0 se usa `rememberMapState(baseStyle = BaseStyle.Uri(...), initialCameraPosition = CameraPosition(center = Position(...), zoom = ...)) { ...capas... }` y luego `MaplibreMap(state = estado, modifier = ...)`. `CameraPosition` usa `center`, `bearing`, `pitch`, `padding` (no `target`). Ya **no existe** `rememberCameraState`. Los paquetes empiezan con `org.maplibre.compose...` (no `dev.sargunv...`). Los tipos `LineString` y `Position` vienen de `org.maplibre.spatialk.geojson`.
- **El mapa necesita un runtime nativo aparte en Android.** Sin él la app se cierra con `UnsatisfiedLinkError: libmaplibre-native-c.so not found`. Hay que agregar `runtimeOnly` de `org.maplibre.compose:maplibre-compose-runtime-opengl-android` con **la misma versión** que la librería. Se eligió OpenGL por compatibilidad con el emulador.
- **El emulador arranca ubicado en California.** Antes de grabar, fijar la ubicación en Ica (`-14.0678, -75.7286`) en Extended controls → Location, o la ruta tendrá un salto de miles de kilómetros.
- **Cambios en `Ruvi.sq` no migran la base existente sin un `.sqm`.** B4a incluye `1.sqm`, B4b `2.sqm`, B4c `3.sqm`, B5 `4.sqm`, C1 `5.sqm` y C2 `6.sqm`. Se puede actualizar conservando datos desde B3.
- **Android 12 o superior** no permite arrancar un servicio de ubicación desde segundo plano: la grabación solo se inicia con la app visible.
- **Fabricantes como Xiaomi, Huawei u Oppo** pueden matar el servicio por ahorro de batería. Hay que avisar al usuario que excluya Ruvi de la optimización.
- **Binarios de 32 bits (armeabi-v7a):** versiones anteriores del motor de MapLibre no los incluían. La 0.20.0 parece incluirlos (confirmar en un celular real).
- **APIs de cámara de MapLibre 0.20.0:** `fitCameraToBounds(boundingBox, CameraFit(...))`; `CameraFit(bearing, pitch, cameraPadding, fitPadding)`; `CameraUpdate(center, zoom, bearing, pitch, padding)`. Para inclinar la cámara sin perder la ruta, aplicar el `pitch` dentro del mismo `CameraFit` del ajuste, no con un `animateCamera` paralelo (se cancelan).
- **`UnsatisfiedLinkError` es un `Error`, no una `Exception`.** La detección del motor se hace con `System.loadLibrary("maplibre-native-c")` en un `try/catch (Throwable)` (`expect/actual motorMapaDisponible()`), y si falla se muestra `RutaCanvas`.
- **Clics en capas:** `LineLayer(onClick = { ... ClickResult.Consume })`, con `ClickResult` en `org.maplibre.compose.interaction`. Los datos se pasan con `GeoJsonData.Features(LineString(...))` y `rememberGeoJsonSource(data)`.
- **Navegación propia:** `MarcoNavegacion` muestra las pestañas de Material 3. Atrás desde Grabar o Detalle vuelve a la pantalla que los abrió; desde Mis rutas o Ajustes vuelve a Mapa sin acumular un historial de pestañas. `MainActivity` delega en `Navegador` con `OnBackPressedCallback`.
- **Tests:** con el plugin `com.android.kotlin.multiplatform.library` la tarea correcta es `gradlew.bat :shared:testAndroidHostTest`. Los reportes quedan en `shared/build/test-results/testAndroidHostTest/`.
- **Mapas de Ruvi:** Positron en 2D claro, una adaptación de Dark en 2D oscuro y Liberty en 3D. MapLibre 0.20.0 carga la adaptación con `BaseStyle.Json` desde `shared/src/commonMain/composeResources/files/mapas/ruvi-oscuro.json`; las teselas, los glifos y los iconos siguen viniendo de OpenFreeMap. Conserva los créditos visibles y sus enlaces en `CreditosMapa`.
- **Captura GPS:** `ParametrosGps` centraliza el intervalo de 2 s, la distancia mínima de 5 m y la precisión máxima de 25 m. `Grabador` solo persiste puntos que pasan `FiltroGps`. El indicador muestra «Esperando buena señal» hasta el primer punto aceptado; si dejan de llegar puntos, «GPS: sin puntos recientes» también puede indicar que el teléfono está quieto.
- **Compatibilidad de Auth:** `supabase-kt` estable 3.9.0 está compilado con Kotlin 2.4.21 y usa Ktor 3.6.0. `shared` importa su BOM y los módulos Auth/PostgREST; usa OkHttp en Android y Darwin en iOS. La compilación Android con Compose 1.12.2 pasó sin cambiar Kotlin, Compose ni AGP; incluye desugaring para mantener `minSdk 24`. Darwin solo está declarado: no se ha compilado iOS.
- **Sesión Android:** Auth usa su `SettingsSessionManager` predeterminado, con carga, guardado y renovación automáticos. `RuviApp` mantiene una instancia del repositorio durante la vida del proceso. La interfaz ve el estado y el correo; los logs del cliente de Supabase están desactivados.
- **iOS:** `MainViewController.kt` sigue llamando `App()` sin argumentos (desajuste previo). No afecta `:androidApp:assembleDebug`, pero habrá que actualizarlo al abordar la Fase E.
- Los avisos amarillos del IDE (parámetros sin usar, `expect` sin verificar para iOS) no son errores.

## 6. Tareas, en orden

Las fases A, U y B están terminadas y probadas por el autor. Las migraciones 9 y 10 y los flujos de C1 y C2 con dos cuentas están verificados en el proyecto alojado. C3 está implementada; queda desplegarla y probar la baja contra el proyecto alojado.

### Fase A: MVP local (completada)

Terminada y verificada con `gradlew.bat :androidApp:assembleDebug` y `gradlew.bat :shared:testAndroidHostTest`.

- **A1 ✅** Runtime OpenGL de MapLibre en `androidMain` y permiso `INTERNET`.
- **A2 ✅** `motorMapaDisponible()` (`expect/actual`) y respaldo `RutaCanvas`.
- **A3 ✅** Cámara ajustada con `fitCameraToBounds` y `CameraFit`.
- **A4 ✅** Tema Sistema/Claro/Oscuro persistido en `Preferencia`; estilos Liberty/Dark y colores por tema.
- **A5 ✅** Botón 2D/3D aplicando `pitch` en el mismo ajuste de cámara.
- **A6 ✅** Navegación propia (`Navegador` + `Pantalla`) y botón atrás del sistema (desviación: sin librería externa, ver sección 5).
- **A7 ✅** Borrador de grabación persistido en `BorradorPunto` y recuperado al reabrir.
- **A8 ✅** `FiltroGps` (precisión, saltos > 40 m/s, reanclaje) y Douglas-Peucker; tests 4/4 y 3/3.
- **A9 ✅** Mapa principal con todas las rutas, colores y filtro por tipo; mapa en vivo durante la grabación.
- **A10 ✅** Aviso de optimización de batería con acceso a los ajustes del sistema.

La Fase A funciona en el emulador según la verificación del autor. Las instalaciones anteriores a la Fase A requieren reinstalar por el cambio de esquema.

### Fase U: UX/UI en Android (implementada)

Diseñada para usar Ruvi de pie, con una mano y bajo el sol: controles táctiles de al menos 48 dp, texto que escala y estados que se distinguen por texto o ícono además del color.

- **U1–U2:** sistema visual Ruvi en `ui/tema/`, íconos y colores por tipo, estilos de mapa 2D/3D, trazas con borde y atribución compacta.
- **U3–U4:** Principal de borde a borde con filtros, nombres y hoja de resumen; Grabar con cronómetro, distancia, señal GPS y control grande al pie.
- **U5–U7:** hoja de guardado con vista previa, tarifas rápidas y validación de concordancia entre nombre y tipo; tarjetas de aportes; detalle con estadísticas y confirmación de borrado.
- **U8:** Ajustes por secciones, explicación previa a los permisos, aviso sin conexión en Principal y Grabar, ícono y pantalla de arranque Android, adaptación a texto grande y etiquetas de accesibilidad.
- **U9:** barra inferior con Mapa, Mis rutas y Ajustes; barra superior con Atrás en Grabar y Detalle; filtros rellenos cuando están activos; mapa oscuro con calles y etiquetas más claras; atribución separada del logo y de Grabar; fechas como «30 nov» y tarjetas con indicador de apertura; etiquetas accesibles y revisión del contraste de textos pequeños.

Verificación: compilación de Android exitosa y **9 pruebas aprobadas** en `:shared:testAndroidHostTest`. U1–U4 cuentan con visto bueno del autor. El APK de depuración está en `androidApp/build/outputs/apk/debug/androidApp-debug.apk` y se puede instalar encima conservando las rutas. La fase no cambió el esquema, los repositorios ni la lógica de grabación.

Revisión manual pendiente en el emulador:
- **U5:** detener una grabación, revisar la vista previa y las tarifas, y confirmar que «Micro 3» no se puede guardar como Combi.
- **U6–U7:** revisar «Sin tarifa» y «Solo en este teléfono» en Mis rutas; abrir el detalle y cancelar un borrado sin perder la ruta.
- **U8:** con permisos aún sin conceder, comprobar que la bienvenida aparezca antes del diálogo del sistema. Activar y desactivar modo avión con Wi‑Fi apagado para revisar el aviso. Revisar el arranque en frío, el contraste en ambos temas y la navegación con texto grande y TalkBack.
- **U9:** probar las tres pestañas y volver desde Grabar y Detalle con el botón del sistema. En Mapa, desactivar un filtro y comparar claro/oscuro a igual zoom; comprobar que logo, créditos y Grabar se vean completos y que los enlaces de atribución abran. En Mis rutas, comprobar la fecha corta, el indicador de apertura y el estado vacío. Con TalkBack, recorrer los controles y probar los filtros.

### Fase B: backend con Supabase

**B0. Configuración local (implementada).** Android lee la URL y la publishable key de `local.properties` mediante `BuildConfig`; `RuviApp` las entrega a `ConfiguracionSupabase` en código común. Si falta un valor, la configuración no está disponible y la app local funciona igual. `local.properties.example` tiene las propiedades vacías.

**B1. Proyecto y esquema (migraciones aplicadas).** Las primeras cuatro migraciones de `supabase/migrations/` preparan PostGIS, las tablas `perfiles`, `lineas`, `trazas` y `votos` con RLS e índice GiST, el perfil al registrarse y la RPC `trazas_en_recuadro` (bbox WGS84, resultado GeoJSON). `supabase/README.md` conserva las instrucciones para reproducir y verificar el esquema. `supabase/seed.sql` es opcional y contiene dos líneas y trazas ficticias de Ica.

**B2. Refactor del modelo local (implementado).** `Linea`, `Traza` y `Voto` usan UUID generados en el cliente; trazas y votos conservan su estado de sincronización. Al guardar se puede buscar y filtrar líneas locales o crear una nueva. Si los dos extremos están a menos de 150 m de una misma traza local, se preselecciona esa línea y se muestran ambos recorridos a la misma escala. Los nombres parecidos del mismo tipo generan un aviso, no bloquean. La quinta migración agrega `sentido` a `trazas` y a la RPC de Supabase; usuarios autenticados pueden aportar trazas a líneas ajenas con su propio `usuario_id`, pero solo el creador edita una línea.

**Reinstalación B2:** si el emulador todavía tiene una versión anterior a B2, desinstálala antes de instalar B2 o posterior. No hay migración SQLite desde el esquema anterior: se borrarán los datos locales. Si ya tienes B2, puedes instalar las versiones posteriores encima.

**Deuda conocida:** las líneas duplicadas creadas desde la pestaña «Nueva» del formulario no se fusionan automáticamente. La conciliación queda para la Fase C.

**B3. Autenticación por correo (implementada en Android).** Pantallas de inicio de sesión y registro con validación, manejo de confirmación por correo, acceso diferido y cierre de sesión. Las pantallas locales no requieren cuenta. No hay Google ni intercambio de datos de rutas en esta fase.

**Verificación de B3:** `:androidApp:assembleDebug` y `:shared:testAndroidHostTest` pasaron; **20 pruebas** en total, incluidas 4 de validación de acceso. Los cinco commits van de `8b6fc4b` (dependencias) a `f4fde40` (pruebas y documentación). El autor confirmó el flujo completo contra su proyecto.

Prueba manual de B3 (no requiere cambios de esquema):
1. En modo invitado, abre el mapa y graba y guarda un recorrido. No debe aparecer el acceso automáticamente. Desde el detalle pulsa «Subir ruta» y comprueba el aviso de acceso. Sal con Atrás y revisa que el recorrido siga ahí.
2. Vuelve a «Subir ruta → Crear una cuenta». Prueba primero un correo inválido y una contraseña de 7 caracteres; después, usa un correo de prueba válido y una contraseña de al menos 8. Si el proyecto exige confirmación, abre el enlace del correo, vuelve a Ruvi e inicia sesión. Si no la exige, el registro inicia la sesión directamente.
3. En Supabase, comprueba **Authentication → Users** y luego **Table Editor → perfiles**: el correo debe aparecer en Users y el UUID debe coincidir con `perfiles.id`. En el perfil no se copia el correo.
4. En Ruvi, revisa el correo en **Ajustes → Cuenta**. Cierra completamente la app y vuelve a abrirla sin borrar sus datos; el correo debe seguir apareciendo. Después pulsa «Cerrar sesión» y repite el arranque: Cuenta debe mostrar el modo invitado y las rutas locales deben seguir disponibles.

**B4a. Subida y borrado (implementados en Android).** SQLDelight migra con `1.sqm`: se puede instalar encima de B3 conservando rutas, preferencias y borradores. `SincronizadorRutas` revisa la cola al abrir, guardar, iniciar sesión y recuperar conexión validada. Tras el intento inicial hay hasta tres reintentos automáticos (2, 4 y 8 segundos); al agotarlos se puede pulsar **Reintentar** en Mis rutas. Si se interrumpe el proceso, la cola permanece en SQLite y se reanuda al volver a abrir con la misma cuenta y conexión.

**Verificación de B4a:** compilación de Android y 28 pruebas de host aprobadas. Las ocho pruebas nuevas cubren migración, cola, cuenta propietaria, reintentos, idempotencia del cliente, borrado diferido y geometría. En PostGIS local se comprobó que ambas RPC se pueden reintentar, que otra cuenta no puede modificar ni borrar la traza y que una subida atrasada no la recrea.

La migración [`20261201000600_sincronizar_trazas.sql`](supabase/migrations/20261201000600_sincronizar_trazas.sql) ya se aplicó. La subida actualiza por UUID y gana la última escritura autorizada. El borrado conserva la línea y registra el UUID eliminado para impedir que una solicitud atrasada lo vuelva a publicar. El autor confirmó el flujo de subida y borrado en el emulador.

**Propuesta de segundo plano:** si se necesita sincronizar tras cerrar el proceso o reiniciar el teléfono, usar un trabajo único de Android WorkManager con requisito de red y la misma cola SQLite. Puede despertar el proceso, aunque Android decide cuándo ejecutarlo. La cola debe seguir siendo la fuente de los UUID, la cuenta y el límite de intentos. No se añadió WorkManager en B4a.

**B4b. Descarga (implementada en Android).** El mapa consulta las zonas visibles desde zoom 12, tras 400 ms con la cámara quieta. Los recuadros se redondean hacia fuera y se reutilizan por 15 minutos para el mismo nivel de detalle y sesión. «Actualizar mapa» fuerza la consulta, incluida la del cursor global de borrados. Las trazas descargadas son de solo lectura en el mapa y las propias se deduplican por UUID. Las trazas de la caché también sirven como referencia al sugerir una línea: los dos extremos deben quedar a menos de 150 m de la misma traza. Sin conexión, se pueden ver los recorridos sobre un fondo local, sin descarga de teselas.

La migración [`20261201000700_descargar_trazas.sql`](supabase/migrations/20261201000700_descargar_trazas.sql) ya está aplicada. La RPC devuelve un `LineString` simplificado y `es_tuya`, sin UUID del autor ni tiempos de la grabación. La tabla `trazas_borradas` expone en lectura pública solo `orden` y `traza_id`. El autor confirmó el flujo de B4b en el proyecto alojado.

**B4c. Varias cuentas (implementada en Android).** Instala encima de B4b: `3.sqm` conserva el dueño conocido de las trazas existentes y deja como invitadas las que no lo tenían. No hay SQL nuevo para Supabase. En los errores recuperables, Mis rutas permite reintentar; un rechazo definitivo permite descartar. Después de un intento de resultado incierto, descartar pone el borrado en cola para que no quede una copia en la nube. La pestaña «Nueva» sugiere cambiar a «Línea existente» si coincide el nombre normalizado y el tipo; guardar una nueva sigue permitido.

**Verificación de B4c:** compilación Android y 41 pruebas de host aprobadas. La migración 7 ya limita el registro público de borrados a `traza_id` y `orden`; se comprobó para ambos roles públicos en PostGIS local.

**Prueba manual de B4c:** graba como invitado e inicia sesión con A para comprobar la adopción. Con A, graba en modo avión, confirma el aviso al cerrar sesión y vuelve a conectarte con B. B no debe ver la grabación pendiente de A en Mis rutas ni subirla; solo verá el aviso discreto de que hay pendientes de otra cuenta. Al volver a A reaparece y se sincroniza. Prueba también un nombre y tipo ya descargado en «Nueva» y verifica que «Usar línea existente» preselecciona su UUID.

**B5. Fotos opcionales (implementadas en Android).** El formulario permite adjuntar fotos y el detalle de la línea muestra una galería pública. Se pueden agregar hasta tres fotos por línea y cuenta; solo el dueño puede borrar. Android abre el selector y la cámara del sistema por medio de `FileProvider`, sin pedir permisos amplios ni `CAMERA`. `ProcesadorFotoAndroid` aplica la orientación y crea un JPEG nuevo sin copiar EXIF, con lado mayor de hasta 1280 px, calidad inicial 80 y menos de 300 kB.

La migración local `4.sqm` se aplica al instalar encima de B4c. `FotosRepository` persiste los JPEG pendientes en SQLite, espera que exista la línea en Supabase y reintenta con la sesión del dueño; borrar sin red deja un trabajo pendiente. Las miniaturas públicas se cargan al mostrarse y usan una caché en disco de 24 MB. Se reutiliza el cliente de Supabase para imágenes públicas en lugar de añadir Coil.

En Supabase ya se aplicó [`20261202000100_fotos_linea.sql`](supabase/migrations/20261202000100_fotos_linea.sql). [`supabase/README.md`](supabase/README.md#comprobar-b5-en-el-emulador) incluye la prueba manual y el tamaño medido en el emulador.

### Fase C: participación

**C1. Votos de vigencia y detalle de línea (implementados en Android).** El voto se guarda por cuenta y línea y se sincroniza cuando vuelve la conexión con esa misma cuenta. El servidor permite un cambio efectivo cada tres segundos y calcula los estados con los últimos 90 días. Solo se lee el voto propio; la RPC pública devuelve agregados. El detalle conserva las fotos, muestra recorridos por sentido y el voto actual. En el mapa, las líneas dudosas tienen trazos discontinuos y se pueden ocultar.

La migración [`20261203000100_vigencia_lineas.sql`](supabase/migrations/20261203000100_vigencia_lineas.sql) (9) está aplicada y verificada en Supabase alojado. La actualización local `5.sqm` es automática al instalar encima de B5. Las comprobaciones con dos cuentas están en [`supabase/README.md`](supabase/README.md#prueba-con-dos-cuentas).

**Verificación de C1:** compilación Android y 60 pruebas de host aprobadas. En PostgreSQL local se comprobaron la lectura privada, los agregados públicos, el límite de frecuencia y la exclusión de votos con más de 90 días. El flujo de votos con dos cuentas se verificó en el emulador `Medium Phone API 37.0` contra Supabase alojado.

**C2. Reportes y fusión de duplicados (implementados en Android).** Desde el detalle se pueden reportar líneas, recorridos y fotos ajenas, y proponer una fusión comparando ambas trazas. La cola por cuenta conserva los envíos sin conexión. El servidor limita a cinco solicitudes nuevas por día UTC. La revisión en Ajustes es de solo lectura y el servidor verifica `es_admin`. Las fusiones se aprueban desde el SQL Editor: conservan los archivos de fotos, mueven las trazas y mantienen un voto activo por cuenta, archivando el desplazado.

La migración [`20261203000200_moderacion.sql`](supabase/migrations/20261203000200_moderacion.sql) (10) está aplicada y verificada en Supabase alojado. SQLite aplica `6.sqm` automáticamente. [`supabase/README.md`](supabase/README.md#c2-reportes-y-fusión-de-duplicados) documenta cómo nombrar al administrador, resolver solicitudes y comprobar permisos y reasignaciones con dos cuentas.

**Verificación de C2:** compilación Android y 64 pruebas de host aprobadas. En PostgreSQL/PostGIS local se comprobaron el cupo, los reenvíos, la privacidad, el permiso de administración y la fusión con auditoría. Los reportes, las propuestas de fusión y su aprobación administrativa se verificaron con dos cuentas en el emulador `Medium Phone API 37.0` contra Supabase alojado.

**C3. Cuenta, privacidad y legal (implementada en Android).** «Eliminar cuenta» en Ajustes pide confirmar con la contraseña. La baja quita los datos de la cuenta, incluidas las fotos en Storage, y conserva el catálogo comunitario y los borrados públicos sin autoría. Android quita los aportes locales de la cuenta; un comprobante sin identificación permite terminar esa limpieza si se pierde la respuesta. La política y los términos se pueden leer sin conexión desde Ajustes y Acceso.

**Verificación de C3:** compilación Android y 66 pruebas de host aprobadas. En PostgreSQL/PostGIS local se comprobó el borrado, la conservación de los datos de una segunda cuenta y los permisos. Queda aplicar la migración 11, desplegar la función y publicar el [formulario externo de baja](supabase/web/privacidad.html) con un contacto atendido, según [`supabase/README.md`](supabase/README.md#c3-activar-y-comprobar-la-baja-de-cuenta); después, repetir la prueba con cuentas desechables en el proyecto alojado.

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
