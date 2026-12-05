package com.jeanpierre.ruvi.util

import com.jeanpierre.ruvi.domain.PuntoGps
import com.jeanpierre.ruvi.domain.ParametrosGps
import kotlin.time.TimeSource

private object RelojMonotonoGps {
    private val origen = TimeSource.Monotonic.markNow()

    fun ahoraMs(): Long = origen.elapsedNow().inWholeMilliseconds
}

/**
 * Filtro incremental de calidad del GPS.
 *
 * - Exige [ParametrosGps.PRECISION_INICIAL_M] para el primer punto y, tras [ParametrosGps.ESPERA_PRECISION_INICIAL_MS]
 *   sin una primera ubicación aceptable, permite hasta [precisionMaxM] para no perder la traza con señal débil.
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
    private val saltosParaReanclar: Int = ParametrosGps.SALTOS_PARA_REANCLAR,
    private val ahoraMs: () -> Long = RelojMonotonoGps::ahoraMs
) {
    private var ultimo: PuntoGps? = null
    private var saltosSeguidos = 0
    private var inicioEsperaMs = ahoraMs()

    fun reiniciar() {
        ultimo = null
        saltosSeguidos = 0
        inicioEsperaMs = ahoraMs()
    }

    fun aceptar(punto: PuntoGps): Boolean {
        val precision = punto.precisionM ?: return false
        val anterior = ultimo
        val precisionMaximaActual = if (anterior == null) {
            val esperaMs = (ahoraMs() - inicioEsperaMs).coerceAtLeast(0L)
            if (esperaMs < ParametrosGps.ESPERA_PRECISION_INICIAL_MS) {
                minOf(ParametrosGps.PRECISION_INICIAL_M, precisionMaxM)
            } else {
                precisionMaxM
            }
        } else {
            precisionMaxM
        }
        if (precision !in 0f..precisionMaximaActual) return false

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
