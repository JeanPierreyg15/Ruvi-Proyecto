package com.jeanpierre.ruvi

import app.cash.sqldelight.db.SqlDriver
import com.jeanpierre.ruvi.data.BajaCuentaLocal
import com.jeanpierre.ruvi.db.RuviDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

abstract class BajaCuentaTest {
    protected abstract fun crearDriver(): SqlDriver

    @Test
    fun conservaElComprobanteDeCadaCuentaHastaConfirmar() {
        val driver = crearDriver()
        try {
            RuviDatabase.Schema.create(driver)
            val db = RuviDatabase(driver)
            val primera = BajaCuentaLocal(db).preparar("a")
            val reiniciada = BajaCuentaLocal(db)
            assertEquals(primera, reiniciada.preparar("a"))
            val segunda = reiniciada.preparar("b")
            assertNotEquals(primera, segunda)
            assertEquals(mapOf("a" to primera, "b" to segunda), reiniciada.pendientes().toMap())
            reiniciada.confirmar("a")
            assertEquals(listOf("b" to segunda), reiniciada.pendientes())
        } finally {
            driver.close()
        }
    }

    @Test
    fun eliminaDatosDeUnaCuentaYRechazaCopiasAtrasadas() {
        val driver = crearDriver()
        try {
            RuviDatabase.Schema.create(driver)
            val db = RuviDatabase(driver)
            val q = db.ruviQueries
            q.insertarLinea("linea", "Combi de prueba", "combi", 1.0)
            q.guardarPreferencia("tema", "oscuro")
            for ((id, cuenta) in listOf("a1" to "a", "b1" to "b", "invitada" to null)) {
                q.insertarTraza(id, "linea", 10.0, 20, 30, "ida", cuenta)
                q.insertarPunto(id, 0, -14.0, -75.0, 30, null)
            }
            q.insertarTrazaRemota("a1", "linea", 10.0, "[]", null)
            q.insertarTrazaRemota("a2", "linea", 10.0, "[]", "a")
            q.insertarTrazaRemota("b1", "linea", 10.0, "[]", "b")
            for (cuenta in listOf("a", "b")) {
                q.insertarFotoLocal("local-$cuenta", "linea", cuenta, byteArrayOf(1), 0, 0)
                q.insertarFotoPublica("publica-$cuenta", "linea", cuenta)
                driver.execute(null, "INSERT INTO Voto(id, linea_id, usuario_id, vigente, creado_en, estado_sync) " +
                    "VALUES ('$cuenta', 'linea', '$cuenta', 1, 1, 'pendiente')", 0)
                driver.execute(null, "INSERT INTO ModeracionPendiente(id, usuario_id, clave, linea_id, objetivo_id, tipo, creado_ms) " +
                    "VALUES ('$cuenta', '$cuenta', 'clave', 'linea', 'linea', 'linea', 1)", 0)
            }
            q.marcarZonaDescargada("zona", "b", 1)
            val bajas = BajaCuentaLocal(db)
            bajas.preparar("a")
            bajas.confirmar("a")
            bajas.confirmar("a")
            q.insertarTrazaRemota("a2", "linea", 10.0, "[]", "a")
            assertEquals(setOf("b1", "invitada"), q.listarTrazas().executeAsList().map { it.id }.toSet())
            assertEquals(emptyList(), q.puntosDeTraza("a1").executeAsList())
            assertEquals(listOf("b1"), q.listarRemotas().executeAsList().map { it.id })
            assertFalse(q.estadoFotosLocales("linea", "a").executeAsList().any { it.usuario_id == "a" })
            assertEquals(2, q.estadoFotosLocales("linea", "b").executeAsList().size)
            for (tabla in listOf("Voto", "ModeracionPendiente")) {
                val cuentas = driver.executeQuery(null, "SELECT usuario_id FROM $tabla", { cursor ->
                    val resultado = buildList { while (cursor.next().value) add(cursor.getString(0)) }
                    app.cash.sqldelight.db.QueryResult.Value(resultado)
                }, 0).value
                assertEquals(listOf("b"), cuentas)
            }
            assertNull(q.fechaDescargaZona("zona", "b").executeAsOneOrNull())
            assertEquals("oscuro", q.leerPreferencia("tema").executeAsOne())
        } finally {
            driver.close()
        }
    }
}
