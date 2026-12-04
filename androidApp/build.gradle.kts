import java.util.Properties
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

// fileContents registra local.properties como entrada de la caché de
// configuración: al agregar o cambiar claves, Gradle vuelve a configurar.
val contenidoLocalProperties = providers.fileContents(
    rootProject.layout.projectDirectory.file("local.properties")
).asBytes.orNull

val propiedadesLocales = Properties().apply {
    contenidoLocalProperties?.inputStream()?.use { load(it) }
}

fun literalBuildConfig(valor: String): String = "\"" + valor
    .replace("\\", "\\\\")
    .replace("\"", "\\\"")
    .replace("\r", "\\r")
    .replace("\n", "\\n")
    .replace("\t", "\\t")
    .replace("\b", "\\b")
    .replace("\u000c", "\\f") + "\""

// La firma de release vive solo en local.properties (ignorado por git).
// Si falta alguna propiedad, debug sigue compilando y release falla con un
// mensaje explícito: nunca se reutiliza la clave de debug para un APK repartido.
val propiedadesFirmaRelease = listOf(
    "RUVI_KEYSTORE_PATH",
    "RUVI_KEYSTORE_PASSWORD",
    "RUVI_KEY_ALIAS",
    "RUVI_KEY_PASSWORD"
)
val propiedadesFirmaFaltantes = propiedadesFirmaRelease.filter {
    propiedadesLocales.getProperty(it).isNullOrBlank()
}
kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}
dependencies {
    coreLibraryDesugaring(libs.android.desugarJdkLibs)
    implementation(project(":shared"))

    implementation(libs.androidx.activity.compose)

    implementation(libs.compose.uiToolingPreview)
    debugImplementation(libs.compose.uiTooling)
}

android {
    namespace = "com.jeanpierre.ruvi"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.jeanpierre.ruvi"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 2
        versionName = "1.0.1"
        val url = propiedadesLocales.getProperty("SUPABASE_URL", "").trim()
        val clave = propiedadesLocales.getProperty("SUPABASE_PUBLISHABLE_KEY", "").trim()
        buildConfigField("String", "SUPABASE_URL", literalBuildConfig(url))
        // Evita empaquetar una clave privada pegada por error en esta propiedad.
        buildConfigField(
            "String", "SUPABASE_PUBLISHABLE_KEY",
            literalBuildConfig(clave.takeIf { it.startsWith("sb_publishable_") }.orEmpty())
        )
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    signingConfigs {
        if (propiedadesFirmaFaltantes.isEmpty()) {
            create("release") {
                storeFile = rootProject.file(propiedadesLocales.getProperty("RUVI_KEYSTORE_PATH").trim())
                storePassword = propiedadesLocales.getProperty("RUVI_KEYSTORE_PASSWORD")
                keyAlias = propiedadesLocales.getProperty("RUVI_KEY_ALIAS")
                keyPassword = propiedadesLocales.getProperty("RUVI_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (propiedadesFirmaFaltantes.isEmpty()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

androidComponents {
    if (propiedadesFirmaFaltantes.isNotEmpty()) {
        val verificacion = tasks.register<VerificarFirmaRelease>("verificarFirmaRelease") {
            propiedadesFaltantes.set(propiedadesFirmaFaltantes)
        }
        onVariants(selector().withBuildType("release")) { variante ->
            // Los empaquetados de APK y AAB dependen del preBuild de su variante.
            variante.lifecycleTasks.registerPreBuild(verificacion)
        }
    }
}

@DisableCachingByDefault(because = "Solo valida la configuración y no genera archivos")
abstract class VerificarFirmaRelease : DefaultTask() {
    @get:Input
    abstract val propiedadesFaltantes: ListProperty<String>

    @TaskAction
    fun verificar() {
        throw GradleException(
            "No se puede generar release: faltan propiedades de firma en local.properties: " +
                propiedadesFaltantes.get().joinToString(", ") +
                ". Completa las propiedades de local.properties.example en local.properties."
        )
    }
}
