package com.jeanpierre.ruvi.domain

data class RutaRemota(
    val id: String,
    val linea: Linea,
    val distanciaM: Double,
    val puntos: List<PuntoGps>,
    val propiaDe: String?,
    val sentido: Sentido? = null
)

sealed interface ResultadoDescargaMapa {
    data object Exito : ResultadoDescargaMapa
    data object NoConfigurada : ResultadoDescargaMapa
    data class Error(val mensaje: String) : ResultadoDescargaMapa
}
