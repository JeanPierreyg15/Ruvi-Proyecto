package com.jeanpierre.ruvi.data

import com.jeanpierre.ruvi.db.RuviDatabase
import com.jeanpierre.ruvi.db.RuviQueries
import com.jeanpierre.ruvi.db.Voto
import com.jeanpierre.ruvi.domain.EstadoVigencia
import com.jeanpierre.ruvi.domain.EstadoVoto
import com.jeanpierre.ruvi.domain.MAXIMO_INTENTOS_SYNC
import com.jeanpierre.ruvi.domain.MiVoto
import com.jeanpierre.ruvi.domain.VigenciaLinea
import com.jeanpierre.ruvi.domain.demoraReintentoMs
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.uuid.Uuid

class VotoRepository internal constructor(
    private val db: RuviDatabase,
    private val fuente: FuenteVotos?,
    private val depuracion: Boolean = false,
    private val reloj: Clock = Clock.System
) {
    private val q = db.ruviQueries
    private val red = Mutex()
    private fun ahora() = reloj.now().toEpochMilliseconds()

    fun guardar(linea: String, cuenta: String?, vigente: Boolean): Boolean {
        if (cuenta == null) return false
        db.transaction {
            val actual = q.votoDeUsuarioEnLinea(cuenta, linea).executeAsOneOrNull()
            val valor = vigente.aEntero()
            if (actual == null) q.insertarVoto(Uuid.random().toString(), linea, cuenta, valor, ahora(), "pendiente")
            else q.actualizarVoto(valor, ahora(), actual.id)
        }
        return true
    }

    fun observarMiVoto(linea: String, cuenta: String) =
        q.votoDeUsuarioEnLinea(cuenta, linea).let { consulta ->
            consulta.observarCambios().map { consulta.executeAsOneOrNull()?.miVoto() }.distinctUntilChanged()
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    val vigencias = q.listarVigencias().observarCambios().transformLatest {
        val cache = q.listarVigencias().executeAsList().associate {
            it.linea_id to VigenciaLinea(EstadoVigencia.entries.first { estado -> estado.clave == it.estado },
                it.cantidad, it.ultimo_ms, it.vence_ms)
        }
        do {
            val ahora = ahora()
            val recientes = cache.filterValues { it.vigenteEn(ahora) }
            emit(recientes)
            val vence = recientes.values.mapNotNull { it.venceMs }.minOrNull() ?: break
            delay((vence - ahora).coerceAtLeast(1))
        } while (true)
    }.distinctUntilChanged()

    fun reintentar(linea: String, cuenta: String) {
        q.reintentarVoto(cuenta, linea)
    }

    suspend fun actualizarMiVoto(linea: String, cuenta: String): String? = red.withLock {
        val remoto = fuente ?: return@withLock "La sincronización de votos no está configurada."
        try {
            val confirmado = remoto.mio(linea, cuenta) ?: return@withLock null
            db.transaction {
                val local = q.votoDeUsuarioEnLinea(cuenta, linea).executeAsOneOrNull()
                if (local == null) {
                    // Tras una fusión, el UUID remoto puede seguir en la caché de la línea absorbida.
                    val id = if (q.votoPorId(confirmado.id, cuenta).executeAsOneOrNull() == null) {
                        confirmado.id
                    } else {
                        Uuid.random().toString()
                    }
                    q.insertarVoto(id, linea, cuenta, confirmado.vigente.aEntero(), confirmado.fechaMs, "subido")
                } else {
                    q.actualizarVotoConfirmado(confirmado.vigente.aEntero(), confirmado.fechaMs, local.id)
                }
            }
            null
        } catch (cancelacion: CancellationException) {
            throw cancelacion
        } catch (error: Exception) {
            describirFalloVoto(error, depuracion)
        }
    }

    internal fun recuperar() { q.recuperarVotos() }
    internal fun observarCola(cuenta: String) = q.proximoVoto(cuenta, MAXIMO_INTENTOS_SYNC).observarCambios()
    internal fun siguiente(cuenta: String) =
        fuente?.let { q.proximoVoto(cuenta, MAXIMO_INTENTOS_SYNC).executeAsOneOrNull() }

    internal suspend fun procesar(cuenta: String) = red.withLock {
        val remoto = fuente ?: return@withLock
        val voto = db.transactionWithResult<Voto?> {
            val listo = siguiente(cuenta)?.takeIf { it.proximo_ms <= ahora() }
            val actual = listo?.let { q.votoPorId(it.id, cuenta).executeAsOneOrNull() }
            if (actual != null) q.tomarVoto(actual.id)
            actual
        } ?: return@withLock
        fun fallar(mensaje: String, permanente: Boolean) {
            val espera = demoraReintentoMs(voto.intentos + 1) ?: 0
            q.fallarVoto(mensaje, ahora() + espera, permanente.aEntero(), voto.id, voto.revision)
        }
        try {
            val confirmado = remoto.votar(voto.id, voto.linea_id, cuenta, voto.vigente != 0L)
            q.confirmarVoto(confirmado.fechaMs, voto.id, voto.revision)
        } catch (cancelacion: CancellationException) {
            fallar("Se interrumpió la sincronización.", false)
            throw cancelacion
        } catch (error: Exception) {
            fallar(describirFalloVoto(error, depuracion), esRechazoPermanente((error as? PostgrestRestException)?.code))
            return@withLock
        }

        val consulta = ahora()
        try {
            val datos = remoto.vigencias(listOf(voto.linea_id))
            db.transaction { q.guardarVigencias(datos, consulta) }
        } catch (cancelacion: CancellationException) {
            throw cancelacion
        } catch (_: Exception) {
            // El voto ya se confirmó; la próxima consulta del mapa o detalle refresca el agregado.
        }
    }

    private fun Voto.miVoto() = MiVoto(
        vigente != 0L, EstadoVoto.valueOf(estado_sync.uppercase()), ultimo_error, permanente != 0L
    )
}

private fun Boolean.aEntero() = if (this) 1L else 0L

internal fun RuviQueries.guardarVigencias(datos: Map<String, VigenciaLinea>, consulta: Long) {
    datos.forEach { (linea, vigencia) ->
        val (estado, cantidad, ultimo, vence) = vigencia
        guardarVigencia(linea, estado.clave, cantidad, ultimo, vence, consulta)
        actualizarVigencia(estado.clave, cantidad, ultimo, vence, consulta, linea)
    }
}

internal fun describirFalloVoto(error: Exception, depuracion: Boolean): String {
    val remoto = error as? PostgrestRestException
    val claro = when (remoto?.code) {
        "PT429" -> "Espera unos segundos entre cambios de voto."
        "42501" -> "No tienes permiso para sincronizar este voto."
        "PGRST202", "PGRST205" -> "La votación aún no está habilitada en el servidor."
        "23503" -> "La línea ya no está disponible para votar."
        else -> if (esRechazoPermanente(remoto?.code)) "El servidor rechazó este voto."
                else "No se pudo sincronizar el voto."
    }
    return if (depuracion && remoto != null) "$claro (${remoto.code}: ${remoto.message})" else claro
}
