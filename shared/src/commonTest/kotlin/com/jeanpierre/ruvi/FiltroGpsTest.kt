package com.jeanpierre.ruvi

import com.jeanpierre.ruvi.domain.BorradorGrabacion
import com.jeanpierre.ruvi.domain.Grabador
import com.jeanpierre.ruvi.domain.ParametrosGps
import com.jeanpierre.ruvi.domain.PuntoGps
import com.jeanpierre.ruvi.domain.UbicacionProvider
import com.jeanpierre.ruvi.util.FiltroGps
import kotlin.test.Test
import kotlin.test.assertEquals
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
    fun aceptaElUmbralInicialYLuegoElMaximoEnLosPuntosSiguientes() {
        val ahoraMs = 0L
        val filtro = FiltroGps(ahoraMs = { ahoraMs })
        val inicial = ParametrosGps.PRECISION_INICIAL_M
        val limite = ParametrosGps.PRECISION_MAXIMA_M
        listOf(null, Float.NaN, Float.POSITIVE_INFINITY, -1f, inicial + 0.1f, limite + 0.1f)
            .forEach { precision ->
                assertFalse(filtro.aceptar(punto(-14.0, -75.0, 0, precision)))
            }
        assertTrue(filtro.aceptar(punto(-14.0, -75.0, 0, inicial)))
        assertTrue(filtro.aceptar(punto(-14.0001, -75.0, 2_000, limite)))
        assertFalse(filtro.aceptar(punto(-14.0002, -75.0, 4_000, limite + 0.1f)))
    }

    @Test
    fun mideLosCincoMetrosDesdeElUltimoPuntoAceptado() {
        val filtro = FiltroGps()
        assertTrue(filtro.aceptar(punto(-14.0, -75.0, 0)))
        assertFalse(filtro.aceptar(punto(-14.000044, -75.0, 2_000))) // 4.9 m
        assertTrue(filtro.aceptar(punto(-14.000046, -75.0, 4_000))) // 5.1 m desde el primero
    }

    @Test
    fun grabadorPersisteLaPrimeraUbicacionBuenaYReiniciaElFiltroEnCadaInicio() {
        lateinit var emitir: (PuntoGps) -> Unit
        val proveedor = object : UbicacionProvider {
            override fun iniciar(onPunto: (PuntoGps) -> Unit) { emitir = onPunto }
            override fun detener() = Unit
        }
        val guardados = mutableListOf<PuntoGps>()
        val borrador = object : BorradorGrabacion {
            override fun iniciar() = limpiar()
            override fun agregar(punto: PuntoGps) { guardados.add(punto) }
            override fun puntos() = guardados.toList()
            override fun limpiar() = guardados.clear()
        }
        val grabador = Grabador(proveedor, borrador)
        grabador.iniciar()
        emitir(punto(37.0, -120.0, 0, 50f))
        emitir(punto(-14.0, -75.0, 2_000, null))
        emitir(punto(-14.0, -75.0, 3_000, ParametrosGps.PRECISION_INICIAL_M + 0.1f))
        assertTrue(grabador.puntos.isEmpty())
        assertTrue(guardados.isEmpty())

        val primero = punto(-14.0, -75.0, 4_000, ParametrosGps.PRECISION_INICIAL_M)
        val segundo = punto(-14.0001, -75.0, 7_000, ParametrosGps.PRECISION_MAXIMA_M)
        emitir(primero)
        emitir(segundo)
        assertEquals(listOf(primero, segundo), grabador.puntos.toList())
        assertEquals(listOf(primero, segundo), guardados)

        grabador.detener()
        grabador.iniciar()
        emitir(punto(-14.0, -75.0, 8_000, ParametrosGps.PRECISION_INICIAL_M + 0.1f))
        assertTrue(grabador.puntos.isEmpty())
        assertTrue(guardados.isEmpty())
    }

    @Test
    fun grabadorRelajaLaPrecisionTrasLaEsperaYReiniciaElPlazoEnCadaGrabacion() {
        lateinit var emitir: (PuntoGps) -> Unit
        val proveedor = object : UbicacionProvider {
            override fun iniciar(onPunto: (PuntoGps) -> Unit) { emitir = onPunto }
            override fun detener() = Unit
        }
        val guardados = mutableListOf<PuntoGps>()
        val borrador = object : BorradorGrabacion {
            override fun iniciar() = limpiar()
            override fun agregar(punto: PuntoGps) { guardados.add(punto) }
            override fun puntos() = guardados.toList()
            override fun limpiar() = guardados.clear()
        }
        var ahoraMs = 0L
        val filtro = FiltroGps(ahoraMs = { ahoraMs })
        val grabador = Grabador(proveedor, borrador, filtro)
        val precisionFloja = ParametrosGps.PRECISION_INICIAL_M + 1f
        grabador.iniciar()

        emitir(punto(-14.0, -75.0, 0, precisionFloja))
        ahoraMs = ParametrosGps.ESPERA_PRECISION_INICIAL_MS - 1
        emitir(punto(-14.0, -75.0, 2_000, precisionFloja))
        assertTrue(grabador.puntos.isEmpty())
        assertTrue(guardados.isEmpty())

        ahoraMs++
        val primero = punto(-14.0, -75.0, 4_000, precisionFloja)
        val segundo = punto(-14.0001, -75.0, 7_000, ParametrosGps.PRECISION_MAXIMA_M)
        emitir(primero)
        emitir(segundo)
        assertEquals(listOf(primero, segundo), grabador.puntos.toList())
        assertEquals(listOf(primero, segundo), guardados)

        grabador.detener()
        grabador.iniciar()
        emitir(punto(-14.0, -75.0, 8_000, precisionFloja))
        ahoraMs += ParametrosGps.ESPERA_PRECISION_INICIAL_MS - 1
        emitir(punto(-14.0, -75.0, 10_000, precisionFloja))
        assertTrue(grabador.puntos.isEmpty())
        assertTrue(guardados.isEmpty())

        ahoraMs++
        val primeroTrasReiniciar = punto(-14.0, -75.0, 12_000, precisionFloja)
        emitir(primeroTrasReiniciar)
        assertEquals(listOf(primeroTrasReiniciar), grabador.puntos.toList())
        assertEquals(listOf(primeroTrasReiniciar), guardados)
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
