package com.jeanpierre.ruvi.data

import com.jeanpierre.ruvi.db.RuviDatabase
import com.jeanpierre.ruvi.domain.PuntoGps
import com.jeanpierre.ruvi.domain.Ruta

data class RutaResumen(
    val id: String,
    val nombre: String,
    val tipo: String,
    val distanciaM: Double,
    val duracionS: Long,
    val grabadaEn: Long,
    val estadoSync: String
)

class RutaRepository(private val db: RuviDatabase) {

    fun guardar(ruta: Ruta, nombre: String, tipo: String, grabadaEn: Long) {
        val q = db.ruviQueries
        db.transaction {
            q.insertarRuta(ruta.id, nombre, tipo, ruta.distanciaM, ruta.duracionS, grabadaEn)
            ruta.puntos.forEachIndexed { i, p ->
                q.insertarPunto(
                    ruta.id, i.toLong(), p.lat, p.lon, p.tiempoMs, p.precisionM?.toDouble()
                )
            }
        }
    }

    fun listar(): List<RutaResumen> =
        db.ruviQueries.listarRutas().executeAsList().map {
            RutaResumen(it.id, it.nombre, it.tipo, it.distancia_m, it.duracion_s, it.grabada_en, it.estado_sync)
        }

    fun puntos(rutaId: String): List<PuntoGps> =
        db.ruviQueries.puntosDeRuta(rutaId).executeAsList().map {
            PuntoGps(it.lat, it.lon, it.tiempo_ms, it.precision_m?.toFloat())
        }

    fun eliminar(id: String) = db.ruviQueries.eliminarRuta(id)
}

