package com.jeanpierre.ruvi.data

import app.cash.sqldelight.Query
import com.jeanpierre.ruvi.db.RuviDatabase
import com.jeanpierre.ruvi.domain.DestinoTraza
import com.jeanpierre.ruvi.domain.Linea
import com.jeanpierre.ruvi.domain.PuntoGps
import com.jeanpierre.ruvi.domain.Ruta
import com.jeanpierre.ruvi.domain.RutaRemota
import com.jeanpierre.ruvi.domain.Sentido
import com.jeanpierre.ruvi.domain.Traza
import com.jeanpierre.ruvi.util.TrazaCandidata
import com.jeanpierre.ruvi.util.distanciaTotalMetros
import com.jeanpierre.ruvi.util.simplificarRuta
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlin.uuid.Uuid

data class RutaResumen(
    val linea: Linea,
    val traza: Traza,
    val usuarioId: String?,
    val borradoPendiente: Boolean,
    val puedeEstarEnNube: Boolean,
    val ultimoError: String?,
    val errorPermanente: Boolean,
    val esperaCupo: Boolean = false
) {
    val pendiente: Boolean get() = traza.estadoSync != "sincronizado"

    fun puedeEliminar(cuenta: String?): Boolean =
        !borradoPendiente && if (usuarioId == null) traza.estadoSync == "pendiente" else usuarioId == cuenta
}

internal fun List<RutaResumen>.visiblesPara(cuenta: String?): List<RutaResumen> =
    filter { it.usuarioId == null || it.usuarioId == cuenta }

internal fun List<RutaResumen>.hayPendientesDeOtraCuenta(cuenta: String?): Boolean =
    any { it.pendiente && it.usuarioId != null && it.usuarioId != cuenta }

class RutaRepository(private val db: RuviDatabase) {
    fun guardar(
        ruta: Ruta, destino: DestinoTraza, sentido: Sentido?, usuarioId: String? = null,
        fotos: List<ByteArray> = emptyList()
    ) {
        // La simplificación conserva los dos extremos y sus tiempos.
        val puntos = simplificarRuta(ruta.puntos)
        require(puntos.size >= 2) { "Una traza necesita por lo menos dos puntos." }
        val grabadaEn = puntos.first().tiempoMs
        val distancia = distanciaTotalMetros(puntos)
        val duracion = (puntos.last().tiempoMs - grabadaEn) / 1000
        val q = db.ruviQueries
        db.transaction {
            val lineaId = when (destino) {
                is DestinoTraza.Nueva -> {
                    val id = Uuid.random().toString()
                    q.insertarLinea(id, destino.nombre, destino.tipo, destino.tarifa)
                    id
                }
                is DestinoTraza.Existente -> {
                    checkNotNull(q.lineaPorId(destino.lineaId).executeAsOneOrNull()) { "La línea ya no está disponible." }
                    destino.lineaId
                }
            }
            q.insertarTraza(ruta.id, lineaId, distancia, duracion, grabadaEn, sentido?.clave, usuarioId)
            if (usuarioId != null) q.iniciarSincronizacion(ruta.id, usuarioId)
            if (fotos.isNotEmpty()) {
                if (!q.agregarFotos(lineaId, requireNotNull(usuarioId), fotos)) throw CupoFotosAgotado()
            }
            puntos.forEachIndexed { indice, punto ->
                q.insertarPunto(
                    ruta.id, indice.toLong(), punto.lat, punto.lon, punto.tiempoMs, punto.precisionM?.toDouble()
                )
            }
            // Si el proceso se cierra durante el guardado, se persiste todo o se conserva el borrador.
            q.eliminarBorrador()
        }
    }

    fun listar(): List<RutaResumen> =
        db.ruviQueries.listarTrazas().executeAsList().map {
            RutaResumen(
                linea = Linea(it.linea_id, it.nombre, it.tipo, it.tarifa),
                traza = Traza(
                    it.id, it.linea_id, it.distancia_m, it.duracion_s, it.grabada_en,
                    it.estado_sync, Sentido.desde(it.sentido)
                ),
                usuarioId = it.usuario_id,
                borradoPendiente = it.borrar != 0L,
                puedeEstarEnNube = it.puede_estar_en_nube != 0L,
                ultimoError = it.ultimo_error,
                errorPermanente = it.error_permanente != 0L,
                esperaCupo = it.espera_cupo != 0L
            )
        }

    val rutas = db.ruviQueries.listarTrazas().observarCambios().map { listar() }.distinctUntilChanged()

    internal fun listarRemotas(): List<RutaRemota> =
        db.ruviQueries.listarRemotas().executeAsList().map {
            RutaRemota(
                it.id, Linea(it.linea_id, it.nombre, it.tipo, it.tarifa), it.distancia_m,
                leerCoordenadas(Json.parseToJsonElement(it.coordenadas).jsonArray), it.propia_de, Sentido.desde(it.sentido)
            )
        }

    val rutasRemotas = db.ruviQueries.listarRemotas().observarCambios().map { listarRemotas() }
        .distinctUntilChanged().flowOn(Dispatchers.Default)

    fun listarLineas(): List<Linea> =
        db.ruviQueries.listarLineas().executeAsList().map { Linea(it.id, it.nombre, it.tipo, it.tarifa) }

    fun buscarLinea(id: String): Linea? =
        db.ruviQueries.lineaPorId(id).executeAsOneOrNull()?.let { Linea(it.id, it.nombre, it.tipo, it.tarifa) }

    fun trazasParaSugerencia(cuenta: String? = null): List<TrazaCandidata> {
        val locales = db.ruviQueries.trazasParaSugerencia(cuenta).executeAsList().groupBy { it.traza_id }
        val candidatas = locales.values.map { filas ->
            TrazaCandidata(
                filas.first().linea_id,
                filas.map { PuntoGps(it.lat, it.lon, it.tiempo_ms, it.precision_m?.toFloat()) }
            )
        }
        return candidatas + listarRemotas().filterNot { it.id in locales }.map { TrazaCandidata(it.linea.id, it.puntos) }
    }

    fun catalogoPara(cuenta: String?): List<Linea> =
        db.ruviQueries.catalogoPara(cuenta).executeAsList().map { Linea(it.id, it.nombre, it.tipo, it.tarifa) }

    fun puntos(trazaId: String): List<PuntoGps> =
        db.ruviQueries.puntosDeTraza(trazaId).executeAsList().map {
            PuntoGps(it.lat, it.lon, it.tiempo_ms, it.precision_m?.toFloat())
        }
}

internal fun Query<*>.observarCambios() = callbackFlow {
    val observador = Query.Listener { trySend(Unit) }
    addListener(observador)
    trySend(Unit)
    awaitClose { removeListener(observador) }
}.conflate()
