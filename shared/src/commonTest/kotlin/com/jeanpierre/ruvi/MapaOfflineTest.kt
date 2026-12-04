package com.jeanpierre.ruvi

import com.jeanpierre.ruvi.domain.FalloRedMapa
import com.jeanpierre.ruvi.domain.LimiteMapaOffline
import com.jeanpierre.ruvi.domain.PresupuestoMapaOffline
import com.jeanpierre.ruvi.domain.RecuadroIca
import com.jeanpierre.ruvi.domain.RecuadroMapa
import com.jeanpierre.ruvi.domain.SesionRedMapaOffline
import com.jeanpierre.ruvi.domain.descargarEstilosEnOrden
import com.jeanpierre.ruvi.domain.estimarMapa
import com.jeanpierre.ruvi.domain.reintentarMapa
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class MapaOfflineTest {
    @Test
    fun sesionRedNuncaMantieneMasDeCuatroPeticionesVivas() = runTest {
        val sesion = SesionRedMapaOffline()
        val liberar = CompletableDeferred<Unit>()
        var vivas = 0
        var maximoVivas = 0

        val resultados = (1..12).map { numero ->
            async {
                sesion.peticion {
                    vivas++
                    maximoVivas = maxOf(maximoVivas, vivas)
                    try {
                        liberar.await()
                        numero
                    } finally {
                        vivas--
                    }
                }
            }
        }

        runCurrent()
        assertEquals(4, vivas)
        assertEquals(4, maximoVivas)

        liberar.complete(Unit)
        assertEquals((1..12).toList(), resultados.awaitAll())
        assertEquals(0, vivas)
        assertEquals(4, maximoVivas)
        sesion.detener()
    }

    @Test
    fun detenerCancelaYEsperaLasPeticionesEnVuelo() = runTest {
        val sesion = SesionRedMapaOffline()
        var vivas = 0
        var finalizadas = 0
        var iniciadas = 0
        val peticiones = (1..8).map {
            launch {
                try {
                    sesion.peticion {
                        vivas++
                        iniciadas++
                        try {
                            CompletableDeferred<Unit>().await()
                        } finally {
                            vivas--
                            finalizadas++
                        }
                    }
                } catch (_: CancellationException) {
                    // La cancelación de la sesión es el resultado esperado.
                }
            }
        }

        runCurrent()
        assertEquals(4, vivas)
        assertEquals(4, iniciadas)

        sesion.detener()
        peticiones.forEach { it.join() }

        assertEquals(0, vivas)
        assertEquals(4, finalizadas)
        assertTrue(peticiones.all { it.isCompleted })
    }

    @Test
    fun presupuestoCortaAntesDeAlcanzarElLimiteDeTeselasInyectado() = runTest {
        val presupuesto = PresupuestoMapaOffline(limiteTeselas = 4, limiteBytes = 1_000)
        repeat(3) { presupuesto.pedirTesela() }

        var rechazo = false
        try {
            presupuesto.pedirTesela()
        } catch (_: LimiteMapaOffline) {
            rechazo = true
        }
        assertTrue(rechazo, "No debe admitirse una tesela que alcance el límite")
    }

    @Test
    fun presupuestoCortaAntesDeAlcanzarElLimiteDeBytesInyectadoYLosCincuentaMb() = runTest {
        val inyectado = PresupuestoMapaOffline(limiteTeselas = 100, limiteBytes = 100)
        inyectado.consumirBytes(60)
        inyectado.consumirBytes(39)
        var rechazoInyectado = false
        try {
            inyectado.consumirBytes(1)
        } catch (_: LimiteMapaOffline) {
            rechazoInyectado = true
        }
        assertTrue(rechazoInyectado, "El presupuesto inyectado debe permanecer por debajo del límite")

        val predeterminado = PresupuestoMapaOffline()
        predeterminado.consumirBytes(49_999_999)
        var rechazo50Mb = false
        try {
            predeterminado.consumirBytes(1)
        } catch (_: LimiteMapaOffline) {
            rechazo50Mb = true
        }
        assertTrue(rechazo50Mb, "El total no debe alcanzar 50 MB")
    }

    @Test
    fun presupuestoReservaAntesDeLeerYConservaElLimiteAlReabrir() = runTest {
        var guardado = 0 to 0L
        val inicial = PresupuestoMapaOffline(4, 100, guardar = { teselas, bytes ->
            guardado = teselas to bytes
        })
        repeat(3) { inicial.pedirTesela() }
        inicial.consumirBytes(90)
        inicial.leerBytes(20) { reserva ->
            assertEquals(9, reserva)
            assertEquals(3 to 99L, guardado)
            reserva
        }

        val reabierto = PresupuestoMapaOffline(4, 100, guardado.first, guardado.second)
        assertFailsWith<LimiteMapaOffline> { reabierto.pedirTesela() }
        assertFailsWith<LimiteMapaOffline> { reabierto.leerBytes(1) { error("No debe leer") } }
    }

    @Test
    fun reintentarAplicaBackoffExponencialYTerminaTrasTresIntentos() = runTest {
        val tiempos = mutableListOf<Long>()
        var intentos = 0
        var falloFinal: FalloRedMapa? = null
        try {
            reintentarMapa {
                tiempos += currentTime
                intentos++
                throw FalloRedMapa()
            }
        } catch (error: FalloRedMapa) {
            falloFinal = error
        }

        assertTrue(falloFinal != null)
        assertEquals(3, intentos)
        assertEquals(listOf(0L, 1_000L, 3_000L), tiempos)
    }

    @Test
    fun reintentarRespetaRetryAfterYNoEsperaSiSuperaUnMinuto() = runTest {
        val tiempos = mutableListOf<Long>()
        var intentos = 0
        val resultado = reintentarMapa {
            tiempos += currentTime
            intentos++
            if (intentos == 1) throw FalloRedMapa(2_500)
            "descargado"
        }
        assertEquals("descargado", resultado)
        assertEquals(listOf(0L, 2_500L), tiempos)

        intentos = 0
        var falloLargo: FalloRedMapa? = null
        try {
            reintentarMapa {
                intentos++
                throw FalloRedMapa(60_001)
            }
        } catch (error: FalloRedMapa) {
            falloLargo = error
        }
        assertTrue(falloLargo != null)
        assertEquals(1, intentos)
    }

    @Test
    fun descargaEstilosEsSecuencialAunqueElPrimerBloqueSeSuspenda() = runTest {
        val primeroTermina = CompletableDeferred<Unit>()
        val iniciados = mutableListOf<String>()
        var activos = 0
        var maximosActivos = 0
        val descarga = async {
            descargarEstilosEnOrden(listOf("claro", "oscuro", "3d")) { estilo ->
                iniciados += estilo
                activos++
                maximosActivos = maxOf(maximosActivos, activos)
                try {
                    if (estilo == "claro") primeroTermina.await()
                } finally {
                    activos--
                }
            }
        }

        runCurrent()
        assertEquals(listOf("claro"), iniciados)
        assertEquals(1, activos)

        primeroTermina.complete(Unit)
        descarga.await()
        assertEquals(listOf("claro", "oscuro", "3d"), iniciados)
        assertEquals(1, maximosActivos)
        assertEquals(0, activos)
    }

    @Test
    fun estimacionUsaElRecuadroDeIcaYUnRecorteReduceLasTeselas() {
        val ica = estimarMapa()
        val recortado = estimarMapa(
            RecuadroMapa(oeste = -75.77, sur = -14.10, este = -75.73, norte = -14.06)
        )

        assertEquals(RecuadroMapa(-75.81, -14.14, -75.665, -14.005), RecuadroIca)
        assertEquals(estimarMapa(RecuadroIca), ica)
        assertTrue(ica.zoomMaximo >= 10)
        assertTrue(ica.teselas < 3_000)
        assertTrue(ica.bytes < 50_000_000L)
        assertEquals(2_000_000L + ica.teselas * 60_000L, ica.bytes)
        assertTrue(recortado.teselas < ica.teselas)
        assertTrue(recortado.zoomMaximo >= ica.zoomMaximo)
        assertTrue(recortado.bytes < 50_000_000L)
    }
}
