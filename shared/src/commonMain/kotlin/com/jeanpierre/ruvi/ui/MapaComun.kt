package com.jeanpierre.ruvi.ui

import androidx.compose.ui.graphics.Color
import com.jeanpierre.ruvi.domain.PuntoGps
import org.maplibre.spatialk.geojson.BoundingBox

fun urlEstilo(oscuro: Boolean) =
    if (oscuro) "https://tiles.openfreemap.org/styles/dark"
    else "https://tiles.openfreemap.org/styles/liberty"

/** Caja que contiene todos los puntos, con un pequeño margen. */
internal fun cajaDe(puntos: List<PuntoGps>): BoundingBox? {
    if (puntos.isEmpty()) return null
    val margen = 0.0004
    return BoundingBox(
        west = puntos.minOf { it.lon } - margen,
        south = puntos.minOf { it.lat } - margen,
        east = puntos.maxOf { it.lon } + margen,
        north = puntos.maxOf { it.lat } + margen
    )
}

internal fun colorBorde(oscuro: Boolean): Color =
    if (oscuro) Color.Black else Color.White

/** Color de la línea según el tipo de transporte y el tema. */
internal fun colorTipo(tipo: String, oscuro: Boolean): Color = when (tipo.lowercase()) {
    "micro" -> if (oscuro) Color(0xFF90CAF9) else Color(0xFF1565C0)
    "combi" -> if (oscuro) Color(0xFFA5D6A7) else Color(0xFF2E7D32)
    "colectivo" -> if (oscuro) Color(0xFFFFCC80) else Color(0xFFE65100)
    else -> if (oscuro) Color(0xFFD0BCFF) else Color(0xFF6650A4)
}
