package com.jeanpierre.ruvi

import app.cash.sqldelight.db.SqlDriver
import com.jeanpierre.ruvi.data.FuenteModeracion
import com.jeanpierre.ruvi.data.ModeracionRepository
import com.jeanpierre.ruvi.data.proximoCupoModeracionMs
import com.jeanpierre.ruvi.db.ModeracionPendiente
import com.jeanpierre.ruvi.db.RuviDatabase
import com.jeanpierre.ruvi.domain.CandidataFusion
import com.jeanpierre.ruvi.domain.MotivoReporte
import com.jeanpierre.ruvi.domain.ObjetivoReporte
import com.jeanpierre.ruvi.domain.ResultadoSolicitud
import com.jeanpierre.ruvi.domain.RevisionPendiente
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

abstract class ColaModeracionTest {
    protected abstract fun crearDriver(): SqlDriver

    @Test
    fun unReportePorCuentaYContenidoAunqueCambieElMotivo() = conBase { db ->
        val repo = ModeracionRepository(db, null)
        assertIs<ResultadoSolicitud.Error>(repo.reportar(null, "linea", ObjetivoReporte.LINEA, "linea",
            MotivoReporte.DUPLICADA, ""))
        assertEquals(ResultadoSolicitud.Guardada, repo.reportar("A", "linea", ObjetivoReporte.LINEA, "linea",
            MotivoReporte.DUPLICADA, ""))
        assertIs<ResultadoSolicitud.Error>(repo.reportar("A", "linea", ObjetivoReporte.LINEA, "linea",
            MotivoReporte.RUTA_INCORRECTA, ""))
        assertEquals(ResultadoSolicitud.Guardada, repo.reportar("B", "linea", ObjetivoReporte.LINEA, "linea",
            MotivoReporte.OTRO, ""))
        assertEquals(1, repo.observarSolicitudes("A").first().size)
        assertEquals(1, repo.observarSolicitudes("B").first().size)
    }

    @Test
    fun conservaUuidYContenidoTrasUnFalloYNoMezclaCuentas() = conBase { db ->
        var ahora = 10_000L
        val reloj = object : Clock {
            override fun now() = Instant.fromEpochMilliseconds(ahora)
        }
        val fuente = FuentePrueba()
        val repo = ModeracionRepository(db, fuente, reloj = reloj)
        assertEquals(ResultadoSolicitud.Guardada, repo.proponer("A", "origen", "destino"))
        assertIs<ResultadoSolicitud.Error>(repo.proponer("A", "origen", "destino"))
        repo.procesar("B")
        assertEquals(emptyList(), fuente.envios)
        repo.procesar("A")
        assertEquals("error", repo.observarSolicitudes("A").first().single().estado)
        repo.procesar("A")
        assertEquals(1, fuente.envios.size)
        ahora += 2_000
        repo.procesar("A")
        assertEquals(2, fuente.envios.size)
        assertEquals(fuente.envios.first().id, fuente.envios.last().id)
        assertEquals("destino", fuente.envios.last().objetivo_id)
        assertEquals("enviada", repo.observarSolicitudes("A").first().single().estado)
        assertNull(repo.siguiente("A"))
    }

    @Test
    fun elReintentoPorCupoEsAlComienzoDelSiguienteDiaUtc() {
        val dia = 1.days.inWholeMilliseconds
        assertEquals(dia + 1_000, proximoCupoModeracionMs(0))
        assertEquals(dia + 1_000, proximoCupoModeracionMs(dia - 1))
        assertEquals(2 * dia + 1_000, proximoCupoModeracionMs(dia))
    }

    private fun conBase(prueba: suspend (RuviDatabase) -> Unit) = runTest {
        val driver = crearDriver()
        try {
            RuviDatabase.Schema.create(driver)
            prueba(RuviDatabase(driver))
        } finally {
            driver.close()
        }
    }

    private class FuentePrueba : FuenteModeracion {
        val envios = mutableListOf<ModeracionPendiente>()

        override suspend fun enviar(solicitud: ModeracionPendiente) {
            envios += solicitud
            if (envios.size == 1) error("Sin conexión")
        }

        override suspend fun lineaActual(id: String) = null
        override suspend fun candidatas(id: String) = emptyList<CandidataFusion>()
        override suspend fun esAdmin() = false
        override suspend fun pendientes(despues: RevisionPendiente?) = emptyList<RevisionPendiente>()
    }
}
