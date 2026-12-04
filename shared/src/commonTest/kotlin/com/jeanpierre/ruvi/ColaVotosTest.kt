package com.jeanpierre.ruvi

import app.cash.sqldelight.db.SqlDriver
import com.jeanpierre.ruvi.data.FuenteVotos
import com.jeanpierre.ruvi.data.VotoConfirmado
import com.jeanpierre.ruvi.data.VotoRepository
import com.jeanpierre.ruvi.data.iniciarSincronizacionVotos
import com.jeanpierre.ruvi.db.RuviDatabase
import com.jeanpierre.ruvi.domain.AuthRepository
import com.jeanpierre.ruvi.domain.Conectividad
import com.jeanpierre.ruvi.domain.EstadoSesion
import com.jeanpierre.ruvi.domain.EstadoVigencia
import com.jeanpierre.ruvi.domain.EstadoVoto
import com.jeanpierre.ruvi.domain.VigenciaLinea
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
abstract class ColaVotosTest {
    protected abstract fun crearDriver(): SqlDriver

    @Test
    fun invitadoNoEscribeYElVotoPendienteSoloSaleConSuCuentaYConexion() = conBase { db ->
        val auth = SesionVoto()
        val red = RedVoto()
        val fuente = FuenteDePrueba()
        val reloj = reloj()
        val repo = VotoRepository(db, fuente, reloj = reloj)
        assertFalse(repo.guardar("linea", null, true))
        assertNull(repo.observarMiVoto("linea", "A").first())
        assertTrue(repo.guardar("linea", "A", true))
        val reabierto = VotoRepository(db, fuente, reloj = reloj)
        iniciarSincronizacionVotos(reabierto, auth, red, backgroundScope, reloj)
        auth.sesion.value = EstadoSesion.Autenticada(null, "A")
        runCurrent()
        assertEquals(EstadoVoto.PENDIENTE, reabierto.observarMiVoto("linea", "A").first()?.estado)

        auth.sesion.value = EstadoSesion.Autenticada(null, "B")
        red.conectada.value = true
        runCurrent()
        assertNull(reabierto.observarMiVoto("linea", "B").first())
        assertTrue(fuente.llamadas.isEmpty())
        auth.sesion.value = EstadoSesion.Autenticada(null, "A")
        runCurrent()
        assertEquals(listOf("A"), fuente.llamadas.map { it.cuenta })
        assertEquals(EstadoVoto.SUBIDO, reabierto.observarMiVoto("linea", "A").first()?.estado)
        assertEquals(1L, reabierto.vigencias.first().getValue("linea").cantidad)
    }

    @Test
    fun unCambioMientrasSeEnviaConservaElMismoIdYElVotoMasNuevo() = conBase { db ->
        val fuente = FuenteDePrueba()
        val repo = VotoRepository(db, fuente)
        repo.guardar("linea", "A", true)
        fuente.alVotar = {
            assertEquals(EstadoVoto.SUBIENDO, repo.observarMiVoto("linea", "A").first()?.estado)
            repo.guardar("linea", "A", false)
        }
        repo.procesar("A")
        val pendiente = repo.observarMiVoto("linea", "A").first()
        assertEquals(EstadoVoto.PENDIENTE, pendiente?.estado)
        assertEquals(false, pendiente?.vigente)
        fuente.alVotar = {}
        repo.procesar("A")
        assertEquals(listOf(true, false), fuente.llamadas.map { it.vigente })
        assertEquals(1, fuente.llamadas.map { it.id }.distinct().size)
        assertEquals(EstadoVoto.SUBIDO, repo.observarMiVoto("linea", "A").first()?.estado)
        assertEquals(false, repo.observarMiVoto("linea", "A").first()?.vigente)
    }

    @Test
    fun reintentaConElMismoUuidYSeDetieneAlAgotarLosIntentos() = conBase { db ->
        val fuente = FuenteDePrueba().apply { fallo = true }
        val reloj = reloj()
        val repo = VotoRepository(db, fuente, reloj = reloj)
        val auth = SesionVoto().apply { sesion.value = EstadoSesion.Autenticada(null, "A") }
        val red = RedVoto().apply { conectada.value = true }
        repo.guardar("linea", "A", true)
        iniciarSincronizacionVotos(repo, auth, red, backgroundScope, reloj)
        runCurrent()
        assertEquals(1, fuente.llamadas.size)
        advanceTimeBy(14_000)
        runCurrent()
        assertEquals(4, fuente.llamadas.size)
        assertEquals(1, fuente.llamadas.distinct().size)
        advanceTimeBy(60_000)
        runCurrent()
        assertEquals(4, fuente.llamadas.size)
        assertEquals(EstadoVoto.ERROR, repo.observarMiVoto("linea", "A").first()?.estado)

        repo.reintentar("linea", "B")
        runCurrent()
        assertEquals(4, fuente.llamadas.size)
        fuente.fallo = false
        repo.reintentar("linea", "A")
        runCurrent()
        assertEquals(EstadoVoto.SUBIDO, repo.observarMiVoto("linea", "A").first()?.estado)
    }

    @Test
    fun laConsultaDelVotoPropioNoPisaUnCambioLocalPendiente() = conBase { db ->
        val fuente = FuenteDePrueba().apply { remoto = VotoConfirmado("id-remoto", true, 1_000) }
        val repo = VotoRepository(db, fuente)
        assertNull(repo.actualizarMiVoto("linea", "A"))
        assertEquals(true, repo.observarMiVoto("linea", "A").first()?.vigente)
        assertEquals(EstadoVoto.SUBIDO, repo.observarMiVoto("linea", "A").first()?.estado)

        repo.guardar("linea", "A", false)
        assertNull(repo.actualizarMiVoto("linea", "A"))
        assertEquals(false, repo.observarMiVoto("linea", "A").first()?.vigente)
        assertEquals(EstadoVoto.PENDIENTE, repo.observarMiVoto("linea", "A").first()?.estado)
    }

    @Test
    fun cargaElVotoDeUnaLineaFusionadaConElUuidYaEnCache() = conBase { db ->
        db.ruviQueries.insertarLineaDescargada("origen", "Combi 2", "combi", 1.0)
        db.ruviQueries.insertarVoto("id-remoto", "origen", "A", 1, 1_000, "subido")
        val fuente = FuenteDePrueba().apply { remoto = VotoConfirmado("id-remoto", true, 1_000) }
        val repo = VotoRepository(db, fuente)

        assertNull(repo.actualizarMiVoto("linea", "A"))
        assertEquals(true, repo.observarMiVoto("linea", "A").first()?.vigente)
        assertEquals(EstadoVoto.SUBIDO, repo.observarMiVoto("linea", "A").first()?.estado)
    }

    @Test
    fun conservaElVotoAnteriorAlMigrarDesdeB5() = runTest {
        val driver = crearDriver()
        try {
            RuviDatabase.Schema.create(driver)
            val db = RuviDatabase(driver)
            db.ruviQueries.insertarLineaDescargada("linea", "Combi 1", "combi", 1.0)
            driver.execute(null, "DROP TABLE VigenciaCache", 0)
            driver.execute(null, "ALTER TABLE TrazaRemota DROP COLUMN sentido", 0)
            driver.execute(null, "DROP TABLE Voto", 0)
            driver.execute(null, """
                CREATE TABLE Voto(id TEXT NOT NULL PRIMARY KEY,
                    linea_id TEXT NOT NULL REFERENCES Linea(id), usuario_id TEXT NOT NULL,
                    vigente INTEGER NOT NULL, creado_en INTEGER NOT NULL, estado_sync TEXT NOT NULL,
                    UNIQUE (usuario_id, linea_id))
            """.trimIndent(), 0)
            driver.execute(null, "INSERT INTO Voto VALUES ('anterior', 'linea', 'A', 1, 1234, 'pendiente')", 0)
            RuviDatabase.Schema.migrate(driver, 5, 6)
            val migrado = db.ruviQueries.votoDeUsuarioEnLinea("A", "linea").executeAsOne()
            assertEquals("anterior", migrado.id)
            assertEquals(1_234L, migrado.creado_en)
            assertEquals(0L, migrado.intentos)
            assertEquals("pendiente", migrado.estado_sync)
        } finally {
            driver.close()
        }
    }

    private fun conBase(prueba: suspend TestScope.(RuviDatabase) -> Unit) = runTest {
        val driver = crearDriver()
        try {
            RuviDatabase.Schema.create(driver)
            val db = RuviDatabase(driver)
            db.ruviQueries.insertarLineaDescargada("linea", "Combi 1", "combi", 1.0)
            prueba(db)
        } finally {
            driver.close()
        }
    }

    private fun TestScope.reloj() = object : Clock {
        override fun now() = Instant.fromEpochMilliseconds(currentTime)
    }

    private data class Peticion(val id: String, val cuenta: String, val vigente: Boolean)

    private class FuenteDePrueba : FuenteVotos {
        val llamadas = mutableListOf<Peticion>()
        var fallo = false
        var alVotar: suspend () -> Unit = {}
        var remoto: VotoConfirmado? = null

        override suspend fun votar(id: String, linea: String, cuenta: String, vigente: Boolean): VotoConfirmado {
            llamadas += Peticion(id, cuenta, vigente)
            alVotar()
            if (fallo) error("Sin respuesta")
            return VotoConfirmado(id, vigente, 1_000)
        }

        override suspend fun mio(linea: String, cuenta: String) = remoto
        override suspend fun vigencias(lineas: List<String>) =
            lineas.associateWith { VigenciaLinea(EstadoVigencia.SIN_CONFIRMAR, 1, 1_000, null) }
    }

    private class SesionVoto : AuthRepository {
        override val sesion = MutableStateFlow<EstadoSesion>(EstadoSesion.Invitado)
        override suspend fun registrarse(correo: String, contrasena: String) = error("No aplica")
        override suspend fun iniciarSesion(correo: String, contrasena: String) = error("No aplica")
        override suspend fun cerrarSesion() = error("No aplica")
        override suspend fun eliminarCuenta(cuenta: String, correo: String, contrasena: String) = error("No aplica")
    }

    private class RedVoto : Conectividad {
        override val conectada = MutableStateFlow(false)
    }
}
