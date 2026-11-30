package com.jeanpierre.ruvi.domain

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.jeanpierre.ruvi.util.distanciaTotalMetros

class Grabador(private val ubicacion: UbicacionProvider) {

    val puntos = mutableStateListOf<PuntoGps>()
    var grabando by mutableStateOf(false)
        private set

    fun iniciar() {
        puntos.clear()
        grabando = true
        ubicacion.iniciar { punto ->
            if ((punto.precisionM ?: 0f) > 50f) return@iniciar

            val anterior = puntos.lastOrNull()
            if (anterior != null) {
                val dtS = (punto.tiempoMs - anterior.tiempoMs) / 1000.0
                val dist = com.jeanpierre.ruvi.util.distanciaMetros(anterior, punto)
                // descarta saltos imposibles (> 40 m/s = 144 km/h)
                if (dtS > 0 && dist / dtS > 40.0) return@iniciar
            }
            puntos.add(punto)
        }
    }

    fun detener() {
        ubicacion.detener()
        grabando = false
    }

    fun distanciaM(): Double = distanciaTotalMetros(puntos)
}
