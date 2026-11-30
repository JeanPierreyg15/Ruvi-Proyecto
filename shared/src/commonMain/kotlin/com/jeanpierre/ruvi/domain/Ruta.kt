package com.jeanpierre.ruvi.domain

data class Ruta(
    val id: String,
    val puntos: List<PuntoGps>,
    val distanciaM: Double = 0.0,
    val duracionS: Long = 0
)