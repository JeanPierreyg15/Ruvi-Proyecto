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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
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
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.data.RutaResumen
import com.jeanpierre.ruvi.ui.tema.Espacio
import com.jeanpierre.ruvi.ui.tema.IconoTransporte
import com.jeanpierre.ruvi.ui.tema.IconosRuvi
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
            verticalArrangement = Arrangement.spacedBy(Espacio.normal)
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
                    BannerRuvi(mensaje, IconosRuvi.Actualizar)
                }
            }
            if (hayPendientesDeOtraCuenta) {
                item {
                    BannerRuvi(
                        "Hay cambios pendientes de otra cuenta. Inicia sesión con esa cuenta para verlos.",
                        IconosRuvi.Informacion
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
                            Modifier.fillMaxWidth().padding(Espacio.normal),
                            verticalArrangement = Arrangement.spacedBy(Espacio.normal)
                        ) {
                            Icon(IconosRuvi.Ruta, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
                            Text("Aún no tienes rutas", style = MaterialTheme.typography.headlineSmall)
                            Text("Tus recorridos guardados aparecerán aquí. Puedes grabar incluso sin internet.")
                            Button(
                                onClick = onGrabar,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                                    .descripcionAccion("Grabar mi primera ruta")
                            ) { EtiquetaAccion(IconosRuvi.Grabar, "Grabar mi primera ruta") }
                        }
                    }
                }
            }
            items(rutas, key = { it.traza.id }) { ruta ->
                val errorPropio = ruta.traza.estadoSync == "error" && cuenta != null && ruta.usuarioId == cuenta
                TarjetaAporte(
                    ruta, oscuro, desconectado,
                    onReintentar = if (errorPropio && !ruta.errorPermanente && !ruta.esperaCupo) {
                        { onReintentar(ruta.traza.id) }
                    } else null,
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
                    OutlinedButton(onClick = { confirmarDescarte = null }, modifier = Modifier.heightIn(min = 48.dp)) {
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
    desconectado: Boolean,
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
            .descripcionAccion("Abrir detalle de ${nombreVisible(linea)}"),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            Modifier.fillMaxWidth().padding(Espacio.normal),
            verticalArrangement = Arrangement.spacedBy(Espacio.corto)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Espacio.corto)
            ) {
                Surface(shape = MaterialTheme.shapes.medium, color = colores.surfaceContainer) {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        if (tipo != null) IconoTransporte(tipo, tipo.color(oscuro))
                        else Icon(IconosRuvi.Ruta, null, tint = colores.primary)
                    }
                }
                Text(nombreVisible(linea), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Icon(IconosRuvi.Chevron, null, tint = colores.primary)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Espacio.corto)) {
                val metadatos = listOf(
                    tipo?.etiqueta ?: linea.tipo, tarifaVisible(linea.tarifa), formatoDistancia(traza.distanciaM),
                    fechaRuta(traza.grabadaEn, corta = true)
                ) + listOfNotNull(traza.sentido?.etiqueta)
                metadatos.forEach { texto ->
                    Text(texto, color = colores.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
            Surface(
                shape = MaterialTheme.shapes.small,
                color = if (traza.estadoSync == "sincronizado") colores.primaryContainer else colores.secondaryContainer,
                contentColor = if (traza.estadoSync == "sincronizado") colores.onPrimaryContainer else colores.onSecondaryContainer
            ) {
                Text(
                    estadoVisible(ruta, desconectado), Modifier.padding(horizontal = Espacio.corto, vertical = Espacio.minimo),
                    style = MaterialTheme.typography.labelMedium
                )
            }
            AccionTonal("Ver línea y votar", IconosRuvi.Vigente, onVerLinea)
            if (traza.estadoSync == "error") {
                ruta.ultimoError?.let { Text(it, color = colores.error, style = MaterialTheme.typography.bodySmall) }
            }
            if (onReintentar != null) AccionTonal("Reintentar", IconosRuvi.Actualizar, onReintentar)
            if (onDescartar != null) {
                OutlinedButton(onClick = onDescartar, modifier = Modifier.heightIn(min = 48.dp)) {
                    EtiquetaAccion(IconosRuvi.Eliminar, "Descartar")
                }
            }
        }
    }
}
