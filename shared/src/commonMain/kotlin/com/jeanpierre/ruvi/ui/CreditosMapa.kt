package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.UiComposable
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.ui.tema.Espacio
import com.jeanpierre.ruvi.ui.tema.IconosRuvi
import org.maplibre.compose.overlay.LocalViewportInsets
import org.maplibre.compose.overlay.MaplibreLogo

@Composable
@UiComposable
internal fun CreditosMapa(oscuroPersonalizado: Boolean, juntoAlBoton: Boolean = false) {
    val insets = LocalViewportInsets.current
    val margen = if (juntoAlBoton) PaddingValues() else insets
    var abierto by remember { mutableStateOf(false) }
    val colores = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxSize().padding(margen).consumeWindowInsets(margen)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(Espacio.corto),
        contentAlignment = Alignment.BottomStart
    ) {
        Surface(
            onClick = { abierto = true },
            modifier = Modifier.heightIn(min = 48.dp).widthIn(max = 178.dp).semantics {
                contentDescription = "Créditos del mapa: MapLibre, OpenFreeMap, OpenMapTiles y OpenStreetMap"
            },
            shape = MaterialTheme.shapes.medium,
            color = colores.surface,
            contentColor = colores.onSurface,
            shadowElevation = 1.dp
        ) {
            Column(
                Modifier.padding(horizontal = Espacio.corto, vertical = Espacio.minimo),
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Espacio.minimo),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MaplibreLogo(Modifier.width(54.dp), contentDescription = null, onClick = null)
                    Text("OpenFreeMap", style = MaterialTheme.typography.labelSmall)
                }
                Text("© OpenMapTiles\n© OpenStreetMap", style = MaterialTheme.typography.labelSmall)
            }
        }
    }

    if (abierto) {
        val uri = LocalUriHandler.current
        AlertDialog(
            onDismissRequest = { abierto = false },
            title = { Text("Créditos del mapa") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    EnlaceCredito("OpenFreeMap", "https://openfreemap.org/", uri::openUri)
                    EnlaceCredito("© OpenMapTiles", "https://openmaptiles.org/", uri::openUri)
                    EnlaceCredito("© OpenStreetMap", "https://www.openstreetmap.org/copyright", uri::openUri)
                    EnlaceCredito("MapLibre", "https://maplibre.org/", uri::openUri)
                    if (oscuroPersonalizado) {
                        Text("Ruvi adapta los colores del diseño Dark Matter, derivado de CartoDB Basemaps.")
                        EnlaceCredito(
                            "Licencia del diseño original",
                            "https://github.com/openmaptiles/dark-matter-gl-style/blob/master/LICENSE.md",
                            uri::openUri
                        )
                    }
                }
            },
            confirmButton = {
                OutlinedButton(
                    onClick = { abierto = false },
                    modifier = Modifier.heightIn(min = 48.dp).descripcionAccion("Cerrar créditos del mapa")
                ) {
                    Text("Cerrar")
                }
            }
        )
    }
}

@Composable
private fun EnlaceCredito(nombre: String, url: String, abrir: (String) -> Unit) {
    FilaAjuste(nombre, IconosRuvi.Mapa, onClick = { runCatching { abrir(url) } })
}
