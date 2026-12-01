package com.jeanpierre.ruvi

import com.jeanpierre.ruvi.domain.PuntoGps
import com.jeanpierre.ruvi.util.simplificarRuta
import kotlin.test.Test
import kotlin.test.assertEquals

class SimplificacionTest {

    private fun punto(lat: Double, lon: Double, tiempoMs: Long) =
        PuntoGps(lat, lon, tiempoMs, 5f)

    @Test
    fun unaLineaRectaSeReduceASusExtremos() {
        val puntos = (0..4).map { punto(-14.0, -75.0 - it * 0.0001, it * 1_000L) }
        val simplificada = simplificarRuta(puntos, toleranciaM = 5.0)

        assertEquals(2, simplificada.size)
        assertEquals(puntos.first(), simplificada.first())
        assertEquals(puntos.last(), simplificada.last())
    }

    @Test
    fun conservaUnDesvioMayorALaTolerancia() {
        val inicio = punto(-14.0, -75.0, 0)
        val desvio = punto(-13.999, -75.0, 1_000) // ~111 m al norte
        val fin = punto(-14.0, -75.001, 2_000)

        val simplificada = simplificarRuta(listOf(inicio, desvio, fin), toleranciaM = 5.0)

        assertEquals(3, simplificada.size)
    }

    @Test
    fun conDosPuntosNoCambiaNada() {
        val puntos = listOf(punto(-14.0, -75.0, 0), punto(-14.001, -75.001, 1_000))
        assertEquals(puntos, simplificarRuta(puntos))
    }
}
