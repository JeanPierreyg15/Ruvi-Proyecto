# Mapa sin conexión

En Android, abre **Ajustes → Mapa sin conexión** para guardar el mapa base de la ciudad de Ica. La descarga arranca al pulsar **Descargar** y requiere confirmación si no hay Wi-Fi. Pausar conserva lo guardado; cancelar o borrar retira los paquetes. Una descarga interrumpida no se reanuda al abrir la app.

## Cobertura y límites

- Recuadro urbano aproximado: oeste `−75,81`, sur `−14,14`, este `−75,665`, norte `−14,005`; zoom 10–15. La estimación cuenta una fuente vectorial por estilo, con margen para otros recursos. Si el presupuesto se agota, Ruvi ofrece reintentar con menos zoom.
- Se guardan dos paquetes, uno tras otro: Positron para el tema claro y la adaptación de Dark de Ruvi para el tema oscuro. Los paquetes incluyen estilos, teselas, iconos y los rangos de fuentes necesarios para nombres locales. Liberty (3D) sigue disponible en línea; sin conexión se usa el estilo 2D del tema.
- Se mantienen visibles las rutas que ya estaban guardadas. La descarga del mapa base no solicita rutas nuevas.

Los [términos](https://openfreemap.org/tos/) y la [guía móvil](https://openfreemap.org/quick_start/#mobile-apps) de OpenFreeMap permiten hasta 3 000 teselas y 50 MB por descarga iniciada por la persona, con un máximo de cuatro solicitudes simultáneas y un `User-Agent` que identifique la app. Ruvi aplica un presupuesto común a ambos estilos y a sus reintentos, lo conserva al reabrir la app, envía `Ruvi/<versión>` y mantiene la atribución. Los MB que muestra Ajustes son la suma de recursos que informa MapLibre para cada paquete; puede incluir recursos compartidos y no equivale al tamaño del archivo SQLite ni a los bytes en la red.

MapLibre admite `cacheFile`, por lo que Android guarda los paquetes en `noBackupFilesDir`, fuera de la caché que Android puede purgar y fuera del respaldo automático. El runtime visual mantiene su transporte original; un runtime distinto comparte ese archivo y solo usa el cliente HTTP de Ruvi mientras se descarga.

## Cambiar los estilos

Sin paquetes instalados, **Cambiar proveedor de estilos** acepta una URL base HTTPS sin credenciales ni parámetros. El proveedor debe servir `/positron`, `/dark` y `/liberty` bajo esa base y permitir expresamente el uso offline. La base vacía restaura `https://tiles.openfreemap.org/styles`. Para probar otro proveedor no hace falta publicar una versión; borra primero la descarga anterior. El descargador requiere URLs directas, sin redirecciones.

Una alternativa es un proveedor de teselas con licencia offline o una instancia de [OpenFreeMap](https://github.com/hyperknot/openfreemap) que use el mismo esquema de mapa. Si Ruvi crece, considera [apoyar OpenFreeMap](https://github.com/sponsors/hyperknot).

## Comprobación

1. En `Medium Phone API 37.0`, con Wi-Fi, pulsa **Descargar** y espera **Disponible sin conexión**. Repite una vez interrumpiendo con **Pausar** y volviendo a **Continuar descarga**.
2. Activa el modo avión y apaga el Wi-Fi. Cierra Ruvi, vuelve a abrirla y verifica calles y rutas guardadas en claro y oscuro.
3. Pulsa **Borrar descarga**. Confirma que el mapa vuelve al fondo simple sin red y las rutas guardadas siguen ahí.
4. En una captura filtrada al proveedor de teselas, confirma un único `User-Agent: Ruvi/<versión>` y como máximo cuatro solicitudes de descarga simultáneas. Abre el mapa normal y comprueba que no usa el cliente de descarga. No captures tráfico de Supabase.
