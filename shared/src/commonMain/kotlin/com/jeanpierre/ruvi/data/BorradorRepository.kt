package com.jeanpierre.ruvi.data

import com.jeanpierre.ruvi.db.RuviDatabase
import com.jeanpierre.ruvi.domain.BorradorGrabacion
import com.jeanpierre.ruvi.domain.PuntoGps

/**
 * Guarda los puntos de la grabación en curso en SQLite para poder recuperarlos
 * si Android mata el proceso antes de guardar la ruta.
 */
class BorradorRepository(private val db: RuviDatabase) : BorradorGrabacion {

    private var orden = 0

    override fun iniciar() {
        db.ruviQueries.eliminarBorrador()
        orden = 0
    }

    override fun agregar(punto: PuntoGps) {
        db.ruviQueries.insertarBorradorPunto(
            orden.toLong(),
            punto.lat,
            punto.lon,
            punto.tiempoMs,
            punto.precisionM?.toDouble()
        )
        orden++
    }

    override fun puntos(): List<PuntoGps> =
        db.ruviQueries.listarBorrador().executeAsList().map {
            PuntoGps(it.lat, it.lon, it.tiempo_ms, it.precision_m?.toFloat())
        }

    override fun limpiar() {
        db.ruviQueries.eliminarBorrador()
        orden = 0
    }
}
