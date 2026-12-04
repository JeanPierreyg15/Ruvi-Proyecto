package com.jeanpierre.ruvi.domain

import kotlinx.coroutines.flow.StateFlow
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.floor
import kotlin.math.tan

data class EstilosMapa(val base: String = PREDETERMINADA) {
    val claro get() = "$base/positron"
    val oscuro get() = "$base/dark"
    val tresD get() = "$base/liberty"
    fun offline(oscuro: Boolean) = "${if (oscuro) this.oscuro else claro}#ruvi-ica-v1"

    companion object {
        const val PREDETERMINADA = "https://tiles.openfreemap.org/styles"
    }
}

internal val RecuadroIca = RecuadroMapa(-75.81, -14.14, -75.665, -14.005)
internal const val ZoomMinimoIca = 10
internal const val LimiteTeselasIca = 3_000
internal const val LimiteBytesIca = 50_000_000L

data class EstimacionMapa(val zoomMaximo: Int, val teselas: Int, val bytes: Long)

internal fun estimarMapa(recuadro: RecuadroMapa = RecuadroIca, zoomMaximo: Int = 15): EstimacionMapa {
    for (zoom in zoomMaximo downTo ZoomMinimoIca) {
        val teselas = (ZoomMinimoIca..zoom).sumOf { nivel ->
            val escala = 1 shl nivel
            fun x(lon: Double) = floor((lon + 180) / 360 * escala).toInt()
            fun y(lat: Double) = floor((1 - asinh(tan(lat * PI / 180)) / PI) / 2 * escala).toInt()
            (x(recuadro.este) - x(recuadro.oeste) + 1) * (y(recuadro.sur) - y(recuadro.norte) + 1)
        } * 2 // Presupuesto conservador: una fuente vectorial por estilo, sin deduplicar.
        val bytes = 2_000_000L + teselas * 60_000L
        if (teselas < LimiteTeselasIca && bytes < LimiteBytesIca) return EstimacionMapa(zoom, teselas, bytes)
    }
    error("El recuadro no cabe en el presupuesto de descarga")
}

enum class FaseMapaOffline { CARGANDO, DISPONIBLE, DESCARGANDO, DETENIENDO, PAUSADO, LISTO, ERROR }

data class EstadoMapaOffline(
    val fase: FaseMapaOffline = FaseMapaOffline.CARGANDO,
    val estimacion: EstimacionMapa,
    val claroListo: Boolean = false,
    val oscuroListo: Boolean = false,
    val hayPaquetes: Boolean = false,
    val teselas: Long = 0,
    val bytes: Long = 0,
    val fechaMs: Long? = null,
    val progreso: Float? = null,
    val mensaje: String? = null
)

interface MapaSinConexion {
    val estado: StateFlow<EstadoMapaOffline>
    val estilos: StateFlow<EstilosMapa>
    fun hayWifi(): Boolean
    fun iniciar(permitirSinWifi: Boolean)
    fun pausar()
    fun borrar()
    fun configurarEstilos(base: String): Boolean
}
