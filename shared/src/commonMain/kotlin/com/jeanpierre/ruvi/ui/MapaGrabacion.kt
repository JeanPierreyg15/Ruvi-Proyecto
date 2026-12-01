package com.jeanpierre.ruvi.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.domain.PuntoGps
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.layers.CircleLayer
import org.maplibre.compose.layers.LineLayer
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.overlay.MapOverlay
import org.maplibre.compose.overlay.include
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.LineString
import org.maplibre.spatialk.geojson.Point
import org.maplibre.spatialk.geojson.Position

/** Mapa de la pantalla de grabación: dibuja la traza y sigue la posición. */
@Composable
fun MapaGrabacion(
    puntos: List<PuntoGps>,
    grabando: Boolean,
    oscuro: Boolean,
    modifier: Modifier = Modifier
) {
    val ultimo = puntos.lastOrNull()
    val centro = remember(ultimo) {
        if (ultimo == null) Position(longitude = -75.7286, latitude = -14.0678)
        else Position(longitude = ultimo.lon, latitude = ultimo.lat)
    }
    val linea = remember(puntos) {
        if (puntos.size >= 2) LineString(puntos.map { Position(longitude = it.lon, latitude = it.lat) })
        else null
    }

    val colorTraza = MaterialTheme.colorScheme.primary
    val estado = rememberMapState(
        baseStyle = BaseStyle.Uri(urlEstilo(oscuro)),
        initialCameraPosition = CameraPosition(center = centro, zoom = 15.0)
    ) {
        if (linea != null) {
            val fuente = rememberGeoJsonSource(GeoJsonData.Features(linea))
            LineLayer(
                id = "grabacion-borde",
                source = fuente,
                color = const(colorBorde(oscuro)),
                width = const(13.dp)
            )
            LineLayer(
                id = "grabacion",
                source = fuente,
                color = const(colorTraza),
                width = const(8.dp)
            )
        }
        if (grabando && ultimo != null) {
            val posicion = remember(ultimo) { Point(Position(longitude = ultimo.lon, latitude = ultimo.lat)) }
            val fuente = rememberGeoJsonSource(GeoJsonData.Features(posicion))
            CircleLayer(
                id = "ultima-posicion",
                source = fuente,
                radius = const(7.dp),
                color = const(colorTraza),
                strokeColor = const(colorBorde(oscuro)),
                strokeWidth = const(3.dp)
            )
        }
    }

    LaunchedEffect(ultimo?.tiempoMs, grabando) {
        if (grabando && ultimo != null) {
            estado.animateCamera(
                CameraUpdate(center = Position(longitude = ultimo.lon, latitude = ultimo.lat))
            )
        }
    }

    MaplibreMap(state = estado, modifier = modifier, interactions = InteraccionesMapa2D) {
        include(MapOverlay.AttributionOnly)
    }
}
