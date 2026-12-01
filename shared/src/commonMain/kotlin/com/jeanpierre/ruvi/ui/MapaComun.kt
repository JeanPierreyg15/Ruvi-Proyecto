package com.jeanpierre.ruvi.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import com.jeanpierre.ruvi.domain.PuntoGps
import com.jeanpierre.ruvi.ui.tema.TipoTransporte
import org.maplibre.compose.interaction.MapInteractions
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.BoundingBox
import ruvi.shared.generated.resources.Res

private val FondoMapaOscuro = BaseStyle.Json(
    """{"version":8,"sources":{},"layers":[{"id":"fondo","type":"background","paint":{"background-color":"#0C0C0C"}}]}"""
)
private val FondoMapaClaro = BaseStyle.Json(
    """{"version":8,"sources":{},"layers":[{"id":"fondo","type":"background","paint":{"background-color":"#EEEEEB"}}]}"""
)

internal fun estiloMapaSinConexion(oscuro: Boolean): BaseStyle =
    if (oscuro) FondoMapaOscuro else FondoMapaClaro

@Composable
internal fun estiloMapa(oscuro: Boolean, tresD: Boolean = false): BaseStyle {
    if (tresD) return BaseStyle.Uri("https://tiles.openfreemap.org/styles/liberty")
    if (!oscuro) return BaseStyle.Uri("https://tiles.openfreemap.org/styles/positron")
    return produceState<BaseStyle>(FondoMapaOscuro) {
        value = BaseStyle.Json(Res.readBytes("files/mapas/ruvi-oscuro.json").decodeToString())
    }.value
}

internal val InteraccionesMapa2D = MapInteractions {
    camera { pitch { enabled = false } }
}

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
internal fun colorTipo(tipo: String, oscuro: Boolean): Color =
    TipoTransporte.desde(tipo)?.color(oscuro)
        ?: if (oscuro) Color(0xFF8CE0D5) else Color(0xFF005652)
