package com.jeanpierre.ruvi

import com.jeanpierre.ruvi.domain.PuntoGps
import com.jeanpierre.ruvi.util.FiltroGps
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FiltroGpsTest {

    private fun punto(lat: Double, lon: Double, tiempoMs: Long, precision: Float? = 5f) =
        PuntoGps(lat, lon, tiempoMs, precision)

    @Test
    fun descartaPuntoConPrecisionMala() {
        val filtro = FiltroGps()
        assertFalse(filtro.aceptar(punto(-14.0, -75.0, 0, precision = 100f)))
    }

    @Test
    fun aceptaDesplazamientoRazonable() {
        val filtro = FiltroGps()
        assertTrue(filtro.aceptar(punto(-14.0, -75.0, 0)))
        // ~11 m en 3 s
        assertTrue(filtro.aceptar(punto(-14.0001, -75.0, 3_000)))
    }

    @Test
    fun descartaSaltoImposible() {
        val filtro = FiltroGps()
        assertTrue(filtro.aceptar(punto(-14.0, -75.0, 0)))
        // ~1.1 km en 1 s => > 40 m/s
        assertFalse(filtro.aceptar(punto(-14.01, -75.0, 1_000)))
    }

    @Test
    fun primerPuntoErroneoNoBloqueaTodaLaTraza() {
        val filtro = FiltroGps(saltosParaReanclar = 3)

        // Primer punto malo (por ejemplo el emulador en California).
        assertTrue(filtro.aceptar(punto(37.0, -120.0, 0)))

        var aceptados = 0
        for (i in 1..6) {
            val lat = -14.0 - i * 0.0001
            if (filtro.aceptar(punto(lat, -75.0, i * 3_000L))) aceptados++
        }

        assertTrue(aceptados >= 1, "Tras reanclar debería aceptar puntos buenos")
    }
}
