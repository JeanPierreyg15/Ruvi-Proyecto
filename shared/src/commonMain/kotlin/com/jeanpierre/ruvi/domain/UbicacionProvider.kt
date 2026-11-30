package com.jeanpierre.ruvi.domain

interface UbicacionProvider {
    fun iniciar(onPunto: (PuntoGps) -> Unit)
    fun detener()
}