package com.jeanpierre.ruvi.data

import com.jeanpierre.ruvi.db.ModeracionPendiente
import com.jeanpierre.ruvi.db.RuviDatabase
import com.jeanpierre.ruvi.domain.AuthRepository
import com.jeanpierre.ruvi.domain.Conectividad
import com.jeanpierre.ruvi.domain.MAXIMO_COMENTARIO_REPORTE
import com.jeanpierre.ruvi.domain.MAXIMO_INTENTOS_SYNC
import com.jeanpierre.ruvi.domain.MotivoReporte
import com.jeanpierre.ruvi.domain.ObjetivoReporte
import com.jeanpierre.ruvi.domain.ResultadoSolicitud
import com.jeanpierre.ruvi.domain.RevisionPendiente
import com.jeanpierre.ruvi.domain.SolicitudModeracion
import com.jeanpierre.ruvi.domain.caracteresDeComentario
import com.jeanpierre.ruvi.domain.demoraReintentoMs
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.map
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.uuid.Uuid

private const val TIPO_FUSION = "fusion"

internal fun proximoCupoModeracionMs(ahora: Long): Long {
    val dia = 1.days.inWholeMilliseconds
    return ahora - ahora.mod(dia) + dia + 1_000L
}

class ModeracionRepository internal constructor(
    private val db: RuviDatabase, private val remoto: FuenteModeracion?,
    private val depuracion: Boolean = false, private val reloj: Clock = Clock.System
) {
    private val q = db.ruviQueries
    private fun ahora() = reloj.now().toEpochMilliseconds()

    fun reportar(cuenta: String?, linea: String, tipo: ObjetivoReporte, objetivo: String,
                 motivo: MotivoReporte, comentario: String): ResultadoSolicitud {
        val texto = comentario.trim()
        if (caracteresDeComentario(texto) > MAXIMO_COMENTARIO_REPORTE) {
            return ResultadoSolicitud.Error("El comentario puede tener hasta $MAXIMO_COMENTARIO_REPORTE caracteres.")
        }
        val idObjetivo = if (tipo == ObjetivoReporte.LINEA) linea else objetivo
        return guardar(cuenta, "${tipo.clave}:$idObjetivo", linea, idObjetivo, tipo.clave, motivo.clave, texto.ifBlank { null })
    }

    fun proponer(cuenta: String?, origen: String, destino: String): ResultadoSolicitud {
        if (origen == destino) return ResultadoSolicitud.Error("Elige una línea diferente.")
        return guardar(cuenta, "$TIPO_FUSION:$origen:$destino", origen, destino, TIPO_FUSION, null, null)
    }

    private fun guardar(cuenta: String?, clave: String, linea: String, objetivo: String,
                        tipo: String, motivo: String?, comentario: String?): ResultadoSolicitud {
        if (cuenta == null) return ResultadoSolicitud.Error("Inicia sesión para enviar tu solicitud.")
        return db.transactionWithResult {
            if (q.solicitudPorClave(cuenta, clave).executeAsOneOrNull() != null) {
                return@transactionWithResult ResultadoSolicitud.Error(
                    if (tipo == TIPO_FUSION) "Ya propusiste esta fusión." else "Ya reportaste este contenido."
                )
            }
            q.insertarSolicitudModeracion(Uuid.random().toString(), cuenta, clave, linea, objetivo, tipo, motivo, comentario, ahora())
            ResultadoSolicitud.Guardada
        }
    }

    fun observarSolicitudes(cuenta: String) = q.listarSolicitudes(cuenta).let { consulta ->
        consulta.observarCambios().map {
            consulta.executeAsList().map { fila ->
                val nombre = q.lineaPorId(fila.linea_id).executeAsOneOrNull()?.nombre
                val tipo = if (fila.tipo == TIPO_FUSION) "Propuesta de fusión" else
                    MotivoReporte.entries.firstOrNull { it.clave == fila.motivo }?.etiqueta ?: "Reporte"
                SolicitudModeracion(fila.id, listOfNotNull(tipo, nombre).joinToString(" · "),
                    fila.estado, fila.mensaje, fila.permanente != 0L)
            }
        }
    }

    fun reintentar(cuenta: String, id: String) { q.reintentarSolicitud(cuenta, id) }

    suspend fun candidatas(linea: String) = checkNotNull(remoto).candidatas(linea)
    suspend fun esAdmin(): Boolean = remoto?.esAdmin() ?: false
    internal suspend fun pendientes(despues: RevisionPendiente?) = checkNotNull(remoto).pendientes(despues)

    suspend fun resolverLinea(id: String): String {
        val principal = remoto?.lineaActual(id) ?: return id
        if (principal.id != id) {
            db.transaction {
                q.insertarLineaDescargada(principal.id, principal.nombre, principal.tipo, principal.tarifa)
                q.actualizarLineaDescargada(principal.nombre, principal.tipo, principal.tarifa, principal.id)
                q.guardarRedireccionLinea(principal.id, id)
                q.moverTrazasLocales(principal.id, id)
            }
        }
        return principal.id
    }

    fun mensaje(error: Exception): String {
        val pg = error as? PostgrestRestException
        val claro = when (pg?.code) {
            "23505" -> "Ya enviaste esta solicitud."
            "PT429" -> "Alcanzaste el límite diario. El envío se retomará al comenzar el siguiente día UTC."
            "42501" -> "Tu cuenta no tiene permiso para realizar esta acción."
            "22023", "23503", "23514" -> "El contenido ya no está disponible o la solicitud no es válida."
            "PGRST202", "PGRST205" -> "La moderación aún no está disponible en el servidor."
            else -> "No se pudo completar la solicitud. Revisa la conexión e inténtalo de nuevo."
        }
        return if (depuracion && pg != null) "$claro (${pg.code}: ${pg.message})" else claro
    }

    internal fun recuperar() { q.recuperarSolicitudes() }
    internal fun observarCola(cuenta: String) = q.siguienteSolicitud(cuenta, MAXIMO_INTENTOS_SYNC).observarCambios()
    internal fun siguiente(cuenta: String) =
        remoto?.let { q.siguienteSolicitud(cuenta, MAXIMO_INTENTOS_SYNC).executeAsOneOrNull() }

    internal suspend fun procesar(cuenta: String) {
        val fuente = remoto ?: return
        val solicitud = db.transactionWithResult<ModeracionPendiente?> {
            val lista = siguiente(cuenta)?.takeIf { it.proximo_ms <= ahora() }
            if (lista != null) q.tomarSolicitud(lista.id)
            lista
        } ?: return
        val intento = solicitud.intentos + 1
        try {
            fuente.enviar(solicitud)
            q.finalizarSolicitud("enviada", null, 0, 0, intento, solicitud.id)
        } catch (cancelacion: CancellationException) {
            q.finalizarSolicitud("error", "Se interrumpió el envío.", ahora(), 0, solicitud.intentos, solicitud.id)
            throw cancelacion
        } catch (error: Exception) {
            val codigo = (error as? PostgrestRestException)?.code
            val sinCupo = codigo == "PT429"
            val permanente = esRechazoPermanente(codigo)
            val proximo = if (sinCupo) proximoCupoModeracionMs(ahora()) else ahora() + (demoraReintentoMs(intento) ?: 0)
            q.finalizarSolicitud("error", mensaje(error), proximo, if (permanente) 1 else 0,
                if (sinCupo) solicitud.intentos else intento, solicitud.id)
        }
    }
}

fun iniciarSincronizacionModeracion(
    repositorio: ModeracionRepository, auth: AuthRepository, red: Conectividad, alcance: CoroutineScope,
    reloj: Clock = Clock.System
) = iniciarColaConSesion(auth, red, alcance, reloj, repositorio::recuperar, repositorio::observarCola,
    { repositorio.siguiente(it)?.proximo_ms }, repositorio::procesar)
