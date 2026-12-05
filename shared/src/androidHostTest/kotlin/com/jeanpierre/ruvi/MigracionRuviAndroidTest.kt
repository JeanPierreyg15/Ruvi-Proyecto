package com.jeanpierre.ruvi

import app.cash.sqldelight.db.AfterVersion
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.jeanpierre.ruvi.db.BorradorPunto
import com.jeanpierre.ruvi.db.PuntoTraza
import com.jeanpierre.ruvi.db.RuviDatabase
import com.jeanpierre.ruvi.db.VigenciaCache
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MigracionRuviAndroidTest {
    @Test
    fun migraDesdeB3HastaLaVersionActualSinPerderDatos() {
        JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).use { driver ->
            driver.execute(null, "PRAGMA foreign_keys = ON", 0)
            driver.ejecutarSql(esquemaB3)
            driver.ejecutarSql(
                """
                INSERT INTO Linea(id, nombre, tipo, tarifa) VALUES
                    ('micro-3', 'Micro 3', 'micro', 1.50),
                    ('combi-san-joaquin', 'Combi San Joaquín', 'combi', 2.00),
                    ('combi-la-tinguina', 'Combi La Tinguiña', 'combi', 2.50);
                INSERT INTO Traza(id, linea_id, distancia_m, duracion_s, grabada_en, sentido) VALUES
                    ('ruta-propia', 'micro-3', 142, 42, 1796306400000, 'vuelta'),
                    ('ruta-invitada', 'combi-san-joaquin', 125, 38, 1796306500000, 'ida');
                INSERT INTO PuntoTraza VALUES
                    ('ruta-propia', 0, -14.0678, -75.7286, 1796306400000, 6.5),
                    ('ruta-propia', 1, -14.0666, -75.7282, 1796306442000, NULL);
                INSERT INTO Preferencia VALUES ('tema', 'oscuro');
                INSERT INTO BorradorPunto VALUES
                    (0, -14.0648, -75.7316, 1796306600000, 8.0),
                    (1, -14.0647, -75.7314, 1796306602000, 9.5);
                INSERT INTO Voto VALUES
                    ('voto-confirmado', 'micro-3', 'cuenta-a', 1, 1796306500000, 'sincronizado'),
                    ('voto-sin-enviar', 'micro-3', 'cuenta-b', 0, 1796306550000, 'pendiente');
                """
            )

            val base = RuviDatabase(driver)
            base.transaction {
                RuviDatabase.Schema.migrate(
                    driver, oldVersion = 1L, newVersion = RuviDatabase.Schema.version,
                    // Cada callback se ejecuta después del .sqm indicado y antes del siguiente.
                    AfterVersion(1) {
                        it.ejecutarSql(
                            """
                            INSERT INTO SincronizacionTraza(
                                traza_id, usuario_id, estado_sync, intentos, puede_estar_en_nube
                            ) VALUES ('ruta-propia', 'cuenta-a', 'sincronizado', 2, 1);
                            """
                        )
                    },
                    AfterVersion(2) {
                        it.ejecutarSql(
                            """
                            INSERT INTO TrazaRemota VALUES
                                ('ruta-descargada', 'combi-la-tinguina', 220,
                                 '[[-75.7286,-14.0678],[-75.7279,-14.0659]]', 'cuenta-b');
                            INSERT INTO ZonaDescargada VALUES ('ica-centro', 'cuenta-b', 1796306550000);
                            INSERT INTO BorradoTrazaLocal VALUES ('ruta-borrada');
                            """
                        )
                    },
                    AfterVersion(4) {
                        it.ejecutarSql(
                            """
                            INSERT INTO FotoLocal(id, linea_id, usuario_id, jpeg, intentos)
                            VALUES ('foto-local', 'micro-3', 'cuenta-a', X'FFD8FFD9', 1);
                            """
                        )
                    },
                    AfterVersion(5) {
                        it.ejecutarSql(
                            """
                            INSERT INTO VigenciaCache VALUES
                                ('micro-3', 'vigente', 2, 1796306550000, 1796400000000, 1796306600000);
                            """
                        )
                    }
                )
            }

            val consultas = base.ruviQueries
            val lineas = consultas.listarLineas().executeAsList().associateBy { it.id }
            val micro = lineas.getValue("micro-3")
            assertEquals("Micro 3", micro.nombre)
            assertEquals("micro", micro.tipo)
            assertEquals(1.50, micro.tarifa)
            assertEquals(1L, micro.publicada)
            assertNull(micro.fusionada_en)
            assertEquals(0L, lineas.getValue("combi-san-joaquin").publicada)
            assertEquals(1L, lineas.getValue("combi-la-tinguina").publicada)

            val rutas = consultas.listarTrazas().executeAsList().associateBy { it.id }
            val propia = rutas.getValue("ruta-propia")
            assertEquals("micro-3", propia.linea_id)
            assertEquals("vuelta", propia.sentido)
            assertEquals(142.0, propia.distancia_m)
            assertEquals(42L, propia.duracion_s)
            assertEquals(1796306400000L, propia.grabada_en)
            assertEquals("cuenta-a", propia.usuario_id)
            assertEquals(0L, propia.espera_cupo)
            assertNull(rutas.getValue("ruta-invitada").usuario_id)
            val trabajo = consultas.trabajoDeSincronizacion("ruta-propia").executeAsOne()
            assertEquals("cuenta-a", trabajo.usuario_id)
            assertEquals("sincronizado", trabajo.estado_sync)
            assertEquals(2L, trabajo.intentos)
            assertEquals(1L, trabajo.puede_estar_en_nube)
            assertEquals(0L, trabajo.error_permanente)
            assertEquals(
                listOf(
                    PuntoTraza("ruta-propia", 0, -14.0678, -75.7286, 1796306400000, 6.5),
                    PuntoTraza("ruta-propia", 1, -14.0666, -75.7282, 1796306442000, null)
                ),
                consultas.puntosDeTraza("ruta-propia").executeAsList()
            )
            assertEquals("oscuro", consultas.leerPreferencia("tema").executeAsOne())
            assertEquals(
                listOf(
                    BorradorPunto(0, -14.0648, -75.7316, 1796306600000, 8.0),
                    BorradorPunto(1, -14.0647, -75.7314, 1796306602000, 9.5)
                ),
                consultas.listarBorrador().executeAsList()
            )

            consultas.insertarTrazaRemota("ruta-borrada", "micro-3", 120.0, "[]", null)
            val descarga = consultas.listarRemotas().executeAsOne()
            assertEquals("ruta-descargada", descarga.id)
            assertEquals("combi-la-tinguina", descarga.linea_id)
            assertEquals("[[-75.7286,-14.0678],[-75.7279,-14.0659]]", descarga.coordenadas)
            assertEquals("cuenta-b", descarga.propia_de)
            assertNull(descarga.sentido)
            assertEquals(1796306550000L, consultas.fechaDescargaZona("ica-centro", "cuenta-b").executeAsOne())

            val foto = consultas.fotoLocal("foto-local", "cuenta-a").executeAsOne()
            assertEquals("pendiente", foto.estado)
            assertEquals(1L, foto.intentos)
            assertContentEquals(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()), foto.jpeg)
            val confirmado = consultas.votoDeUsuarioEnLinea("cuenta-a", "micro-3").executeAsOne()
            assertEquals("voto-confirmado", confirmado.id)
            assertEquals(1L, confirmado.vigente)
            assertEquals(1796306500000L, confirmado.creado_en)
            assertEquals("subido", confirmado.estado_sync)
            val pendiente = consultas.votoDeUsuarioEnLinea("cuenta-b", "micro-3").executeAsOne()
            assertEquals("voto-sin-enviar", pendiente.id)
            assertEquals(0L, pendiente.vigente)
            assertEquals("pendiente", pendiente.estado_sync)
            assertEquals(0L, pendiente.revision)
            assertEquals(
                VigenciaCache("micro-3", "vigente", 2, 1796306550000, 1796400000000, 1796306600000),
                consultas.listarVigencias().executeAsOne()
            )
            assertTrue(consultas.listarSolicitudes("cuenta-a").executeAsList().isEmpty())
            assertTrue(driver.executeQuery(null, "PRAGMA foreign_key_check", {
                QueryResult.Value(!it.next().value)
            }, 0).value)
        }
    }

    private fun SqlDriver.ejecutarSql(sql: String) {
        sql.split(';').map(String::trim).filter(String::isNotEmpty).forEach {
            execute(null, it, 0)
        }
    }

    // DDL histórico de Ruvi.sq en c908ce9 (B3, versión 1), anterior a 1.sqm.
    private val esquemaB3 = """
        CREATE TABLE Linea (
            id TEXT NOT NULL PRIMARY KEY,
            nombre TEXT NOT NULL,
            tipo TEXT NOT NULL,
            tarifa REAL NOT NULL DEFAULT 0
        );
        CREATE TABLE Traza (
            id TEXT NOT NULL PRIMARY KEY,
            linea_id TEXT NOT NULL REFERENCES Linea(id) ON DELETE RESTRICT,
            distancia_m REAL NOT NULL,
            duracion_s INTEGER NOT NULL,
            grabada_en INTEGER NOT NULL,
            sentido TEXT DEFAULT 'ida' CHECK (sentido IN ('ida', 'vuelta', 'circular')),
            estado_sync TEXT NOT NULL DEFAULT 'pendiente' CHECK (estado_sync IN ('pendiente', 'sincronizado'))
        );
        CREATE INDEX Traza_linea_id_idx ON Traza(linea_id);
        CREATE TABLE PuntoTraza (
            traza_id TEXT NOT NULL REFERENCES Traza(id) ON DELETE CASCADE,
            orden INTEGER NOT NULL,
            lat REAL NOT NULL,
            lon REAL NOT NULL,
            tiempo_ms INTEGER NOT NULL,
            precision_m REAL,
            PRIMARY KEY (traza_id, orden)
        );
        CREATE TABLE Voto (
            id TEXT NOT NULL PRIMARY KEY,
            linea_id TEXT NOT NULL REFERENCES Linea(id) ON DELETE RESTRICT,
            usuario_id TEXT NOT NULL,
            vigente INTEGER NOT NULL CHECK (vigente IN (0, 1)),
            creado_en INTEGER NOT NULL,
            estado_sync TEXT NOT NULL DEFAULT 'pendiente' CHECK (estado_sync IN ('pendiente', 'sincronizado')),
            UNIQUE (usuario_id, linea_id)
        );
        CREATE TABLE Preferencia (
            clave TEXT NOT NULL PRIMARY KEY,
            valor TEXT NOT NULL
        );
        CREATE TABLE BorradorPunto (
            orden INTEGER NOT NULL PRIMARY KEY,
            lat REAL NOT NULL,
            lon REAL NOT NULL,
            tiempo_ms INTEGER NOT NULL,
            precision_m REAL
        );
    """
}
