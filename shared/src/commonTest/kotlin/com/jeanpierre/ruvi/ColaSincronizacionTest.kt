package com.jeanpierre.ruvi

import app.cash.sqldelight.db.SqlDriver
import com.jeanpierre.ruvi.data.RutaRepository
import com.jeanpierre.ruvi.data.SincronizacionRepositorySupabase
import com.jeanpierre.ruvi.data.demoraCupoSubidaMs
import com.jeanpierre.ruvi.data.esRechazoPermanente
import com.jeanpierre.ruvi.data.hayPendientesDeOtraCuenta
import com.jeanpierre.ruvi.data.visiblesPara
import com.jeanpierre.ruvi.db.RuviDatabase
import com.jeanpierre.ruvi.domain.AuthRepository
import com.jeanpierre.ruvi.domain.Conectividad
import com.jeanpierre.ruvi.domain.DestinoTraza
import com.jeanpierre.ruvi.domain.EstadoSesion
import com.jeanpierre.ruvi.domain.PuntoGps
import com.jeanpierre.ruvi.domain.Ruta
import com.jeanpierre.ruvi.domain.Sentido
import com.jeanpierre.ruvi.domain.SincronizadorRutas
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import io.ktor.client.HttpClient
import io.ktor.client.call.HttpClientCall
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.HttpResponseData
import io.ktor.http.Headers
import io.ktor.http.HttpProtocolVersion
import io.ktor.http.HttpStatusCode
import io.ktor.util.date.GMTDate
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.InternalAPI
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.Uuid

@OptIn(ExperimentalCoroutinesApi::class)
abstract class ColaSincronizacionTest {
    protected abstract fun crearDriver(): SqlDriver

    @Test
    fun migrarDesdeB3ConservaLosPuntosYEncolaLaTraza() = conBase { driver, db ->
        val rutas = RutaRepository(db)
        val id = guardarRuta(rutas)
        driver.execute(null, "DROP VIEW ColaTrazas", 0)
        driver.execute(null, "DROP TABLE SincronizacionTraza", 0)
        driver.execute(null, "DROP TABLE TrazaRemota", 0)
        driver.execute(null, "DROP TABLE ZonaDescargada", 0)
        driver.execute(null, "DROP TABLE BorradoTrazaLocal", 0)
        driver.execute(null, "DROP INDEX Traza_usuario_id_idx", 0)
        driver.execute(null, "ALTER TABLE Traza DROP COLUMN usuario_id", 0)
        RuviDatabase.Schema.migrate(driver, 1, 4)
        val repo = SincronizacionRepositorySupabase(db) { _, _ -> error("No debe usar la red") }

        assertTrue(repo.pendientes("primera-cuenta").isEmpty())
        assertEquals(2, rutas.puntos(id).size)
        assertTrue(repo.solicitarBorrado(id, null))
        assertTrue(repo.pendientes("primera-cuenta").isEmpty())
        assertTrue(rutas.puntos(id).isEmpty())
        assertEquals(1, rutas.listarLineas().size)
    }

    @Test
    fun reintentaConElMismoUuidSiSePierdeLaRespuesta() = conBase { _, db ->
        val rutas = RutaRepository(db)
        val id = guardarRuta(rutas)
        val solicitudes = mutableListOf<JsonObject>()
        val estados = mutableListOf<String>()
        backgroundScope.launch { rutas.rutas.collect { estados += it.single().traza.estadoSync } }
        val repo = SincronizacionRepositorySupabase(db) { funcion, datos ->
            assertEquals("subir_traza", funcion)
            solicitudes += datos
            runCurrent()
            if (solicitudes.size == 1) error("El servidor guardó, pero no llegó la respuesta")
        }
        runCurrent()
        repo.adoptarInvitadas("dueña")
        val trabajo = repo.pendientes("dueña").single()
        repo.procesar(trabajo, "dueña")
        runCurrent()
        assertEquals(1L, repo.pendientes("dueña").single().intentos)
        assertTrue(repo.pendientes("otra").isEmpty())
        repo.reintentar(id, "otra")
        assertEquals(1L, repo.pendientes("dueña").single().intentos)
        repo.reintentar(id, "dueña")
        runCurrent()
        repo.procesar(repo.pendientes("dueña").single(), "dueña")
        runCurrent()
        repo.procesar(trabajo, "dueña")

        assertEquals(2, solicitudes.size)
        assertEquals(solicitudes[0], solicitudes[1])
        assertEquals(id, solicitudes[0].getValue("p_traza_id").jsonPrimitive.content)
        assertEquals(rutas.listarLineas().single().id, solicitudes[0].getValue("p_linea_id").jsonPrimitive.content)
        assertEquals(listOf("pendiente", "subiendo", "error", "pendiente", "subiendo", "sincronizado"), estados.distinctConsecutivos())
        assertTrue(repo.pendientes("dueña").isEmpty())
    }

    @Test
    fun esperaSesionYRedAplicaDemoraExponencialYSeDetiene() = conBase { _, db ->
        val rutas = RutaRepository(db)
        val id = guardarRuta(rutas)
        val reloj = object : Clock {
            override fun now() = Instant.fromEpochMilliseconds(currentTime)
        }
        val intentos = mutableListOf<Long>()
        val repo = SincronizacionRepositorySupabase(db, reloj) { _, _ ->
            intentos += currentTime
            error("Sin respuesta")
        }
        val auth = AuthDePrueba()
        val conexion = RedDePrueba()
        val sincronizador = SincronizadorRutas(repo, auth, conexion, backgroundScope, reloj)
        conexion.conectada.value = true
        runCurrent()
        assertTrue(intentos.isEmpty())
        conexion.conectada.value = false
        auth.sesion.value = EstadoSesion.Autenticada(null, "dueña")
        runCurrent()
        assertTrue(intentos.isEmpty())

        conexion.conectada.value = true
        runCurrent()
        assertEquals(listOf(0L), intentos)
        assertEquals(2_000L, repo.pendientes("dueña").single().proximoIntentoMs)
        sincronizador.solicitarRevision()
        advanceTimeBy(14_000)
        runCurrent()
        assertEquals(listOf(0L, 2_000L, 6_000L, 14_000L), intentos)
        assertEquals(4L, repo.pendientes("dueña").single().intentos)
        assertEquals("error", rutas.listar().single().traza.estadoSync)
        assertNotNull(rutas.listar().single().ultimoError)

        sincronizador.solicitarRevision()
        advanceTimeBy(60_000)
        runCurrent()
        assertEquals(4, intentos.size)
        repo.reintentar(id, "dueña")
        assertEquals(0L, repo.pendientes("dueña").single().intentos)
        assertEquals(0L, repo.pendientes("dueña").single().proximoIntentoMs)
        sincronizador.solicitarRevision()
        runCurrent()
        assertEquals(5, intentos.size)
        assertEquals(1L, repo.pendientes("dueña").single().intentos)
    }

    @Test
    @OptIn(InternalAPI::class)
    fun esperaElCupoSinGastarIntentosNiAdelantarElReintentoManual() = conBase { _, db ->
        val rutas = RutaRepository(db)
        val id = guardarRuta(rutas, "A")
        val reloj = object : Clock {
            override fun now() = Instant.fromEpochMilliseconds(currentTime)
        }
        val cliente = HttpClient()
        try {
            val respuesta = HttpClientCall(
                cliente,
                HttpRequestBuilder().build(),
                HttpResponseData(HttpStatusCode.TooManyRequests, GMTDate(), Headers.Empty,
                    HttpProtocolVersion.HTTP_1_1, ByteReadChannel.Empty, coroutineContext)
            ).response
            val intentos = mutableListOf<Long>()
            val repo = SincronizacionRepositorySupabase(db, reloj) { _, _ ->
                intentos += currentTime
                when (intentos.size) {
                    in 1..3 -> error("Sin respuesta")
                    4 -> throw PostgrestRestException("Cupo", null, JsonPrimitive("120"), "PT429", respuesta)
                }
            }
            val auth = AuthDePrueba()
            val red = RedDePrueba()
            val sincronizador = SincronizadorRutas(repo, auth, red, backgroundScope, reloj)
            auth.sesion.value = EstadoSesion.Autenticada(null, "A")
            red.conectada.value = true
            runCurrent()
            advanceTimeBy(14_000)
            runCurrent()

            assertEquals(listOf(0L, 2_000L, 6_000L, 14_000L), intentos)
            assertFalse(rutas.listar().single().errorPermanente)
            assertTrue(rutas.listar().single().esperaCupo)
            assertTrue(rutas.listar().single().ultimoError.orEmpty().contains("límite de subidas"))
            val diferido = repo.pendientes("A").single()
            assertEquals(3L, diferido.intentos)
            assertEquals(134_000L, diferido.proximoIntentoMs)
            repo.reintentar(id, "A")
            sincronizador.solicitarRevision()
            advanceTimeBy(119_999)
            runCurrent()
            assertEquals(diferido, repo.pendientes("A").single())
            assertEquals(4, intentos.size)
            advanceTimeBy(1)
            runCurrent()
            assertEquals(134_000L, intentos.last())
            assertTrue(repo.pendientes("A").isEmpty())
            assertFalse(rutas.listar().single().esperaCupo)
        } finally {
            cliente.close()
        }
    }

    @Test
    fun usaUnaHoraSiElServidorNoDaUnaEsperaValida() {
        assertEquals(1_000L, demoraCupoSubidaMs(JsonPrimitive("1")))
        assertEquals(60_000L, demoraCupoSubidaMs(JsonPrimitive(60)))
        for (detalle in listOf(null, JsonPrimitive("no disponible"), JsonPrimitive(0), JsonPrimitive(3601))) {
            assertEquals(3_600_000L, demoraCupoSubidaMs(detalle))
        }
    }

    @Test
    fun recuperaUnaPeticionInterrumpidaSinCambiarDeCuenta() = conBase { _, db ->
        val id = guardarRuta(RutaRepository(db), "dueña")
        db.ruviQueries.iniciarSincronizacion(id, "dueña")
        db.ruviQueries.tomarSincronizacion(id)
        val repo = SincronizacionRepositorySupabase(db) { _, _ -> }
        assertTrue(repo.pendientes("dueña").isEmpty())
        repo.recuperarInterrumpidos()
        assertEquals(1L, repo.pendientes("dueña").single().intentos)
        assertTrue(repo.pendientes("otra").isEmpty())
        assertEquals("error", RutaRepository(db).listar().single().traza.estadoSync)
    }

    @Test
    fun unaRutaGuardadaConCuentaSinInternetSoloLePerteneceAEsaCuenta() = conBase { _, db ->
        val rutas = RutaRepository(db)
        val id = guardarRuta(rutas, "dueña")
        val repo = SincronizacionRepositorySupabase(db) { _, _ -> error("No debe usar la red") }
        assertTrue(repo.pendientes("otra").isEmpty())
        assertFalse(repo.solicitarBorrado(id, "otra"))
        assertFalse(repo.solicitarBorrado(id, null))
        assertTrue(repo.solicitarBorrado(id, "dueña"))
        assertTrue(repo.pendientes("dueña").isEmpty())
        assertTrue(rutas.listar().isEmpty())
    }

    @Test
    fun laPrimeraCuentaAdoptaLasRutasAunqueNoHayaConexion() = conBase { _, db ->
        val rutas = RutaRepository(db)
        val invitada = guardarRuta(rutas)
        val deB = guardarRuta(rutas, "B")
        val subidas = mutableListOf<String>()
        val repo = SincronizacionRepositorySupabase(db) { _, datos ->
            subidas += datos.getValue("p_usuario_id").jsonPrimitive.content
        }
        val auth = AuthDePrueba()
        val red = RedDePrueba()
        SincronizadorRutas(repo, auth, red, backgroundScope)
        auth.sesion.value = EstadoSesion.Autenticada(null, "A")
        runCurrent()
        assertTrue(subidas.isEmpty())
        assertEquals("A", rutas.listar().single { it.traza.id == invitada }.usuarioId)

        auth.sesion.value = EstadoSesion.Autenticada(null, "B")
        red.conectada.value = true
        runCurrent()
        assertEquals(listOf("B"), subidas)
        assertTrue(repo.pendientes("B").isEmpty())
        assertEquals(invitada, repo.pendientes("A").single().id)
        assertEquals(deB, rutas.listar().visiblesPara("B").single().traza.id)
        assertTrue(rutas.listar().hayPendientesDeOtraCuenta("B"))
        assertFalse(rutas.listar().hayPendientesDeOtraCuenta("A"))
        assertTrue(rutas.listar().visiblesPara(null).isEmpty())

        auth.sesion.value = EstadoSesion.Autenticada(null, "A")
        runCurrent()
        assertEquals(listOf("B", "A"), subidas)
    }

    @Test
    fun elFiltroIncluyeInvitadasYElBannerSoloDetectaPendientesAjenos() = conBase { _, db ->
        val rutas = RutaRepository(db)
        val invitada = guardarRuta(rutas)
        val deA = guardarRuta(rutas, "A")
        val deB = guardarRuta(rutas, "B")
        val repo = SincronizacionRepositorySupabase(db) { _, _ -> }
        repo.procesar(repo.pendientes("B").single(), "B")
        val todas = rutas.listar()
        assertEquals(setOf(invitada, deA), todas.visiblesPara("A").map { it.traza.id }.toSet())
        assertEquals(setOf(invitada, deB), todas.visiblesPara("B").map { it.traza.id }.toSet())
        assertEquals(invitada, todas.visiblesPara(null).single().traza.id)
        assertFalse(todas.hayPendientesDeOtraCuenta("A"))
        assertTrue(todas.hayPendientesDeOtraCuenta("B"))
        assertTrue(todas.hayPendientesDeOtraCuenta(null))
    }

    @Test
    fun descartarUnaSubidaInciertaEncolaSoloElBorradoDelDueno() = conBase { _, db ->
        val rutas = RutaRepository(db)
        val id = guardarRuta(rutas, "A")
        val llamadas = mutableListOf<String>()
        val repo = SincronizacionRepositorySupabase(db) { funcion, _ ->
            llamadas += funcion
            if (funcion == "subir_traza") error("Sin respuesta")
        }
        assertFalse(repo.descartarSubida(id, "A"))
        repo.procesar(repo.pendientes("A").single(), "A")
        assertFalse(rutas.listar().single().errorPermanente)
        assertFalse(repo.descartarSubida(id, "B"))
        assertTrue(repo.descartarSubida(id, "A"))
        assertFalse(repo.descartarSubida(id, "A"))
        assertTrue(repo.pendientes("B").isEmpty())
        val borrado = repo.pendientes("A").single()
        assertTrue(borrado.borrar)
        repo.procesar(borrado, "A")
        assertEquals(listOf("subir_traza", "borrar_traza"), llamadas)
        assertTrue(rutas.listar().isEmpty())
    }

    @Test
    fun unRechazoDefinitivoNoSeReintentaYSePuedeDescartarLocalmente() = conBase { _, db ->
        assertTrue(esRechazoPermanente("22023"))
        assertTrue(esRechazoPermanente("23514"))
        assertTrue(esRechazoPermanente("42501"))
        assertFalse(esRechazoPermanente("PGRST202"))
        assertFalse(esRechazoPermanente(null))

        val rutas = RutaRepository(db)
        val id = guardarRuta(rutas, "A")
        val repo = SincronizacionRepositorySupabase(db) { _, _ -> error("No debe usar la red") }
        db.ruviQueries.tomarSincronizacion(id)
        db.ruviQueries.finalizarSincronizacion("error", "Rechazada", 0, 1, 0, id, 0)
        repo.reintentar(id, "A")
        assertTrue(repo.pendientes("A").isEmpty())
        assertTrue(rutas.listar().single().errorPermanente)
        assertTrue(repo.descartarSubida(id, "A"))
        assertTrue(rutas.puntos(id).isEmpty())
        assertTrue(rutas.listar().isEmpty())
    }

    @Test
    fun conservaElBorradoSinRedYUnaSubidaEnCursoNoLoSobrescribe() = conBase { _, db ->
        val rutas = RutaRepository(db)
        val id = guardarRuta(rutas)
        val remotas = mutableSetOf<String>()
        val repo = SincronizacionRepositorySupabase(db) { _, datos ->
            remotas += datos.getValue("p_traza_id").jsonPrimitive.content
            assertFalse(rutas.listar().single().borradoPendiente)
            val duranteSubida = SincronizacionRepositorySupabase(db) { _, _ -> }
            assertFalse(duranteSubida.solicitarBorrado(id, "otra"))
            assertTrue(duranteSubida.solicitarBorrado(id, "dueña"))
        }
        repo.adoptarInvitadas("dueña")
        repo.procesar(repo.pendientes("dueña").single(), "dueña")
        assertEquals(setOf(id), remotas)
        assertTrue(rutas.listar().single().borradoPendiente)
        assertTrue(rutas.trazasParaSugerencia().isEmpty())

        val reabierto = SincronizacionRepositorySupabase(db) { funcion, datos ->
            assertEquals("borrar_traza", funcion)
            assertEquals("dueña", datos.getValue("p_usuario_id").jsonPrimitive.content)
            remotas.remove(datos.getValue("p_traza_id").jsonPrimitive.content)
        }
        assertTrue(reabierto.pendientes("dueña").single().borrar)
        assertFalse(reabierto.solicitarBorrado(id, null))
        val auth = AuthDePrueba()
        val conexion = RedDePrueba()
        SincronizadorRutas(reabierto, auth, conexion, backgroundScope)
        auth.sesion.value = EstadoSesion.Autenticada(null, "otra")
        conexion.conectada.value = true
        runCurrent()
        assertEquals(setOf(id), remotas)
        conexion.conectada.value = false
        auth.sesion.value = EstadoSesion.Autenticada(null, "dueña")
        runCurrent()
        assertEquals(setOf(id), remotas)

        conexion.conectada.value = true
        runCurrent()
        assertTrue(remotas.isEmpty())
        assertTrue(rutas.listar().isEmpty())
        assertTrue(rutas.puntos(id).isEmpty())
        assertEquals(1, rutas.listarLineas().size)
    }

    private fun conBase(prueba: suspend TestScope.(SqlDriver, RuviDatabase) -> Unit) = runTest {
        val driver = crearDriver()
        try {
            RuviDatabase.Schema.create(driver)
            prueba(driver, RuviDatabase(driver))
        } finally {
            driver.close()
        }
    }

    private fun guardarRuta(rutas: RutaRepository, usuario: String? = null): String {
        val id = Uuid.random().toString()
        val puntos = listOf(PuntoGps(-14.067, -75.72, 1_000, 3f), PuntoGps(-14.068, -75.721, 11_000, 4f))
        rutas.guardar(Ruta(id, puntos, 10.0, 10), DestinoTraza.Nueva("Combi 5", "combi", 1.50), Sentido.IDA, usuario)
        return id
    }

    private fun List<String>.distinctConsecutivos() = filterIndexed { indice, valor ->
        indice == 0 || this[indice - 1] != valor
    }

    private class AuthDePrueba : AuthRepository {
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
