package com.jeanpierre.ruvi.data

import com.jeanpierre.ruvi.db.RuviDatabase
import com.jeanpierre.ruvi.domain.ResultadoDescargaMapa
import com.jeanpierre.ruvi.domain.RutaRemota
import com.jeanpierre.ruvi.domain.ZonaMapa
import io.github.jan.supabase.exceptions.HttpRequestException
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock

private const val CURSOR_BORRADOS = "mapa_cursor_borrados"
private const val TAMANO_PAGINA = 100
private const val VIGENCIA_ZONA_MS = 15 * 60 * 1000L

internal class DescargaMapa(
    private val db: RuviDatabase,
    private val fuente: FuenteDescargaMapa?,
    private val reloj: Clock
) {
    private val q = db.ruviQueries
    private val bloqueo = Mutex()

    suspend fun descargar(zonas: List<ZonaMapa>, cuenta: String?, forzar: Boolean): ResultadoDescargaMapa = bloqueo.withLock {
        if (fuente == null) return@withLock ResultadoDescargaMapa.NoConfigurada
        try {
            // Separa la frescura de cada sesión: la geometría es pública, «Tuya» depende de la cuenta.
            val claveCuenta = cuenta.orEmpty()
            val ahora = reloj.now().toEpochMilliseconds()
            val porDescargar = zonas.distinct().filter { zona ->
                val fecha = q.fechaDescargaZona(zona.clave, claveCuenta).executeAsOneOrNull()
                forzar || fecha == null || ahora - fecha !in 0 until VIGENCIA_ZONA_MS
            }
            if (porDescargar.isEmpty()) return@withLock ResultadoDescargaMapa.Exito

            val trazas = porDescargar.flatMap { zona ->
                reunirPaginas("", { pagina, limite ->
                    fuente.trazas(zona, cuenta, pagina.ifEmpty { null }, limite)
                }, RutaRemota::id)
            }
            val desde = q.leerPreferencia(CURSOR_BORRADOS).executeAsOneOrNull()?.toLong() ?: 0L
            val borrados = reunirPaginas(desde, fuente::borrados, TrazaBorrada::orden)
            currentCoroutineContext().ensureActive()
            db.transaction {
                trazas.forEach { ruta ->
                    val (id, nombre, tipo, tarifa) = ruta.linea
                    q.insertarLineaDescargada(id, nombre, tipo, tarifa)
                    q.actualizarLineaDescargada(nombre, tipo, tarifa, id)
                    val coordenadas = codificarCoordenadas(ruta.puntos).toString()
                    q.insertarTrazaRemota(ruta.id, id, ruta.distanciaM, coordenadas, ruta.propiaDe)
                    q.actualizarTrazaRemota(id, ruta.distanciaM, coordenadas, ruta.propiaDe, ruta.id)
                }
                // El feed se consulta después de las páginas para excluir trazas borradas durante la descarga.
                borrados.forEach {
                    q.eliminarTrazaRemota(it.id)
                    q.eliminarLocalPublicado(it.id)
                }
                borrados.lastOrNull()?.let { q.guardarPreferencia(CURSOR_BORRADOS, it.orden.toString()) }
                val descargadaEn = reloj.now().toEpochMilliseconds()
                porDescargar.forEach { q.marcarZonaDescargada(it.clave, claveCuenta, descargadaEn) }
            }
            ResultadoDescargaMapa.Exito
        } catch (cancelacion: CancellationException) {
            throw cancelacion
        } catch (error: Exception) {
            val mensaje = when (error) {
                is HttpRequestTimeoutException -> "El servidor tardó demasiado en responder."
                is HttpRequestException -> "No se pudo conectar con el servidor del mapa."
                is PostgrestRestException -> when (error.code) {
                    "PGRST202", "PGRST205", "42703", "42P01" ->
                        "La descarga del mapa aún no está disponible en el servidor."
                    "42501" -> "El servidor no permitió leer las rutas públicas."
                    else -> "El servidor no pudo actualizar el mapa."
                }
                else -> "No se pudo descargar el mapa."
            }
            ResultadoDescargaMapa.Error(mensaje)
        }
    }

    private suspend fun <Cursor : Comparable<Cursor>, Fila> reunirPaginas(
        desde: Cursor,
        cargar: suspend (Cursor, Int) -> List<Fila>,
        cursorDe: (Fila) -> Cursor
    ): List<Fila> {
        val filas = mutableListOf<Fila>()
        var cursor = desde
        do {
            currentCoroutineContext().ensureActive()
            val pagina = cargar(cursor, TAMANO_PAGINA)
            val siguiente = pagina.lastOrNull()?.let(cursorDe) ?: return filas
            check(siguiente > cursor) { "La página no avanzó." }
            filas.addAll(pagina)
            if (pagina.size < TAMANO_PAGINA) return filas
            cursor = siguiente
        } while (true)
    }
}
