package com.jeanpierre.ruvi.data

import com.jeanpierre.ruvi.domain.PuntoGps
import com.jeanpierre.ruvi.util.simplificarRuta
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

private const val MAXIMO_PUNTOS_SUBIDA = 2_000

internal fun geometriaParaSubir(puntos: List<PuntoGps>): JsonArray {
    require(puntos.size >= 2)
    val simplificados = simplificarRuta(puntos)
    val limitados = if (simplificados.size <= MAXIMO_PUNTOS_SUBIDA) {
        simplificados
    } else {
        // Muestreo uniforme de los puntos restantes, incluyendo los dos extremos.
        List(MAXIMO_PUNTOS_SUBIDA) { indice ->
            val posicion = indice.toLong() * simplificados.lastIndex / (MAXIMO_PUNTOS_SUBIDA - 1)
            simplificados[posicion.toInt()]
        }
    }
    return codificarCoordenadas(limitados)
}

internal fun codificarCoordenadas(puntos: List<PuntoGps>): JsonArray =
    JsonArray(puntos.map { punto ->
        JsonArray(listOf(JsonPrimitive(punto.lon), JsonPrimitive(punto.lat)))
    })
