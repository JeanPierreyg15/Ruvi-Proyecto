package com.jeanpierre.ruvi.ui

private var resultadoCacheado: Boolean? = null

actual fun motorMapaDisponible(): Boolean {
    resultadoCacheado?.let { return it }
    val disponible = try {
        // La librería la aporta maplibre-compose-runtime-opengl-android.
        System.loadLibrary("maplibre-native-c")
        true
    } catch (_: Throwable) {
        false
    }
    resultadoCacheado = disponible
    return disponible
}
