package com.jeanpierre.ruvi.util

import com.jeanpierre.ruvi.domain.PuntoGps
import com.jeanpierre.ruvi.domain.ParametrosGps

/**
 * Filtro incremental de calidad del GPS.
 *
 * - Espera una precisión válida de hasta [precisionMaxM] desde el primer punto.
 * - Descarta desplazamientos menores a [ParametrosGps.DISTANCIA_MINIMA_M] desde el último punto aceptado.
 * - Descarta saltos que implicarían una velocidad mayor a [velocidadMaxMs].
 * - Si se encadenan [saltosParaReanclar] saltos imposibles se asume que el
 *   punto ancla estaba mal (por ejemplo, el primer punto del emulador en
 *   California) y se reancla en el punto actual, para no rechazar toda la
 *   traza buena que venga después.
 */
class FiltroGps(
    private val precisionMaxM: Float = ParametrosGps.PRECISION_MAXIMA_M,
    private val velocidadMaxMs: Double = ParametrosGps.VELOCIDAD_MAXIMA_M_S,
    private val saltosParaReanclar: Int = ParametrosGps.SALTOS_PARA_REANCLAR
) {
    private var ultimo: PuntoGps? = null
    private var saltosSeguidos = 0

    fun reiniciar() {
        ultimo = null
        saltosSeguidos = 0
    }

    fun aceptar(punto: PuntoGps): Boolean {
        val precision = punto.precisionM ?: return false
        if (precision !in 0f..precisionMaxM) return false

        val anterior = ultimo
        if (anterior == null) {
            ultimo = punto
            saltosSeguidos = 0
            return true
        }

        val dtS = (punto.tiempoMs - anterior.tiempoMs) / 1000.0
        if (dtS <= 0.0) return false

        val distancia = distanciaMetros(anterior, punto)
        if (distancia < ParametrosGps.DISTANCIA_MINIMA_M) {
            saltosSeguidos = 0
            return false
        }
        if (distancia / dtS > velocidadMaxMs) {
            saltosSeguidos++
            if (saltosSeguidos >= saltosParaReanclar) {
                ultimo = punto
                saltosSeguidos = 0
                return true
            }
            return false
        }

        ultimo = punto
        saltosSeguidos = 0
        return true
    }
}
