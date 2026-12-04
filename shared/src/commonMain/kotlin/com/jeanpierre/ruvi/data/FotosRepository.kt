package com.jeanpierre.ruvi.data

import com.jeanpierre.ruvi.db.RuviDatabase
import com.jeanpierre.ruvi.db.RuviQueries
import com.jeanpierre.ruvi.db.FotoLocal
import com.jeanpierre.ruvi.domain.MAXIMO_BYTES_FOTO
import com.jeanpierre.ruvi.domain.MAXIMO_INTENTOS_SYNC
import com.jeanpierre.ruvi.domain.demoraReintentoMs
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.uuid.Uuid

const val MAXIMO_FOTOS_POR_LINEA = 3
internal class CupoFotosAgotado : IllegalStateException("Esta línea admite hasta tres fotos por cuenta.")

data class FotoLinea(
    val id: String, val usuarioId: String, val estado: String,
    val mensaje: String?, val borrar: Boolean, val publica: Boolean
)

class FotosRepository internal constructor(
    private val db: RuviDatabase,
    private val remoto: FuenteFotos?,
    private val reloj: Clock = Clock.System
) {
    private val q = db.ruviQueries
    private val operaciones = Mutex()

    fun observar(linea: String, cuenta: String?) = q.estadoFotosLocales(linea, cuenta.orEmpty())
        .observarCambios().map {
            q.estadoFotosLocales(linea, cuenta.orEmpty()).executeAsList().map {
                FotoLinea(it.id, it.usuario_id, it.estado, it.mensaje, it.borrar != 0L, it.estado == "subida")
            }
        }.distinctUntilChanged()

    fun agregar(linea: String, cuenta: String, jpeg: ByteArray): Boolean =
        db.transactionWithResult { q.agregarFotos(linea, cuenta, listOf(jpeg)) }

    fun solicitarBorrado(id: String, cuenta: String): Boolean = db.transactionWithResult {
        val local = q.fotoLocal(id, cuenta).executeAsOneOrNull()
        if (local != null) {
            if (local.contactada == 0L) q.eliminarFotoLocal(id) else q.encolarBorradoFoto(id)
        } else {
            val publica = q.fotoPublica(id).executeAsOneOrNull()
            if (publica?.usuario_id != cuenta) return@transactionWithResult false
            q.insertarFotoLocal(id, publica.linea_id, cuenta, null, 1, 1)
        }
        true
    }

    fun reintentar(id: String, cuenta: String) {
        q.reintentarFoto(id, cuenta)
    }

    suspend fun actualizar(linea: String) = operaciones.withLock {
        val fotos = checkNotNull(remoto).listar(linea)
        currentCoroutineContext().ensureActive()
        db.transaction {
            q.vaciarFotosPublicasDeLinea(linea)
            fotos.forEach { q.insertarFotoPublica(it.id, linea, it.usuario) }
            q.reconciliarFotosSubidas(linea)
        }
    }

    suspend fun imagen(foto: FotoLinea, cuenta: String?, permitirRed: Boolean): ByteArray? {
        val jpeg = cuenta?.let { q.fotoLocal(foto.id, it).executeAsOneOrNull()?.jpeg }
        return jpeg ?: if (permitirRed && foto.publica) remoto?.descargar(FotoRemota(foto.id, foto.usuarioId)) else null
    }

    internal fun recuperar() { q.recuperarFotos() }

    internal suspend fun limpiarBaja(limpiar: suspend () -> Unit) = operaciones.withLock { limpiar() }

    internal fun observarCola(cuenta: String) =
        q.proximaFotoLocal(cuenta, MAXIMO_INTENTOS_SYNC).observarCambios()

    internal fun siguiente(cuenta: String) =
        remoto?.let { q.proximaFotoLocal(cuenta, MAXIMO_INTENTOS_SYNC).executeAsOneOrNull() }

    internal suspend fun procesar(cuenta: String) = operaciones.withLock {
        if (remoto == null) return@withLock
        val foto = db.transactionWithResult<FotoLocal?> {
            val ahora = reloj.now().toEpochMilliseconds()
            val siguiente = siguiente(cuenta)?.takeIf { it.proximo_ms <= ahora }
            val local = siguiente?.let { q.fotoLocal(it.id, cuenta).executeAsOneOrNull() }
            if (local != null) q.tomarFoto(local.id)
            local
        } ?: return@withLock
        val referencia = FotoRemota(foto.id, cuenta)
        fun fallo(mensaje: String) {
            val espera = demoraReintentoMs(foto.intentos + 1) ?: 0
            q.finalizarFoto("error", mensaje, reloj.now().toEpochMilliseconds() + espera, foto.id, foto.borrar)
        }

        try {
            if (foto.borrar == 1L) {
                remoto.borrar(referencia)
                db.transaction {
                    q.eliminarFotoLocal(foto.id)
                    q.eliminarFotoPublica(foto.id)
                }
            } else {
                remoto.subir(referencia, foto.linea_id, checkNotNull(foto.jpeg))
                db.transaction {
                    q.insertarFotoPublica(foto.id, foto.linea_id, cuenta)
                    q.finalizarFoto("subida", null, 0, foto.id, 0)
                }
            }
        } catch (error: CancellationException) {
            fallo("Se interrumpió la sincronización.")
            throw error
        } catch (error: Exception) {
            val mensaje = when {
                (error as? PostgrestRestException)?.code == "23514" -> "Ya tienes tres fotos en esta línea."
                foto.borrar == 1L -> "No se pudo borrar la foto."
                else -> "No se pudo subir la foto."
            }
            fallo(mensaje)
        }
    }
}

// Debe llamarse dentro de la transacción que agrega las fotos o que guarda el recorrido.
internal fun RuviQueries.agregarFotos(linea: String, cuenta: String, fotos: List<ByteArray>): Boolean {
    require(fotos.all { it.isNotEmpty() && it.size < MAXIMO_BYTES_FOTO })
    if (contarFotosLocales(linea, cuenta).executeAsOne() + fotos.size > MAXIMO_FOTOS_POR_LINEA) return false
    fotos.forEach { insertarFotoLocal(Uuid.random().toString(), linea, cuenta, it, 0, 0) }
    return true
}
