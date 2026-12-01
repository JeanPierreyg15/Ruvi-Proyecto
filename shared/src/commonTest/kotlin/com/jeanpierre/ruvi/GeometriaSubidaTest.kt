package com.jeanpierre.ruvi

import com.jeanpierre.ruvi.data.geometriaParaSubir
import com.jeanpierre.ruvi.domain.PuntoGps
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

class GeometriaSubidaTest {
    @Test
    fun simplificaYEnviaSoloLongitudYLatitud() {
        val puntos = listOf(
            PuntoGps(-14.06, -75.73, 100, 3f),
            PuntoGps(-14.06, -75.725, 200, 4f),
            PuntoGps(-14.06, -75.72, 300, 5f)
        )
        assertEquals(JsonArray(listOf(coordenadas(puntos.first()), coordenadas(puntos.last()))), geometriaParaSubir(puntos))
    }

    @Test
    fun limitaElTamanoYConservaLosExtremos() {
        val puntos = List(2_300) { indice ->
            val latitud = if (indice % 2 == 0) -14.060 else -14.061
            PuntoGps(latitud, -75.73 + indice * 0.00001, indice.toLong(), 3f)
        }
        val geometria = geometriaParaSubir(puntos)
        assertEquals(2_000, geometria.size)
        assertEquals(coordenadas(puntos.first()), geometria.first())
        assertEquals(coordenadas(puntos.last()), geometria.last())
    }

    private fun coordenadas(punto: PuntoGps) = JsonArray(listOf(JsonPrimitive(punto.lon), JsonPrimitive(punto.lat)))
}
