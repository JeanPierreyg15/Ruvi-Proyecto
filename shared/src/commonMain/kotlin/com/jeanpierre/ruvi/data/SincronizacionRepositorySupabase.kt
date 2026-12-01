package com.jeanpierre.ruvi.data

import com.jeanpierre.ruvi.db.ColaTrazas
import com.jeanpierre.ruvi.db.RuviDatabase
import com.jeanpierre.ruvi.domain.SincronizacionRepository
import com.jeanpierre.ruvi.domain.TrabajoSincronizacion
import com.jeanpierre.ruvi.domain.ZonaMapa
import com.jeanpierre.ruvi.domain.demoraReintentoMs
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.time.Clock

internal class SincronizacionRepositorySupabase(
    private val db: RuviDatabase,
    private val reloj: Clock = Clock.System,
    fuenteMapa: FuenteDescargaMapa? = null,
    private val rpc: suspend (String, JsonObject) -> Unit
) : SincronizacionRepository {
    private val q = db.ruviQueries
    private val rutas = RutaRepository(db)
    private val descarga = DescargaMapa(db, fuenteMapa, reloj)

    override suspend fun descargarMapa(zonas: List<ZonaMapa>, cuenta: String?, forzar: Boolean) =
        descarga.descargar(zonas, cuenta, forzar)

    override fun recuperarInterrumpidos() {
        q.recuperarSincronizacion()
    }

    override fun pendientes(usuario: String): List<TrabajoSincronizacion> =
        q.trabajosDeSincronizacion(usuario).executeAsList().map { it.trabajo() }

    override suspend fun procesar(trabajo: TrabajoSincronizacion, usuario: String) {
        val tomado = db.transactionWithResult {
            val actual = q.trabajoDeSincronizacion(trabajo.id).executeAsOneOrNull()
            if (actual == null || actual.trabajo() != trabajo ||
                actual.estado_sync !in listOf("pendiente", "error") ||
                (actual.usuario_id != null && actual.usuario_id != usuario)
            ) return@transactionWithResult false
            // Se fija la cuenta antes de la primera petición: un timeout no dice si se escribió.
            q.iniciarSincronizacion(trabajo.id, usuario)
            q.tomarSincronizacion(trabajo.id)
            true
        }
        if (!tomado) return

        try {
            if (trabajo.borrar) {
                rpc("borrar_traza", buildJsonObject {
                    put("p_usuario_id", usuario)
                    put("p_traza_id", trabajo.id)
                })
            } else {
                val traza = q.trazaParaSubir(trabajo.id).executeAsOne()
                rpc("subir_traza", buildJsonObject {
                    put("p_usuario_id", usuario)
                    put("p_traza_id", traza.id)
                    put("p_linea_id", traza.linea_id)
                    put("p_nombre", traza.nombre)
                    put("p_tipo", traza.tipo)
                    put("p_tarifa", traza.tarifa)
                    put("p_sentido", traza.sentido?.let(::JsonPrimitive) ?: JsonNull)
                    put("p_distancia_m", traza.distancia_m)
                    put("p_duracion_s", traza.duracion_s)
                    put("p_puntos", geometriaParaSubir(rutas.puntos(traza.id)))
                })
            }
            if (trabajo.borrar) {
                db.transaction {
                    // Una descarga que ya recibió esta geometría no debe volver a mostrarla.
                    q.registrarBorradoTrazaLocal(trabajo.id)
                    q.eliminarTrazaRemota(trabajo.id)
                    q.eliminarTraza(trabajo.id)
                }
            } else {
                q.finalizarSincronizacion("sincronizado", null, 0, trabajo.id, 0)
            }
        } catch (cancelacion: CancellationException) {
            registrarError(trabajo, "Se interrumpió la sincronización.")
            throw cancelacion
        } catch (error: Exception) {
            // No se persiste el cuerpo de la respuesta, que puede contener datos del recorrido.
            val mensaje = when ((error as? PostgrestRestException)?.code) {
                "42501" -> "La cuenta no tiene permiso para sincronizar esta ruta."
                "PGRST202" -> "La sincronización aún no está disponible en el servidor."
                else -> if (trabajo.borrar) "No se pudo borrar la ruta de la nube."
                        else "No se pudo subir la ruta."
            }
            registrarError(trabajo, mensaje)
        }
    }

    override fun reintentar(id: String, usuario: String) {
        q.reiniciarSincronizacion(id, usuario)
    }

    override fun solicitarBorrado(id: String, usuario: String?): Boolean = db.transactionWithResult {
        val actual = q.trabajoDeSincronizacion(id).executeAsOneOrNull()
            ?: return@transactionWithResult false
        val dueno = actual.usuario_id
        when {
            dueno != null && dueno != usuario -> return@transactionWithResult false
            actual.puede_estar_en_nube == 0L && actual.estado_sync == "pendiente" -> q.eliminarTraza(id)
            dueno != null && dueno == usuario -> q.encolarBorrado(id)
            else -> return@transactionWithResult false
        }
        true
    }

    private fun registrarError(trabajo: TrabajoSincronizacion, mensaje: String) {
        val proximo = demoraReintentoMs(trabajo.intentos + 1)?.let { reloj.now().toEpochMilliseconds() + it } ?: 0
        q.finalizarSincronizacion("error", mensaje, proximo, trabajo.id, if (trabajo.borrar) 1 else 0)
    }

    private fun ColaTrazas.trabajo() = TrabajoSincronizacion(id, borrar != 0L, intentos, proximo_intento_ms)
}
