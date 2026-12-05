# Ruvi

Ruvi es una app colaborativa para conocer los recorridos de **micros, combis y colectivos de Ica, Perú**. Donde no hay un catálogo oficial de paraderos y horarios, la comunidad aporta recorridos grabados con GPS y vota si las líneas siguen vigentes.

**Estado actual:** MVP de Android en pruebas, versión **1.0.1** (`versionCode 2`). La prioridad es grabar y validar entre 5 y 10 rutas reales de Ica con un grupo pequeño de testers. El buscador de viajes de A a B, el estimador de tarifas de taxi o mototaxi y la reputación de usuarios quedan fuera del MVP. El proyecto incluye la estructura de iOS, pero esa plataforma todavía no está lista para probar.

## Qué puedes hacer hoy

| Pantalla | Qué ofrece |
| --- | --- |
| **Mapa** | Explorar recorridos propios y de la comunidad, filtrar por tipo de transporte y consultar el nombre, la tarifa si se conoce y el detalle de una línea. Las líneas de vigencia dudosa se distinguen en el mapa y se pueden ocultar. |
| **Grabar** | Registrar un viaje con GPS aunque no haya internet, con distancia, tiempo y señal en pantalla. Tras iniciar la grabación con la app visible, el servicio de Android puede continuar con la pantalla apagada y permite detenerla desde la notificación. |
| **Guardar ruta** | Asociar el recorrido a una línea existente o crear una nueva. Ruvi sugiere coincidencias por cercanía y avisa de nombres similares. El sentido es opcional. Con cuenta puedes adjuntar fotos de la línea. |
| **Mis rutas** | Revisar las grabaciones del teléfono, ver su estado de sincronización, reintentar errores recuperables y eliminar recorridos. La cola local conserva los envíos pendientes al cerrar la app. |
| **Detalle de línea** | Ver recorridos por sentido, fotos y votos recientes; con cuenta puedes votar la vigencia, reportar contenido o proponer la fusión de duplicados. |
| **Ajustes** | Gestionar la cuenta, descargar el mapa de Ica, cambiar de tema, abrir los ajustes de batería y consultar la política de privacidad y los términos sin conexión. La app permite solicitar la baja de la cuenta. |

Puedes explorar, grabar y guardar como invitado. La cuenta por correo permite publicar aportes, votar y participar en la moderación comunitaria. La primera cuenta que inicia sesión adopta las grabaciones de invitado; los pendientes de otras cuentas del mismo teléfono se conservan y solo se envían con su cuenta propietaria.

## Grabar y comprobar un recorrido

1. Abre **Grabar**, concede el permiso de ubicación precisa e inicia la grabación. Al comienzo, espera a que Ruvi registre el primer punto antes de salir si puedes.
2. Recorre la línea y detén la grabación. Comprueba la vista previa, selecciona la línea correcta o crea una nueva y guarda el recorrido. Si agregas una foto, procura que se vea el letrero o la unidad sin incluir rostros ni placas.
3. En **Mis rutas**, confirma que el recorrido se guardó. Con una cuenta iniciada, una grabación guardada sin internet queda pendiente hasta recuperar conexión. Si grabaste como invitado, inicia sesión para publicarla.
4. Abre el mapa con otra cuenta para comprobar que aparece el recorrido y que se puede votar su vigencia.

Para comprobar el arranque del GPS, compara un recorrido a cielo abierto con otro entre edificios. El primer punto exige una precisión de hasta **15 m** durante los primeros **10 s**; después puede empezar con hasta **20 m**, el máximo para los puntos siguientes. Todavía estamos afinando esos umbrales con recorridos reales.

### Mapa sin conexión

Antes de salir, abre **Ajustes → Mapa sin conexión** y descarga el mapa base de Ica, de preferencia con Wi‑Fi. La descarga cubre el área urbana en los temas claro y oscuro. **El mapa base y los recorridos se guardan por separado:** con el mapa descargado verás calles y las rutas que ya tenga el teléfono, pero no se descargarán recorridos nuevos sin internet. Aunque no descargues el mapa base, puedes grabar y guardar una ruta sin conexión.

Consulta la [guía de mapa sin conexión](docs/offline.md) para conocer la cobertura, los límites y la prueba en modo avión.

## Desarrollo Android

Necesitas Android Studio, el SDK de Android **API 37** para compilar y un emulador o teléfono con **Android 7.0 (API 24)** o superior para ejecutar la app. Abre la raíz del repositorio en Android Studio y sincroniza Gradle.

Para usar el backend, añade `SUPABASE_URL` y `SUPABASE_PUBLISHABLE_KEY` al `local.properties` de la raíz, siguiendo [la plantilla](local.properties.example) y conservando `sdk.dir` si ya existe. Usa una clave **publishable**. Sin esa configuración puedes probar la grabación y el guardado local; el acceso por correo y los aportes a la nube requieren el backend. `local.properties` no se versiona.

Desde PowerShell, en la raíz del proyecto:

```powershell
.\gradlew.bat :androidApp:assembleDebug :shared:testAndroidHostTest
```

El APK de debug queda en `androidApp/build/outputs/apk/debug/`. También puedes seleccionar `androidApp` y pulsar **Run** en Android Studio. La última verificación de esta versión pasó **84 pruebas de host**, incluida la migración de SQLite desde el esquema histórico de B3. En el emulador, fija una ubicación en Ica antes de probar una grabación.

### APK firmado para testers

Configura las cuatro propiedades `RUVI_*` de firma indicadas en [local.properties.example](local.properties.example). Usa la keystore de release de Ruvi y conserva un respaldo privado del archivo y de las contraseñas.

```powershell
.\gradlew.bat :androidApp:assembleRelease
```

Comparte solo `androidApp/build/outputs/apk/release/androidApp-release.apk`. Para cada nueva versión distribuida, aumenta `versionCode` y usa la misma clave de firma. Prueba instalar el nuevo APK **encima del anterior, sin desinstalar**, y confirma que se conservan las rutas, el borrador y las preferencias. SQLite se actualiza al abrir la app. Android rechaza la actualización si la instalación anterior tiene una firma diferente, por ejemplo, la de debug.

## Arquitectura y backend

| Ruta | Responsabilidad |
| --- | --- |
| [`androidApp/`](androidApp/) | Aplicación Android: permisos, servicio de grabación en primer plano, configuración y empaquetado del APK. |
| [`shared/src/commonMain/`](shared/src/commonMain/) | UI en Compose Multiplatform y Material 3, dominio, filtros GPS, repositorios, cola de sincronización y esquema SQLDelight. |
| [`shared/src/androidMain/`](shared/src/androidMain/) | Integraciones Android: ubicación, SQLite, conectividad, fotos y descarga del mapa base. |
| [`shared/src/commonTest/`](shared/src/commonTest/) y [`shared/src/androidHostTest/`](shared/src/androidHostTest/) | Pruebas de lógica compartida y pruebas con SQLite, incluidas las migraciones. |
| [`supabase/`](supabase/) | PostgreSQL/PostGIS, autenticación por correo, Storage para fotos, políticas de acceso, migraciones y baja de cuenta. |

El mapa usa **MapLibre Compose** con estilos y teselas de **OpenFreeMap**, con los créditos visibles en la app. Las grabaciones y sus pendientes se guardan en **SQLite mediante SQLDelight**. Con la cuenta propietaria y conexión, la app sincroniza los aportes con Supabase. El servidor publica geometrías simplificadas para el mapa, sin publicar los tiempos ni la precisión de cada punto GPS.

En el Supabase alojado de Ruvi ya están activos los límites de **2 500 puntos, 60 km y 4 horas** por recorrido y de **12 subidas efectivas por cuenta en una hora móvil**. La migración `20261204000100` está registrada como aplicada. Las migraciones anteriores todavía necesitan conciliación en el historial remoto; antes de otro despliegue, verifica qué versiones ya están reflejadas en el esquema para no volver a ejecutarlas. Consulta la [guía de Supabase](supabase/README.md) para desarrollar y verificar el backend.

## Qué queda antes de cerrar el MVP

- Cargar y validar entre **5 y 10 rutas reales de Ica**.
- Probar en celulares físicos la actualización del APK, la precisión del GPS, el consumo de batería y la grabación con pantalla apagada en distintos dispositivos.
- Publicar el formulario web de baja y verificar el flujo completo de eliminación de cuenta en el entorno alojado con cuentas de prueba.

El [registro de avance](PROGRESS.md) conserva las verificaciones por fase; esta portada refleja también la comprobación posterior de la migración de límites en Supabase. Para el detalle técnico y las reglas de trabajo, consulta [AGENTS.md](AGENTS.md).
