package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jeanpierre.ruvi.domain.PuntoGps
import com.jeanpierre.ruvi.domain.RecuadroMapa
import com.jeanpierre.ruvi.domain.ZonaMapa
import com.jeanpierre.ruvi.domain.zonasVisibles
import org.maplibre.compose.camera.CameraFit
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.format
import org.maplibre.compose.expressions.dsl.span
import org.maplibre.compose.expressions.value.SymbolPlacement
import org.maplibre.compose.interaction.ClickResult
import org.maplibre.compose.layers.LineLayer
import org.maplibre.compose.layers.SymbolLayer
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.compose.util.DpPadding
import org.maplibre.spatialk.geojson.LineString
import org.maplibre.spatialk.geojson.Position

data class RutaMapa(
    val id: String,
    val nombre: String,
    val tipo: String,
    val puntos: List<PuntoGps>
)

/** Mapa principal: dibuja todas las rutas y permite tocar una para abrirla. */
@Composable
fun MapaRutas(
    rutas: List<RutaMapa>,
    oscuro: Boolean,
    modifier: Modifier = Modifier,
    insets: PaddingValues = PaddingValues(0.dp),
    onZonasVisibles: (List<ZonaMapa>) -> Unit,
    onRutaClick: (String) -> Unit
) {
    val conLinea = rutas.filter { it.puntos.size >= 2 }
    val todosLosPuntos = conLinea.flatMap { it.puntos }

    val centro = remember(todosLosPuntos) {
        if (todosLosPuntos.isEmpty()) {
            Position(longitude = -75.7286, latitude = -14.0678)
        } else {
            Position(
                longitude = (todosLosPuntos.minOf { it.lon } + todosLosPuntos.maxOf { it.lon }) / 2,
                latitude = (todosLosPuntos.minOf { it.lat } + todosLosPuntos.maxOf { it.lat }) / 2
            )
        }
    }

    val colorEtiqueta = MaterialTheme.colorScheme.onSurface
    val bordeEtiqueta = MaterialTheme.colorScheme.surface
    val estado = rememberMapState(
        baseStyle = estiloMapa(oscuro),
        initialCameraPosition = CameraPosition(center = centro, zoom = 12.0)
    ) {
        conLinea.forEach { ruta ->
            key(ruta.id) {
                val linea = remember(ruta.puntos) {
                    LineString(ruta.puntos.map { Position(longitude = it.lon, latitude = it.lat) })
                }
                val fuente = rememberGeoJsonSource(GeoJsonData.Features(linea))
                LineLayer(
                    id = "borde-${ruta.id}",
                    source = fuente,
                    color = const(colorBorde(oscuro)),
                    width = const(10.dp)
                )
                LineLayer(
                    id = "ruta-${ruta.id}",
                    source = fuente,
                    color = const(colorTipo(ruta.tipo, oscuro)),
                    width = const(6.dp),
                    hitPadding = 14.dp,
                    onClick = {
                        onRutaClick(ruta.id)
                        ClickResult.Consume
                    }
                )
                SymbolLayer(
                    id = "nombre-${ruta.id}",
                    source = fuente,
                    placement = const(SymbolPlacement.LineCenter),
                    textField = format(span(const(ruta.nombre))),
                    textFont = const(listOf("Noto Sans Regular")),
                    textSize = const(14.sp),
                    textColor = const(colorEtiqueta),
                    textHaloColor = const(bordeEtiqueta),
                    textHaloWidth = const(2.dp),
                    hitPadding = 8.dp,
                    onClick = {
                        onRutaClick(ruta.id)
                        ClickResult.Consume
                    }
                )
            }
        }
    }

    val publicarZonas = rememberUpdatedState(onZonasVisibles)
    LaunchedEffect(estado) {
        snapshotFlow {
            val viewport = estado.viewport
            if (viewport == null || estado.isCameraMoving) emptyList() else {
                val caja = viewport.visibleBounds
                zonasVisibles(RecuadroMapa(caja.west, caja.south, caja.east, caja.north), viewport.cameraPosition.zoom)
            }
        }.collect { publicarZonas.value(it) }
    }

    LaunchedEffect(todosLosPuntos, insets) {
        val caja = cajaDe(todosLosPuntos)
        if (caja != null) {
            estado.fitCameraToBounds(
                boundingBox = caja,
                fit = CameraFit(
                    fitPadding = DpPadding(left = 24.dp, top = 24.dp, right = 24.dp, bottom = 24.dp)
                )
            )
        }
    }

    MaplibreMap(
        state = estado,
        modifier = modifier,
        viewportInsets = insets,
        interactions = InteraccionesMapa2D
    ) {
        CreditosMapa(oscuroPersonalizado = oscuro)
    }
}
