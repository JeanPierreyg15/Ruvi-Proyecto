package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.data.RutaResumen
import com.jeanpierre.ruvi.domain.PuntoGps
import com.jeanpierre.ruvi.ui.tema.Espacio
import com.jeanpierre.ruvi.ui.tema.IconoTransporte
import com.jeanpierre.ruvi.ui.tema.TipoTransporte
import com.jeanpierre.ruvi.util.formatoDistancia
import com.jeanpierre.ruvi.util.formatoDuracion

@Composable
fun DetalleRuta(
    ruta: RutaResumen,
    puntos: List<PuntoGps>,
    oscuro: Boolean,
    puedeEliminar: Boolean,
    puedeSubir: Boolean,
    onSolicitarAccion: (MotivoAcceso) -> Unit,
    onVolver: () -> Unit,
    onVerLinea: () -> Unit,
    onEliminar: () -> Unit
) {
    val (linea, traza) = ruta
    var confirmaEliminar by rememberSaveable(traza.id) { mutableStateOf(false) }
    val colores = MaterialTheme.colorScheme
    val tipo = TipoTransporte.desde(linea.tipo)
    val nombre = nombreVisible(linea)
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Box(Modifier.padding(horizontal = Espacio.corto)) {
            EncabezadoSecundario("Detalle de ruta", onVolver)
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                .padding(Espacio.normal),
            verticalArrangement = Arrangement.spacedBy(Espacio.normal)
        ) {
            Text(nombre, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            TextButton(onClick = onVerLinea, modifier = Modifier.heightIn(min = 48.dp)) { Text("Ver fotos de la línea") }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Espacio.corto),
                verticalArrangement = Arrangement.spacedBy(Espacio.minimo)
            ) {
                EtiquetaDetalle {
                    if (tipo != null) IconoTransporte(tipo, tipo.color(oscuro))
                    Text(tipo?.etiqueta ?: linea.tipo)
                }
                EtiquetaDetalle { Text(tarifaVisible(linea.tarifa)) }
                traza.sentido?.let { sentido -> EtiquetaDetalle { Text(sentido.etiqueta) } }
            }
            Surface(shape = MaterialTheme.shapes.large, color = colores.surfaceContainer) {
                Row(
                    Modifier.fillMaxWidth().padding(Espacio.normal),
                    horizontalArrangement = Arrangement.spacedBy(Espacio.normal)
                ) {
                    EstadisticaDetalle("Distancia", formatoDistancia(traza.distanciaM), Modifier.weight(1f))
                    EstadisticaDetalle("Duración", formatoDuracion(traza.duracionS), Modifier.weight(1f))
                }
            }
            if (puntos.size >= 2) {
                val marcoMapa = Modifier.fillMaxWidth().height(340.dp).clip(MaterialTheme.shapes.large)
                if (motorMapaDisponible()) MapaRuta(puntos, oscuro, marcoMapa)
                else RutaCanvas(puntos, marcoMapa)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Espacio.corto)) {
                Text(fechaRuta(traza.grabadaEn), color = colores.onSurfaceVariant)
                Text(estadoVisible(ruta), color = colores.onSurfaceVariant)
            }
            if (traza.estadoSync == "error") {
                ruta.ultimoError?.let { Text(it, color = colores.error) }
            }
            if (!ruta.borradoPendiente) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Espacio.corto)) {
                    if (puedeSubir) {
                        Button(
                            onClick = { onSolicitarAccion(MotivoAcceso.SUBIR) },
                            modifier = Modifier.heightIn(min = 48.dp).descripcionAccion("Subir ruta")
                        ) { Text("Subir ruta") }
                    }
                    OutlinedButton(
                        onClick = { onSolicitarAccion(MotivoAcceso.VOTAR) },
                        modifier = Modifier.heightIn(min = 48.dp).descripcionAccion("Votar vigencia")
                    ) { Text("Votar vigencia") }
                }
            }
            if (puedeEliminar) {
                OutlinedButton(
                    onClick = { confirmaEliminar = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .descripcionAccion("Eliminar recorrido de $nombre"),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colores.error)
                ) { Text("Eliminar recorrido") }
            } else if (ruta.usuarioId != null && !ruta.borradoPendiente) {
                Text("Para eliminar este recorrido, entra con la cuenta que lo subió.", color = colores.onSurfaceVariant)
            }
        }
    }

    if (confirmaEliminar && puedeEliminar) {
        AlertDialog(
            onDismissRequest = { confirmaEliminar = false },
            title = { Text("¿Eliminar este recorrido?") },
            text = {
                Text(
                    if (!ruta.puedeEstarEnNube) "Se borrará el recorrido de «$nombre» de este teléfono. La línea seguirá disponible."
                    else "Se borrará el recorrido de «$nombre» de este teléfono y de la nube. Si no hay conexión, el borrado quedará pendiente. La línea seguirá disponible."
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmaEliminar = false },
                    modifier = Modifier.heightIn(min = 48.dp).descripcionAccion("Cancelar borrado")
                ) { Text("Cancelar") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmaEliminar = false
                        onEliminar()
                    },
                    modifier = Modifier.heightIn(min = 48.dp).descripcionAccion("Confirmar borrado de $nombre"),
                    colors = ButtonDefaults.buttonColors(containerColor = colores.error, contentColor = colores.onError)
                ) { Text("Eliminar") }
            }
        )
    }
}

@Composable
private fun EtiquetaDetalle(contenido: @Composable () -> Unit) {
    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.padding(horizontal = Espacio.corto, vertical = Espacio.minimo),
            horizontalArrangement = Arrangement.spacedBy(Espacio.minimo),
            verticalAlignment = Alignment.CenterVertically
        ) { contenido() }
    }
}

@Composable
private fun EstadisticaDetalle(etiqueta: String, valor: String, modifier: Modifier) {
    Column(modifier) {
        Text(etiqueta, style = MaterialTheme.typography.bodyMedium)
        Text(valor, style = MaterialTheme.typography.titleMedium)
    }
}
