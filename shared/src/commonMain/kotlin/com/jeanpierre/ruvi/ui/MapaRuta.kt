package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.domain.PuntoGps
import org.maplibre.compose.camera.CameraFit
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.interaction.MapInteractions
import org.maplibre.compose.layers.LineLayer
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.compose.util.DpPadding
import org.maplibre.spatialk.geojson.LineString
import org.maplibre.spatialk.geojson.Position

@Composable
fun MapaRuta(
    puntos: List<PuntoGps>,
    oscuro: Boolean,
    modifier: Modifier = Modifier,
    comparacion: List<PuntoGps> = emptyList()
) {
    val totales = remember(puntos, comparacion) { puntos + comparacion }
    val centro = remember(totales) {
        if (puntos.isEmpty()) {
            Position(longitude = -75.7286, latitude = -14.0678)
        } else {
            Position(
                longitude = (puntos.minOf { it.lon } + puntos.maxOf { it.lon }) / 2,
                latitude = (puntos.minOf { it.lat } + puntos.maxOf { it.lat }) / 2
            )
        }
    }

    val linea = remember(puntos) {
        LineString(puntos.map { Position(longitude = it.lon, latitude = it.lat) })
    }

    var tresD by remember { mutableStateOf(false) }
    val colorTraza = MaterialTheme.colorScheme.primary
    val colorComparacion = MaterialTheme.colorScheme.tertiary
    val estado = rememberMapState(
        baseStyle = estiloMapa(oscuro, tresD),
        initialCameraPosition = CameraPosition(center = centro, zoom = 14.0)
    ) {
        val fuente = rememberGeoJsonSource(GeoJsonData.Features(linea))
        LineLayer(
            id = "ruta-borde",
            source = fuente,
            color = const(colorBorde(oscuro && !tresD)),
            width = const(11.dp)
        )
        LineLayer(
            id = "ruta",
            source = fuente,
            color = const(colorTraza),
            width = const(6.dp)
        )
        if (comparacion.size >= 2) {
            val alternativa = remember(comparacion) {
                LineString(comparacion.map { Position(longitude = it.lon, latitude = it.lat) })
            }
            val secundaria = rememberGeoJsonSource(GeoJsonData.Features(alternativa))
            LineLayer(
                id = "comparacion",
                source = secundaria,
                color = const(colorComparacion),
                width = const(4.dp),
                dasharray = const(listOf<Number>(2.5, 1.5))
            )
        }
    }

    // A3 + A5: encaja la cámara a la ruta completa, en 2D (pitch 0) o 3D (pitch 50).
    LaunchedEffect(totales, tresD) {
        val caja = cajaDe(totales)
        if (caja != null) {
            estado.fitCameraToBounds(
                boundingBox = caja,
                fit = CameraFit(
                    pitch = if (tresD) 50.0 else 0.0,
                    fitPadding = DpPadding(left = 24.dp, top = 24.dp, right = 24.dp, bottom = 24.dp)
                )
            )
        }
    }

    Box(modifier = modifier) {
        MaplibreMap(
            state = estado,
            modifier = Modifier.fillMaxSize(),
            interactions = if (tresD) MapInteractions.Standard else InteraccionesMapa2D
        ) { CreditosMapa(oscuroPersonalizado = oscuro && !tresD) }
        Button(
            onClick = { tresD = !tresD },
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).heightIn(min = 48.dp)
                .semantics {
                    contentDescription = if (tresD) "Ver mapa en dos dimensiones" else "Ver mapa en tres dimensiones"
                }
        ) {
            Text(if (tresD) "2D" else "3D")
        }
    }
}
