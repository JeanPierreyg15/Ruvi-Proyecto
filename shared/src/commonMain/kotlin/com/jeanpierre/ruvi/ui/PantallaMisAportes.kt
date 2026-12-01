package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.data.RutaResumen
import com.jeanpierre.ruvi.ui.tema.Espacio
import com.jeanpierre.ruvi.ui.tema.IconoTransporte
import com.jeanpierre.ruvi.ui.tema.TipoTransporte
import com.jeanpierre.ruvi.util.formatoDistancia

@Composable
fun PantallaMisAportes(
    rutas: List<RutaResumen>,
    oscuro: Boolean,
    onRutaClick: (String) -> Unit,
    onGrabar: () -> Unit
) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        EncabezadoSecundario("Mis rutas")
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(Espacio.normal),
            verticalArrangement = Arrangement.spacedBy(Espacio.corto)
        ) {
            if (rutas.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = MaterialTheme.shapes.large
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(Espacio.amplio),
                            verticalArrangement = Arrangement.spacedBy(Espacio.normal)
                        ) {
                            Text("Aún no tienes rutas", style = MaterialTheme.typography.headlineSmall)
                            Text("Tus recorridos guardados aparecerán aquí. Puedes grabar incluso sin internet.")
                            Button(
                                onClick = onGrabar,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                                    .descripcionAccion("Grabar mi primera ruta")
                            ) { Text("Grabar mi primera ruta") }
                        }
                    }
                }
            }
            items(rutas, key = { it.id }) { ruta ->
                TarjetaAporte(ruta, oscuro) { onRutaClick(ruta.id) }
            }
        }
    }
}

@Composable
private fun TarjetaAporte(ruta: RutaResumen, oscuro: Boolean, onClick: () -> Unit) {
    val colores = MaterialTheme.colorScheme
    val tipo = TipoTransporte.desde(ruta.tipo)
    OutlinedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .descripcionAccion("Abrir detalle de ${nombreVisible(ruta)}")
    ) {
        Row(
            Modifier.padding(Espacio.normal),
            horizontalArrangement = Arrangement.spacedBy(Espacio.normal)
        ) {
            if (tipo != null) {
                Surface(shape = MaterialTheme.shapes.medium, color = colores.surfaceContainer) {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        IconoTransporte(tipo, tipo.color(oscuro))
                    }
                }
            }
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Espacio.minimo)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Espacio.corto)
                ) {
                    Text(
                        nombreVisible(ruta),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        "›",
                        modifier = Modifier.clearAndSetSemantics {},
                        color = colores.primary,
                        style = MaterialTheme.typography.headlineSmall
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Espacio.corto)) {
                    Text(tipo?.etiqueta ?: ruta.tipo, color = tipo?.color(oscuro) ?: colores.onSurface)
                    Text(tarifaVisible(ruta.tarifa))
                    Text(formatoDistancia(ruta.distanciaM))
                }
                Text(fechaRuta(ruta.grabadaEn, corta = true), color = colores.onSurfaceVariant)
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = colores.secondaryContainer,
                    contentColor = colores.onSecondaryContainer
                ) {
                    Text(
                        estadoVisible(ruta.estadoSync),
                        Modifier.padding(horizontal = Espacio.corto, vertical = Espacio.minimo),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}
