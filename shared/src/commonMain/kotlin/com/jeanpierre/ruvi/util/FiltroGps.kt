package com.jeanpierre.ruvi.util

import com.jeanpierre.ruvi.domain.PuntoGps

/**
 * Filtro incremental de calidad del GPS.
 *
 * - Descarta puntos con precisión peor a [precisionMaxM].
 * - Descarta saltos que implicarían una velocidad mayor a [velocidadMaxMs].
 * - Si se encadenan [saltosParaReanclar] saltos imposibles se asume que el
 *   punto ancla estaba mal (por ejemplo, el primer punto del emulador en
 *   California) y se reancla en el punto actual, para no rechazar toda la
 *   traza buena que venga después.
 */
class FiltroGps(
    private val precisionMaxM: Float = 50f,
    private val velocidadMaxMs: Double = 40.0,
    private val saltosParaReanclar: Int = 3
) {
    private var ultimo: PuntoGps? = null
    private var saltosSeguidos = 0

    fun reiniciar() {
        ultimo = null
        saltosSeguidos = 0
    }

    fun aceptar(punto: PuntoGps): Boolean {
        if ((punto.precisionM ?: 0f) > precisionMaxM) return false

        val anterior = ultimo
        if (anterior == null) {
            ultimo = punto
            saltosSeguidos = 0
            return true
        }

        val dtS = (punto.tiempoMs - anterior.tiempoMs) / 1000.0
        if (dtS <= 0.0) return false

        val distancia = distanciaMetros(anterior, punto)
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
