package com.jeanpierre.ruvi.domain

data class PuntoGps(
    val lat: Double,
    val lon: Double,
    val tiempoMs: Long,
    val precisionM: Float? = null
)