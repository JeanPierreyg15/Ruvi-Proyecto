package com.jeanpierre.ruvi

import app.cash.sqldelight.db.SqlDriver
import com.jeanpierre.ruvi.data.FuenteDescargaMapa
import com.jeanpierre.ruvi.data.RutaRepository
import com.jeanpierre.ruvi.data.SincronizacionRepositorySupabase
import com.jeanpierre.ruvi.data.TrazaBorrada
import com.jeanpierre.ruvi.db.RuviDatabase
import com.jeanpierre.ruvi.domain.DestinoTraza
import com.jeanpierre.ruvi.domain.Linea
import com.jeanpierre.ruvi.domain.PuntoGps
import com.jeanpierre.ruvi.domain.RecuadroMapa
import com.jeanpierre.ruvi.domain.ResultadoDescargaMapa
import com.jeanpierre.ruvi.domain.Ruta
import com.jeanpierre.ruvi.domain.RutaRemota
import com.jeanpierre.ruvi.domain.Sentido
import com.jeanpierre.ruvi.domain.ZonaMapa
import com.jeanpierre.ruvi.domain.zonasVisibles
import com.jeanpierre.ruvi.util.sugerirLinea
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

abstract class DescargaMapaTest {
    protected abstract fun crearDriver(): SqlDriver

    private val recuadro = RecuadroMapa(-75.738, -14.081, -75.712, -14.054)
    private val zona = zonasVisibles(recuadro, 12.0).single()
    private val otraZona = zonasVisibles(RecuadroMapa(-75.60, -14.18, -75.58, -14.15), 12.0).single()
    private val lineaRemota = Linea("linea-remota", "Micro 7", "micro", 2.0)
    private val puntos = listOf(
        PuntoGps(-14.067, -75.733, 1_000, 3f),
        PuntoGps(-14.068, -75.724, 10_000, 4f)
    )

    @Test
    fun migraDesdeB4bYConservaElPropietarioConocido() = conBase { driver, db ->
        val rutas = RutaRepository(db)
        rutas.guardar(grabacion("local"), DestinoTraza.Nueva("Combi 6", "combi", 1.0), Sentido.IDA, "cuenta")
        val subida = SincronizacionRepositorySupabase(db) { _, _ -> }
        subida.procesar(subida.pendientes("cuenta").single(), "cuenta")
        rutas.guardar(grabacion("invitada"), DestinoTraza.Nueva("Micro 7", "micro", 2.0), Sentido.IDA)
        driver.execute(null, "DROP VIEW ColaTrazas", 0)
        driver.execute(null, "CREATE VIEW ColaTrazas AS SELECT id FROM Traza", 0)
        driver.execute(null, "DROP INDEX Traza_usuario_id_idx", 0)
        driver.execute(null, "ALTER TABLE Traza DROP COLUMN usuario_id", 0)
        driver.execute(null, "ALTER TABLE SincronizacionTraza DROP COLUMN error_permanente", 0)

        RuviDatabase.Schema.migrate(driver, 3, RuviDatabase.Schema.version)
        val local = rutas.listar().single { it.traza.id == "local" }
        assertEquals("sincronizado", local.traza.estadoSync)
        assertEquals("cuenta", local.usuarioId)
        assertNull(rutas.listar().single { it.traza.id == "invitada" }.usuarioId)
        assertEquals(puntos, rutas.puntos("local"))
        val fuente = FuenteDePrueba(listOf(remota("comunidad")))
        assertEquals(ResultadoDescargaMapa.Exito, repositorio(db, fuente).descargarMapa(listOf(zona), null))
        assertEquals("comunidad", rutas.listarRemotas().single().id)
    }

    @Test
    fun conservaLosPuntosLocalesYNoDuplicaUnaTrazaPorUuid() = conBase { _, db ->
        val rutas = RutaRepository(db)
        rutas.guardar(grabacion("compartida"), DestinoTraza.Nueva("Combi 4", "combi", 1.0), Sentido.IDA, "dueña")
        val local = rutas.listar().single()
        val fuente = FuenteDePrueba(listOf(
            remota("compartida", local.linea).copy(propiaDe = "dueña"),
            remota("solo-remota").copy(propiaDe = "dueña")
        ))
        val repo = repositorio(db, fuente)

        repo.descargarMapa(listOf(zona), "dueña")
        repo.descargarMapa(listOf(zona), null)

        assertEquals("compartida", rutas.listar().single().traza.id)
        assertEquals(puntos, rutas.puntos("compartida"))
        val descargada = rutas.listarRemotas().single { it.id != local.traza.id }
        assertEquals("solo-remota", descargada.id)
        assertEquals("dueña", descargada.propiaDe)
        assertTrue(descargada.puntos.all { it.tiempoMs == 0L && it.precisionM == null })
        assertFalse(repo.solicitarBorrado("solo-remota", "otra"))
        assertEquals(listOf<String?>(null, null), fuente.cursoresTrazas)
    }

    @Test
    fun aplicaBorradosDeOtrasZonasYNoPierdeElCursorSiFallaLaDescarga() = conBase { _, db ->
        val rutas = RutaRepository(db)
        val fuente = FuenteDePrueba(listOf(remota("vieja"), remota("vigente")))
        val repo = repositorio(db, fuente)
        val destinoLocal = DestinoTraza.Nueva("Combi 6", "combi", 1.0)
        rutas.guardar(grabacion("publicada"), destinoLocal, Sentido.IDA, "cuenta")
        repo.procesar(repo.pendientes("cuenta").single(), "cuenta")
        rutas.guardar(grabacion("borrador-local"), destinoLocal, Sentido.VUELTA)
        repo.descargarMapa(listOf(zona), null)

        fuente.bajas = listOf(TrazaBorrada("vieja", 10), TrazaBorrada("publicada", 11), TrazaBorrada("borrador-local", 12))
        fuente.fallaFeed = true
        assertIs<ResultadoDescargaMapa.Error>(repo.descargarMapa(listOf(otraZona), null))
        assertEquals(listOf("vieja", "vigente"), rutas.listarRemotas().map { it.id })
        assertEquals(2, rutas.listar().size)

        fuente.fallaFeed = false
        // La página todavía contiene «vieja»; el feed posterior gana dentro de la transacción.
        assertEquals(ResultadoDescargaMapa.Exito, repo.descargarMapa(listOf(otraZona), null))
        assertEquals("vigente", rutas.listarRemotas().single().id)
        assertEquals("borrador-local", rutas.listar().single().traza.id)
        assertTrue(rutas.puntos("publicada").isEmpty())

        fuente.rutas = emptyList()
        fuente.bajas += TrazaBorrada("vigente", 18)
        assertEquals(ResultadoDescargaMapa.Exito, repositorio(db, fuente).descargarMapa(listOf(zona), null, forzar = true))
        assertEquals(listOf(0L, 0L, 0L, 12L), fuente.cursoresBorrados)
        assertTrue(rutas.listarRemotas().isEmpty())
        assertNotNull(rutas.listarLineas().find { it.id == lineaRemota.id })
    }

    @Test
    fun unaPaginaEnVueloNoResucitaUnBorradoConfirmadoDesdeEsteTelefono() = conBase { _, db ->
        val rutas = RutaRepository(db)
        rutas.guardar(grabacion("publicada"), DestinoTraza.Nueva("Micro 7", "micro", 2.0), Sentido.IDA, "dueña")
        val fuente = FuenteDePrueba(listOf(remota("publicada", rutas.listar().single().linea)))
        val repo = repositorio(db, fuente)
        repo.procesar(repo.pendientes("dueña").single(), "dueña")
        assertTrue(repo.solicitarBorrado("publicada", "dueña"))
        fuente.antesDeResponderBorrados = {
            repo.procesar(repo.pendientes("dueña").single(), "dueña")
            // La lectura del feed ya tenía un snapshot anterior al borrado.
        }

        assertEquals(ResultadoDescargaMapa.Exito, repo.descargarMapa(listOf(zona), null))
        assertTrue(rutas.listar().isEmpty())
        assertTrue(rutas.listarRemotas().isEmpty())
    }

    @Test
    fun paginaTrazasYBorradosHastaElFinal() = conBase { _, db ->
        val descargables = List(101) { remota("traza-${it.toString().padStart(3, '0')}") }
        val fuente = FuenteDePrueba(descargables)
        fuente.bajas = descargables.dropLast(1).mapIndexed { indice, ruta ->
            TrazaBorrada(ruta.id, indice + 1L)
        } + TrazaBorrada("fuera-de-la-zona", 101)

        assertEquals(ResultadoDescargaMapa.Exito, repositorio(db, fuente).descargarMapa(listOf(zona), null))
        assertEquals(listOf(null, "traza-099"), fuente.cursoresTrazas)
        assertEquals(listOf(0L, 100L), fuente.cursoresBorrados)
        assertEquals("traza-100", RutaRepository(db).listarRemotas().single().id)
    }

    @Test
    fun noConsultaPorDebajoDelZoomMinimoYCambiaElDetalle() = conBase { _, db ->
        val fuente = FuenteDePrueba()
        val repo = repositorio(db, fuente)
        repo.descargarMapa(zonasVisibles(recuadro, 11.999), null, forzar = true)
        assertTrue(fuente.zonasConsultadas.isEmpty())
        assertTrue(fuente.cursoresBorrados.isEmpty())

        repo.descargarMapa(listOf(zona), null)
        val cerca = zonasVisibles(recuadro, 16.0).single()
        repo.descargarMapa(listOf(cerca), null)
        assertEquals(listOf(zona, cerca), fuente.zonasConsultadas)
        assertTrue(cerca.tolerancia < zona.tolerancia)
        assertEquals(2, zonasVisibles(RecuadroMapa(179.98, -1.0, 180.02, 1.0), 12.0).size)
    }

    @Test
    fun conservaVigenciaPorZonaYCuentaYPermiteForzarAntesDeLosQuinceMinutos() = conBase { _, db ->
        val movidaDentroDeLaCuadricula = zonasVisibles(recuadro.copy(oeste = -75.736), 12.0).single()
        assertEquals(zona, movidaDentroDeLaCuadricula)
        val fuente = FuenteDePrueba()
        val reloj = RelojDePrueba()
        var repo = repositorio(db, fuente, reloj)
        repo.descargarMapa(listOf(zona), null)
        repo = repositorio(db, fuente, reloj)
        repo.descargarMapa(listOf(movidaDentroDeLaCuadricula, otraZona), null)
        assertEquals(listOf(zona, otraZona), fuente.zonasConsultadas)

        reloj.ms += 14 * 60 * 1000L
        repo.descargarMapa(listOf(zona, otraZona), null)
        assertEquals(2, fuente.zonasConsultadas.size)
        repo.descargarMapa(listOf(otraZona), null, forzar = true)
        reloj.ms += 60 * 1000
        repo.descargarMapa(listOf(zona, otraZona), null)
        repo.descargarMapa(listOf(otraZona), "cuenta")
        assertEquals(listOf(zona, otraZona, otraZona, zona, otraZona), fuente.zonasConsultadas)
    }

    @Test
    fun sugiereLaLineaDescargadaSoloSiAmbosExtremosEstanCercaYLaReutilizaAlSubir() = conBase { _, db ->
        val corta = remota("corta", lineaRemota.copy(id = "linea-corta")).copy(
            puntos = listOf(puntos.first(), puntos.last().copy(lon = -75.729))
        )
        val larga = remota("larga")
        val rutas = RutaRepository(db)
        val fuente = FuenteDePrueba(listOf(corta))
        val lineasSubidas = mutableListOf<String>()
        val repo = SincronizacionRepositorySupabase(db, fuenteMapa = fuente) { _, datos ->
            lineasSubidas += datos.getValue("p_linea_id").jsonPrimitive.content
        }
        repo.descargarMapa(listOf(zona), null)
        assertNull(sugerirLinea(puntos, rutas.trazasParaSugerencia()))

        fuente.rutas += larga
        repo.descargarMapa(listOf(zona), null, forzar = true)
        val sugerida = assertNotNull(sugerirLinea(puntos.asReversed(), rutas.trazasParaSugerencia()))
        assertEquals(lineaRemota.id, sugerida.lineaId)
        rutas.guardar(grabacion("mi-aporte"), DestinoTraza.Existente(sugerida.lineaId), Sentido.VUELTA, "otra-cuenta")
        assertEquals(lineaRemota, rutas.listar().single().linea)
        assertEquals(2, rutas.listarLineas().size)
        repo.procesar(repo.pendientes("otra-cuenta").single(), "otra-cuenta")
        assertEquals(listOf(lineaRemota.id), lineasSubidas)
    }

    private fun conBase(prueba: suspend (SqlDriver, RuviDatabase) -> Unit) = runTest {
        val driver = crearDriver()
        try {
            RuviDatabase.Schema.create(driver)
            prueba(driver, RuviDatabase(driver))
        } finally {
            driver.close()
        }
    }

    private fun repositorio(db: RuviDatabase, fuente: FuenteDePrueba, reloj: Clock = RelojDePrueba()) =
        SincronizacionRepositorySupabase(db, reloj, fuente) { _, _ -> }

    private fun grabacion(id: String) = Ruta(id, puntos, 500.0, 9)

    private fun remota(id: String, linea: Linea = lineaRemota) = RutaRemota(id, linea, 500.0, puntos, null)

    private class RelojDePrueba : Clock {
        var ms = 1_000L
        override fun now() = Instant.fromEpochMilliseconds(ms)
    }

    private class FuenteDePrueba(var rutas: List<RutaRemota> = emptyList()) : FuenteDescargaMapa {
        var bajas = emptyList<TrazaBorrada>()
        var fallaFeed = false
        var antesDeResponderBorrados: suspend () -> Unit = {}
        val zonasConsultadas = mutableListOf<ZonaMapa>()
        val cursoresTrazas = mutableListOf<String?>()
        val cursoresBorrados = mutableListOf<Long>()

        override suspend fun trazas(zona: ZonaMapa, cuenta: String?, despues: String?, limite: Int): List<RutaRemota> {
            zonasConsultadas += zona
            cursoresTrazas += despues
            return rutas.filter { it.id > despues.orEmpty() }.sortedBy { it.id }.take(limite)
                .map { it.copy(propiaDe = it.propiaDe?.takeIf { dueno -> dueno == cuenta }) }
        }

        override suspend fun borrados(desde: Long, limite: Int): List<TrazaBorrada> {
            cursoresBorrados += desde
            check(!fallaFeed)
            val pagina = bajas.filter { it.orden > desde }.sortedBy { it.orden }.take(limite)
            antesDeResponderBorrados()
            return pagina
        }
    }
}
