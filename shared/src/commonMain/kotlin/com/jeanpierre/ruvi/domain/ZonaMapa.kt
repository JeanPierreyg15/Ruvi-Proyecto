package com.jeanpierre.ruvi.domain

import kotlin.math.ceil
import kotlin.math.floor

data class RecuadroMapa(val oeste: Double, val sur: Double, val este: Double, val norte: Double)

data class ZonaMapa(val recuadro: RecuadroMapa, val detalle: Int) {
    val clave: String get() = with(recuadro) { "$detalle:$oeste:$sur:$este:$norte" }

    // La geometría usa SRID 4326; PostGIS recibe tolerancias en grados.
    val tolerancia: Double get() = when (detalle) {
        12 -> 0.0002
        14 -> 0.00006
        else -> 0.00002
    }
}

const val ZOOM_MINIMO_DESCARGA = 12

fun zonasVisibles(recuadro: RecuadroMapa, zoom: Double): List<ZonaMapa> {
    val (oeste, sur, este, norte) = recuadro
    if (!zoom.isFinite() || zoom < ZOOM_MINIMO_DESCARGA ||
        !listOf(oeste, sur, este, norte).all { it.isFinite() } || este <= oeste || norte <= sur
    ) return emptyList()

    val detalle = when {
        zoom >= 16 -> 16
        zoom >= 14 -> 14
        else -> 12
    }
    val longitudOeste = ((oeste + 180) % 360 + 360) % 360 - 180
    val longitudEste = longitudOeste + (este - oeste)
    val latitudSur = sur.coerceAtLeast(-90.0)
    val latitudNorte = norte.coerceAtMost(90.0)
    if (latitudSur >= latitudNorte) return emptyList()

    // Redondea hacia fuera para reutilizar una zona al hacer movimientos pequeños.
    val divisionesPorGrado = when (detalle) {
        12 -> 20
        14 -> 100
        else -> 200
    }
    fun minimo(valor: Double) = floor(valor * divisionesPorGrado) / divisionesPorGrado
    fun maximo(valor: Double) = ceil(valor * divisionesPorGrado) / divisionesPorGrado
    fun zona(inicio: Double, fin: Double) = ZonaMapa(
        RecuadroMapa(minimo(inicio), minimo(latitudSur), maximo(fin), maximo(latitudNorte)),
        detalle
    )
    return when {
        este - oeste >= 360 -> listOf(zona(-180.0, 180.0))
        longitudEste > 180 -> listOf(zona(longitudOeste, 180.0), zona(-180.0, longitudEste - 360))
        else -> listOf(zona(longitudOeste, longitudEste))
    }
}
