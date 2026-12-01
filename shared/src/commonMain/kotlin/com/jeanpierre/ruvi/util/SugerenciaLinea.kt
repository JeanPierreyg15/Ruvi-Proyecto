package com.jeanpierre.ruvi.util

import com.jeanpierre.ruvi.domain.PuntoGps

data class TrazaCandidata(val lineaId: String, val puntos: List<PuntoGps>)

private const val RADIO_SUGERENCIA_M = 150.0

/** Ambos extremos deben aproximarse a la misma traza, sin importar el sentido de marcha. */
fun sugerirLinea(grabacion: List<PuntoGps>, candidatas: List<TrazaCandidata>): TrazaCandidata? {
    if (grabacion.size < 2) return null
    val inicio = grabacion.first()
    val fin = grabacion.last()
    return candidatas.asSequence()
        .filter { it.puntos.size >= 2 }
        .mapNotNull { candidata ->
            val distanciaInicio = distanciaATraza(inicio, candidata.puntos)
            if (!(distanciaInicio < RADIO_SUGERENCIA_M)) return@mapNotNull null
            val distanciaFin = distanciaATraza(fin, candidata.puntos)
            if (distanciaFin < RADIO_SUGERENCIA_M) candidata to (distanciaInicio + distanciaFin) else null
        }
        .minByOrNull { it.second }?.first
}

private fun distanciaATraza(punto: PuntoGps, traza: List<PuntoGps>): Double {
    var menor = Double.POSITIVE_INFINITY
    for (i in 1..traza.lastIndex) {
        menor = minOf(menor, distanciaPuntoSegmento(punto, traza[i - 1], traza[i]))
    }
    return menor
}
