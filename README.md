This is a Kotlin Multiplatform project targeting Android, iOS.

* [/iosApp](./iosApp/iosApp) contains an iOS application. Even if you’re sharing your UI with Compose Multiplatform,
  you need this entry point for your iOS app. This is also where you should add SwiftUI code for your project.

* [/shared](./shared/src) is for code that will be shared across your Compose Multiplatform applications.
  It contains several subfolders:
  - [commonMain](./shared/src/commonMain/kotlin) is for code that’s common for all targets.
  - Other folders are for Kotlin code that will be compiled for only the platform indicated in the folder name.
    For example, if you want to use Apple’s CoreCrypto for the iOS part of your Kotlin app,
    the [iosMain](./shared/src/iosMain/kotlin) folder would be the right place for such calls.
    Similarly, if you want to edit the Desktop (JVM) specific part, the [jvmMain](./shared/src/jvmMain/kotlin)
    folder is the appropriate location.

### Distribución de APK

Completa las cuatro propiedades de firma `RUVI_*` de `local.properties.example` en tu `local.properties` y ejecuta `.\gradlew.bat :androidApp:assembleRelease`. El APK firmado queda en `androidApp/build/outputs/apk/release/`. Guarda la keystore y sus contraseñas fuera del repositorio.

Para cada APK que repartas, incrementa `versionCode` en `androidApp/build.gradle.kts` y usa la misma keystore y el mismo alias de release. Android permite actualizar encima si el APK instalado tiene la misma firma. Si tiene otra firma (por ejemplo, la de debug), debes desinstalarlo primero para cambiar de firma; eso elimina los datos locales de esa instalación.

### Mapa sin conexión

En Android, **Ajustes → Mapa sin conexión** guarda el mapa base de Ica en tema claro y oscuro. Consulta [la guía offline](docs/offline.md) para conocer los límites, probar con modo avión o configurar un proveedor alternativo. Si Ruvi crece, considera [apoyar a OpenFreeMap](https://github.com/sponsors/hyperknot).

### Running the apps

Use the run configurations provided by the run widget in your IDE's toolbar. You can also use these commands and options:

- Android app: `./gradlew :androidApp:assembleDebug`
- iOS app: open the [/iosApp](./iosApp) directory in Xcode and run it from there.

### Running tests

Use the run button in your IDE's editor gutter, or run tests using Gradle tasks:

- Android tests: `./gradlew :shared:testAndroidHostTest`
- iOS tests: `./gradlew :shared:iosSimulatorArm64Test`

---

Learn more about [Kotlin Multiplatform](https://www.jetbrains.com/help/kotlin-multiplatform-dev/get-started.html)…
