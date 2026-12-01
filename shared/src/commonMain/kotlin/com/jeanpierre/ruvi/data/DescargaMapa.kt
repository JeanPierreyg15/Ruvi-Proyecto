package com.jeanpierre.ruvi.data

import com.jeanpierre.ruvi.db.RuviDatabase
import com.jeanpierre.ruvi.domain.ResultadoDescargaMapa
import com.jeanpierre.ruvi.domain.RutaRemota
import com.jeanpierre.ruvi.domain.ZonaMapa
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val CURSOR_BORRADOS = "mapa_cursor_borrados"
private const val TAMANO_PAGINA = 100

internal class DescargaMapa(private val db: RuviDatabase, private val fuente: FuenteDescargaMapa?) {
    private val q = db.ruviQueries
    private val bloqueo = Mutex()

    suspend fun descargar(zonas: List<ZonaMapa>, cuenta: String?): ResultadoDescargaMapa = bloqueo.withLock {
        if (fuente == null) return@withLock ResultadoDescargaMapa.NoConfigurada
        if (zonas.isEmpty()) return@withLock ResultadoDescargaMapa.Exito
        try {
            val trazas = zonas.flatMap { zona ->
                reunirPaginas<String?, RutaRemota>(null, { pagina, limite ->
                    fuente.trazas(zona, cuenta, pagina, limite)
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
            }
            ResultadoDescargaMapa.Exito
        } catch (cancelacion: CancellationException) {
            throw cancelacion
        } catch (error: Exception) {
            val mensaje = when ((error as? PostgrestRestException)?.code) {
                "PGRST202" -> "La descarga del mapa aún no está disponible en el servidor."
                "42501" -> "El servidor no permitió leer las rutas públicas."
                else -> "No se pudo descargar el mapa."
            }
            ResultadoDescargaMapa.Error(mensaje)
        }
    }

    private suspend fun <Cursor, Fila> reunirPaginas(
        desde: Cursor,
        cargar: suspend (Cursor, Int) -> List<Fila>,
        cursorDe: (Fila) -> Cursor
    ): List<Fila> {
        val filas = mutableListOf<Fila>()
        var cursor = desde
        do {
            currentCoroutineContext().ensureActive()
            val pagina = cargar(cursor, TAMANO_PAGINA)
            filas.addAll(pagina)
            if (pagina.size < TAMANO_PAGINA) return filas
            val siguiente = cursorDe(pagina.last())
            check(siguiente != cursor) { "La página no avanzó." }
            cursor = siguiente
        } while (true)
    }
}
