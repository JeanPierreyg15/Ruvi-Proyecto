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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
    hayPendientesDeOtraCuenta: Boolean,
    oscuro: Boolean,
    cuenta: String?,
    desconectado: Boolean,
    onReintentar: (String) -> Unit,
    onDescartar: (String) -> Unit,
    onRutaClick: (String) -> Unit,
    onVerLinea: (String) -> Unit,
    onGrabar: () -> Unit
) {
    var confirmarDescarte by remember(cuenta) { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        EncabezadoSecundario("Mis rutas")
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(Espacio.normal),
            verticalArrangement = Arrangement.spacedBy(Espacio.corto)
        ) {
            val pendientes = rutas.count { it.pendiente }
            if (pendientes > 0) {
                item {
                    val cantidad = if (pendientes == 1) "1 ruta pendiente" else "$pendientes rutas pendientes"
                    val mensaje = when {
                        cuenta == null -> "$cantidad. Inicia sesión para sincronizar."
                        desconectado -> "$cantidad. Sin conexión."
                        else -> "$cantidad de sincronizar."
                    }
                    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainer) {
                        Text(mensaje, Modifier.fillMaxWidth().padding(Espacio.corto))
                    }
                }
            }
            if (hayPendientesDeOtraCuenta) {
                item {
                    Text(
                        "Hay cambios pendientes de otra cuenta. Inicia sesión con esa cuenta para verlos.",
                        Modifier.fillMaxWidth().padding(Espacio.corto),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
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
            items(rutas, key = { it.traza.id }) { ruta ->
                val errorPropio = ruta.traza.estadoSync == "error" && cuenta != null && ruta.usuarioId == cuenta
                TarjetaAporte(
                    ruta, oscuro,
                    onReintentar = if (errorPropio && !ruta.errorPermanente) ({ onReintentar(ruta.traza.id) }) else null,
                    onDescartar = if (errorPropio && !ruta.borradoPendiente) ({ confirmarDescarte = ruta.traza.id }) else null,
                    onVerLinea = { onVerLinea(ruta.linea.id) },
                    onClick = { onRutaClick(ruta.traza.id) }
                )
            }
        }
    }
    rutas.firstOrNull { it.traza.id == confirmarDescarte && it.traza.estadoSync == "error" && !it.borradoPendiente }
        ?.let { ruta ->
            AlertDialog(
                onDismissRequest = { confirmarDescarte = null },
                title = { Text("¿Descartar esta ruta?") },
                text = {
                    Text(if (ruta.puedeEstarEnNube) {
                        "Se cancelará la subida. Si la ruta ya llegó a la nube, Ruvi la borrará al sincronizar."
                    } else {
                        "Se eliminará el recorrido guardado en este teléfono."
                    })
                },
                dismissButton = {
                    TextButton(onClick = { confirmarDescarte = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Cancelar")
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        confirmarDescarte = null
                        onDescartar(ruta.traza.id)
                    }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Descartar") }
                }
            )
        }
}

@Composable
private fun TarjetaAporte(
    ruta: RutaResumen,
    oscuro: Boolean,
    onReintentar: (() -> Unit)?,
    onDescartar: (() -> Unit)?,
    onVerLinea: () -> Unit,
    onClick: () -> Unit
) {
    val colores = MaterialTheme.colorScheme
    val (linea, traza) = ruta
    val tipo = TipoTransporte.desde(linea.tipo)
    OutlinedCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .descripcionAccion("Abrir detalle de ${nombreVisible(linea)}")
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
                        nombreVisible(linea),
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
                    Text(tipo?.etiqueta ?: linea.tipo, color = tipo?.color(oscuro) ?: colores.onSurface)
                    Text(tarifaVisible(linea.tarifa))
                    Text(formatoDistancia(traza.distanciaM))
                    traza.sentido?.let { Text(it.etiqueta) }
                }
                Text(fechaRuta(traza.grabadaEn, corta = true), color = colores.onSurfaceVariant)
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = colores.secondaryContainer,
                    contentColor = colores.onSecondaryContainer
                ) {
                    Text(
                        estadoVisible(ruta),
                        Modifier.padding(horizontal = Espacio.corto, vertical = Espacio.minimo),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                TextButton(onClick = onVerLinea, modifier = Modifier.heightIn(min = 48.dp)) { Text("Ver línea y votar") }
                if (onReintentar != null) {
                    TextButton(onClick = onReintentar, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Reintentar")
                    }
                }
                if (onDescartar != null) {
                    ruta.ultimoError?.let { Text(it, color = colores.error, style = MaterialTheme.typography.bodySmall) }
                    TextButton(onClick = onDescartar, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Descartar")
                    }
                }
            }
        }
    }
}
