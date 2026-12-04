package com.jeanpierre.ruvi.data

import com.jeanpierre.ruvi.db.ColaTrazas
import com.jeanpierre.ruvi.db.RuviDatabase
import com.jeanpierre.ruvi.domain.SincronizacionRepository
import com.jeanpierre.ruvi.domain.Linea
import com.jeanpierre.ruvi.domain.TrabajoSincronizacion
import com.jeanpierre.ruvi.domain.ZonaMapa
import com.jeanpierre.ruvi.domain.demoraReintentoMs
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlin.time.Clock

internal class SincronizacionRepositorySupabase(
    private val db: RuviDatabase,
    private val reloj: Clock = Clock.System,
    fuenteMapa: FuenteDescargaMapa? = null,
    depuracion: Boolean = false,
    private val rpc: suspend (String, JsonObject) -> Unit
) : SincronizacionRepository {
    private val q = db.ruviQueries
    private val rutas = RutaRepository(db)
    private val descarga = DescargaMapa(db, fuenteMapa, reloj, depuracion)

    override suspend fun descargarMapa(zonas: List<ZonaMapa>, cuenta: String?, forzar: Boolean) =
        descarga.descargar(zonas, cuenta, forzar)

    override suspend fun descargarLinea(linea: Linea) = descarga.descargarLinea(linea)

    override fun recuperarInterrumpidos() {
        q.recuperarSincronizacion()
    }

    override fun adoptarInvitadas(usuario: String) {
        q.adoptarTrazasInvitadas(usuario)
    }

    override fun pendientes(usuario: String): List<TrabajoSincronizacion> =
        q.trabajosDeSincronizacion(usuario).executeAsList().map { it.trabajo() }

    override suspend fun procesar(trabajo: TrabajoSincronizacion, usuario: String) {
        val pudoSubirseAntes = db.transactionWithResult<Boolean?> {
            val actual = q.trabajoDeSincronizacion(trabajo.id).executeAsOneOrNull()
            if (actual == null || actual.trabajo() != trabajo ||
                actual.estado_sync !in listOf("pendiente", "error") ||
                actual.usuario_id != usuario || actual.error_permanente != 0L
            ) return@transactionWithResult null
            q.iniciarSincronizacion(trabajo.id, usuario)
            q.tomarSincronizacion(trabajo.id)
            actual.puede_estar_en_nube != 0L
        } ?: return

        try {
            var lineaSubida: String? = null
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
                lineaSubida = traza.linea_id
            }
            if (trabajo.borrar) {
                db.transaction {
                    // Una descarga que ya recibió esta geometría no debe volver a mostrarla.
                    q.registrarBorradoTrazaLocal(trabajo.id)
                    q.eliminarTrazaRemota(trabajo.id)
                    q.eliminarTraza(trabajo.id)
                }
            } else {
                db.transaction {
                    lineaSubida?.let { q.marcarLineaPublicada(it) }
                    q.finalizarSincronizacion("sincronizado", null, 0, 0, 1, trabajo.id, 0)
                }
            }
        } catch (cancelacion: CancellationException) {
            registrarError(trabajo, "Se interrumpió la sincronización.")
            throw cancelacion
        } catch (error: Exception) {
            // No se persiste el cuerpo de la respuesta, que puede contener datos del recorrido.
            val respuesta = error as? PostgrestRestException
            val codigo = respuesta?.code
            if (!trabajo.borrar && codigo == "PT429") {
                q.aplazarSubidaPorCupo(
                    "Alcanzaste el límite de subidas por hora. Ruvi reintentará automáticamente.",
                    reloj.now().toEpochMilliseconds() + demoraCupoSubidaMs(respuesta.details),
                    if (pudoSubirseAntes) 1 else 0,
                    trabajo.id
                )
                return
            }
            val permanente = !trabajo.borrar && esRechazoPermanente(codigo)
            val mensaje = when {
                codigo == "42501" -> "La cuenta no tiene permiso para sincronizar esta ruta."
                codigo == "PGRST202" -> "La sincronización aún no está disponible en el servidor."
                permanente -> "El servidor rechazó los datos de esta ruta."
                trabajo.borrar -> "No se pudo borrar la ruta de la nube."
                else -> "No se pudo subir la ruta."
            }
            registrarError(trabajo, mensaje, permanente, pudoSubirseAntes || !permanente)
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
            actual.puede_estar_en_nube == 0L && (actual.estado_sync == "pendiente" || actual.error_permanente != 0L) ->
                q.eliminarTraza(id)
            dueno != null && dueno == usuario -> q.encolarBorrado(id)
            else -> return@transactionWithResult false
        }
        true
    }

    override fun descartarSubida(id: String, usuario: String): Boolean = db.transactionWithResult {
        val actual = q.trabajoDeSincronizacion(id).executeAsOneOrNull()
        if (actual?.usuario_id != usuario || actual.estado_sync != "error" || actual.borrar != 0L) {
            return@transactionWithResult false
        }
        if (actual.puede_estar_en_nube == 0L) q.eliminarTraza(id) else q.encolarBorrado(id)
        true
    }

    private fun registrarError(
        trabajo: TrabajoSincronizacion, mensaje: String, permanente: Boolean = false, posible: Boolean = true
    ) {
        val demora = if (permanente) null else demoraReintentoMs(trabajo.intentos + 1)
        val proximo = demora?.let { reloj.now().toEpochMilliseconds() + it } ?: 0
        q.finalizarSincronizacion(
            "error", mensaje, proximo, if (permanente) 1 else 0, if (posible) 1 else 0,
            trabajo.id, if (trabajo.borrar) 1 else 0
        )
    }

    private fun ColaTrazas.trabajo() = TrabajoSincronizacion(id, borrar != 0L, intentos, proximo_intento_ms)
}

internal fun esRechazoPermanente(codigo: String?): Boolean =
    codigo == "42501" || codigo?.startsWith("22") == true || codigo?.startsWith("23") == true

internal fun demoraCupoSubidaMs(detalle: JsonElement?): Long {
    val segundos = (detalle as? JsonPrimitive)?.longOrNull
    return (segundos?.takeIf { it in 1L..3600L } ?: 3600L) * 1_000L
}
