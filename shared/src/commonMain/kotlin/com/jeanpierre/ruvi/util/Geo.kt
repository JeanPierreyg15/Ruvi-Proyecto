package com.jeanpierre.ruvi.util

import com.jeanpierre.ruvi.domain.PuntoGps
import kotlin.math.*

private const val RADIO_TIERRA_M = 6_371_000.0

fun distanciaMetros(a: PuntoGps, b: PuntoGps): Double {
    val dLat = (b.lat - a.lat).toRadians()
    val dLon = (b.lon - a.lon).toRadians()
    val h = sin(dLat / 2).pow(2) +
            cos(a.lat.toRadians()) * cos(b.lat.toRadians()) * sin(dLon / 2).pow(2)
    return 2 * RADIO_TIERRA_M * asin(sqrt(h))
}

fun distanciaTotalMetros(puntos: List<PuntoGps>): Double =
    puntos.zipWithNext { a, b -> distanciaMetros(a, b) }.sum()

private fun Double.toRadians() = this * PI / 180.0

