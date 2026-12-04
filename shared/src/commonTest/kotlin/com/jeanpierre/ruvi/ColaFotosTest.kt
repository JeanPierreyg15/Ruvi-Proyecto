package com.jeanpierre.ruvi

import app.cash.sqldelight.db.SqlDriver
import com.jeanpierre.ruvi.data.FotoRemota
import com.jeanpierre.ruvi.data.FotosRepository
import com.jeanpierre.ruvi.data.FuenteFotos
import com.jeanpierre.ruvi.data.RutaRepository
import com.jeanpierre.ruvi.data.iniciarSincronizacionFotos
import com.jeanpierre.ruvi.db.RuviDatabase
import com.jeanpierre.ruvi.domain.AuthRepository
import com.jeanpierre.ruvi.domain.Conectividad
import com.jeanpierre.ruvi.domain.DestinoTraza
import com.jeanpierre.ruvi.domain.EstadoSesion
import com.jeanpierre.ruvi.domain.PuntoGps
import com.jeanpierre.ruvi.domain.Ruta
import com.jeanpierre.ruvi.domain.Sentido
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
abstract class ColaFotosTest {
    protected abstract fun crearDriver(): SqlDriver
    private val jpeg = byteArrayOf(1, 2, 3)

    @Test
    fun migrarConservaLasTrazasYReconoceSusLineasYaPublicadas() = runTest {
        val driver = crearDriver()
        try {
            RuviDatabase.Schema.create(driver)
            val db = RuviDatabase(driver)
            val q = db.ruviQueries
            publicarLinea(db)
            q.insertarTraza("remota", "linea", 500.0, 20, 1_000, "ida", "A")
            q.iniciarSincronizacion("remota", "A")
            q.tomarSincronizacion("remota")
            q.finalizarSincronizacion("sincronizado", null, 0, 0, 1, "remota", 0)
            q.insertarLinea("privada", "Combi 2", "combi", 1.0)
            driver.execute(null, "DROP TABLE FotoPublica", 0)
            driver.execute(null, "DROP TABLE FotoLocal", 0)
            driver.execute(null, "ALTER TABLE Linea DROP COLUMN publicada", 0)

            RuviDatabase.Schema.migrate(driver, 4, 5)
            assertEquals(1L, q.lineaPorId("linea").executeAsOne().publicada)
            assertEquals(0L, q.lineaPorId("privada").executeAsOne().publicada)
            assertEquals("A", RutaRepository(db).listar().single().usuarioId)
            assertTrue(FotosRepository(db, RemotoDePrueba()).agregar("linea", "A", jpeg))
        } finally {
            driver.close()
        }
    }

    @Test
    fun esperaLaPublicacionDeLaLineaYLaCuentaCorrectaConConexion() = conBase { db ->
        val rutas = RutaRepository(db)
        val puntos = listOf(PuntoGps(-14.06, -75.72, 1000), PuntoGps(-14.07, -75.72, 2000))
        rutas.guardar(Ruta("ruta", puntos, 1000.0, 1), DestinoTraza.Nueva("Combi 1", "combi", 1.0),
            Sentido.IDA, "A", listOf(jpeg))
        val linea = rutas.listar().single().linea.id
        val remoto = RemotoDePrueba()
        val reloj = reloj()
        val repo = FotosRepository(db, remoto, reloj)
        val auth = SesionDePrueba()
        val red = RedDePrueba()
        iniciarSincronizacionFotos(repo, auth, red, backgroundScope, reloj)
        auth.sesion.value = EstadoSesion.Autenticada(null, "A")
        runCurrent()
        assertTrue(remoto.subidas.isEmpty())
        red.conectada.value = true
        runCurrent()
        assertTrue(remoto.subidas.isEmpty())

        auth.sesion.value = EstadoSesion.Autenticada(null, "B")
        db.ruviQueries.marcarLineaPublicada(linea)
        runCurrent()
        assertTrue(repo.observar(linea, "B").first().isEmpty())
        assertTrue(remoto.subidas.isEmpty())
        auth.sesion.value = EstadoSesion.Autenticada(null, "A")
        runCurrent()
        assertEquals("A", remoto.subidas.single().usuario)
        assertEquals("subida", repo.observar(linea, "A").first().single().estado)
    }

    @Test
    fun reintentaSinDuplicarElUuidYSeDetieneTrasCuatroIntentos() = conBase { db ->
        publicarLinea(db)
        val remoto = RemotoDePrueba().apply { perderRespuesta = true }
        val reloj = reloj()
        val repo = FotosRepository(db, remoto, reloj)
        assertTrue(repo.agregar("linea", "A", jpeg))
        val auth = SesionDePrueba().apply { sesion.value = EstadoSesion.Autenticada(null, "A") }
        val red = RedDePrueba().apply { conectada.value = true }
        iniciarSincronizacionFotos(repo, auth, red, backgroundScope, reloj)
        runCurrent()
        assertEquals(1, remoto.subidas.size)
        advanceTimeBy(14_000)
        runCurrent()
        assertEquals(4, remoto.subidas.size)
        advanceTimeBy(60_000)
        runCurrent()
        val foto = repo.observar("linea", "A").first().single()
        assertEquals("error", foto.estado)
        assertEquals(setOf(foto.id), remoto.subidas.map { it.id }.toSet())
        assertEquals(1, remoto.publicadas.size)
        remoto.perderRespuesta = false
        repo.reintentar(foto.id, "B")
        runCurrent()
        assertEquals(4, remoto.subidas.size)
        repo.reintentar(foto.id, "A")
        runCurrent()
        assertEquals("subida", repo.observar("linea", "A").first().single().estado)
    }

    @Test
    fun cuentaLasFotosLocalesYRemotasSinDuplicarlasYSeparaLosCupos() = conBase { db ->
        publicarLinea(db)
        val remoto = RemotoDePrueba().apply { publicadas["otra"] = FotoRemota("otra", "A") }
        val repo = FotosRepository(db, remoto)
        repo.actualizar("linea")
        repeat(2) { assertTrue(repo.agregar("linea", "A", jpeg)) }
        assertFalse(repo.agregar("linea", "A", jpeg))
        assertTrue(repo.agregar("linea", "B", jpeg))
        assertEquals(3, repo.observar("linea", "A").first().size)
        repo.procesar("A")
        assertEquals(3, repo.observar("linea", "A").first().size)
    }

    @Test
    fun conservaUnBorradoSinConexionYNoPermiteQueOtraCuentaLoEjecute() = conBase { db ->
        publicarLinea(db)
        val remoto = RemotoDePrueba().apply { publicadas["foto"] = FotoRemota("foto", "A") }
        val reloj = reloj()
        val repo = FotosRepository(db, remoto, reloj)
        repo.actualizar("linea")
        assertFalse(repo.solicitarBorrado("foto", "B"))
        assertTrue(repo.solicitarBorrado("foto", "A"))
        val reabierto = FotosRepository(db, remoto, reloj)
        assertTrue(reabierto.observar("linea", "A").first().single().borrar)
        val auth = SesionDePrueba().apply { sesion.value = EstadoSesion.Autenticada(null, "B") }
        val red = RedDePrueba().apply { conectada.value = true }
        iniciarSincronizacionFotos(reabierto, auth, red, backgroundScope, reloj)
        runCurrent()
        assertTrue(remoto.borradas.isEmpty())

        red.conectada.value = false
        auth.sesion.value = EstadoSesion.Autenticada(null, "A")
        runCurrent()
        assertTrue(remoto.borradas.isEmpty())
        red.conectada.value = true
        runCurrent()
        assertEquals(listOf(FotoRemota("foto", "A")), remoto.borradas)
        assertTrue(reabierto.observar("linea", "A").first().isEmpty())
    }

    @Test
    fun descartarUnaFotoQueNuncaSeEnvioLiberaSuCupoSinPedirLaNube() = conBase { db ->
        publicarLinea(db)
        val remoto = RemotoDePrueba()
        val repo = FotosRepository(db, remoto)
        assertTrue(repo.agregar("linea", "A", jpeg))
        val id = repo.observar("linea", "A").first().single().id
        assertFalse(repo.solicitarBorrado(id, "B"))
        assertTrue(repo.solicitarBorrado(id, "A"))
        assertNull(repo.siguiente("A"))
        assertTrue(remoto.borradas.isEmpty())
        assertTrue(repo.agregar("linea", "A", jpeg))
        assertNotNull(repo.siguiente("A"))
    }

    @Test
    fun borrarMientrasSeSubeNoRestauraLaFotoComoSubida() = conBase { db ->
        publicarLinea(db)
        val remoto = RemotoDePrueba()
        val repo = FotosRepository(db, remoto)
        assertTrue(repo.agregar("linea", "A", jpeg))
        val id = repo.observar("linea", "A").first().single().id
        remoto.alSubir = { assertTrue(repo.solicitarBorrado(id, "A")) }
        repo.procesar("A")
        assertTrue(repo.observar("linea", "A").first().single().borrar)
        repo.procesar("A")
        assertTrue(repo.observar("linea", "A").first().isEmpty())
        assertTrue(remoto.publicadas.isEmpty())
    }

    private fun publicarLinea(db: RuviDatabase) {
        db.ruviQueries.insertarLineaDescargada("linea", "Combi 1", "combi", 1.0)
    }

    private fun TestScope.reloj() = object : Clock {
        override fun now() = Instant.fromEpochMilliseconds(currentTime)
    }

    private fun conBase(prueba: suspend TestScope.(RuviDatabase) -> Unit) = runTest {
        val driver = crearDriver()
        try {
            RuviDatabase.Schema.create(driver)
            prueba(RuviDatabase(driver))
        } finally {
            driver.close()
        }
    }

    private class RemotoDePrueba : FuenteFotos {
        val publicadas = mutableMapOf<String, FotoRemota>()
        val subidas = mutableListOf<FotoRemota>()
        val borradas = mutableListOf<FotoRemota>()
        var perderRespuesta = false
        var alSubir: () -> Unit = {}

        override suspend fun subir(foto: FotoRemota, linea: String, jpeg: ByteArray) {
            subidas += foto
            publicadas[foto.id] = foto
            alSubir()
            if (perderRespuesta) error("Respuesta perdida")
        }

        override suspend fun borrar(foto: FotoRemota) {
            borradas += foto
            publicadas.remove(foto.id)
        }

        override suspend fun listar(linea: String) = publicadas.values.toList()
        override suspend fun descargar(foto: FotoRemota) = byteArrayOf(1, 2, 3)
    }

    private class SesionDePrueba : AuthRepository {
        override val sesion = MutableStateFlow<EstadoSesion>(EstadoSesion.Invitado)
        override suspend fun registrarse(correo: String, contrasena: String) = error("No aplica")
        override suspend fun iniciarSesion(correo: String, contrasena: String) = error("No aplica")
        override suspend fun cerrarSesion() = error("No aplica")
        override suspend fun eliminarCuenta(cuenta: String, correo: String, contrasena: String) = error("No aplica")
    }

    private class RedDePrueba : Conectividad {
        override val conectada = MutableStateFlow(false)
    }
}
