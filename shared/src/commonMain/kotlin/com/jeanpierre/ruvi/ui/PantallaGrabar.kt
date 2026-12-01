package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.domain.Grabador
import com.jeanpierre.ruvi.domain.PuntoGps
import com.jeanpierre.ruvi.ui.tema.Espacio
import com.jeanpierre.ruvi.util.formatoDistancia
import kotlin.time.Clock
import kotlinx.coroutines.delay

@Composable
fun PantallaGrabar(
    grabador: Grabador,
    oscuro: Boolean,
    desconectado: Boolean,
    inicioGrabacionMs: Long?,
    onIniciar: () -> Unit,
    onDetener: () -> Unit,
    onVolver: () -> Unit
) {
    val grabando = grabador.grabando
    val puntos = grabador.puntos.toList()
    val distancia = remember(puntos) { formatoDistancia(grabador.distanciaM()) }
    val colores = MaterialTheme.colorScheme

    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        val textoGrande = LocalDensity.current.fontScale >= 1.5f
        val metricasEnColumna = textoGrande || maxWidth < 320.dp
        val contenidoDesplazable = maxHeight < 480.dp || metricasEnColumna
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = Espacio.normal),
            verticalArrangement = Arrangement.spacedBy(Espacio.corto)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Espacio.corto)
            ) {
                TextButton(onClick = onVolver, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("‹ Volver")
                }
                Text("Grabar ruta", style = MaterialTheme.typography.titleMedium)
            }

            Column(
                modifier = Modifier.weight(1f).then(
                    if (contenidoDesplazable) Modifier.verticalScroll(rememberScrollState()) else Modifier
                ),
                verticalArrangement = Arrangement.spacedBy(Espacio.corto)
            ) {
                if (desconectado) AvisoSinConexion()
                PanelGrabacion(grabando, inicioGrabacionMs, puntos.lastOrNull(), distancia, metricasEnColumna)

                val altoMapa = if (contenidoDesplazable) Modifier.height(240.dp) else Modifier.weight(1f)
                Box(Modifier.fillMaxWidth().then(altoMapa).clip(MaterialTheme.shapes.large)) {
                    if (motorMapaDisponible()) {
                        MapaGrabacion(
                            puntos, grabando, oscuro,
                            Modifier.fillMaxSize().semantics { contentDescription = "Mapa del recorrido en vivo" }
                        )
                    } else {
                        RutaCanvas(puntos, Modifier.fillMaxSize())
                    }
                }
            }

            Button(
                onClick = if (grabando) onDetener else onIniciar,
                modifier = Modifier.fillMaxWidth()
                    .padding(top = Espacio.corto, bottom = Espacio.normal)
                    .heightIn(min = 72.dp),
                colors = if (grabando) {
                    ButtonDefaults.buttonColors(containerColor = colores.error, contentColor = colores.onError)
                } else {
                    ButtonDefaults.buttonColors()
                },
                shape = MaterialTheme.shapes.large
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Espacio.corto),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val color = LocalContentColor.current
                    Canvas(Modifier.size(16.dp)) {
                        if (grabando) drawRect(color) else drawCircle(color)
                    }
                    Text(
                        if (grabando) "Detener grabación" else "Iniciar grabación",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun PanelGrabacion(
    grabando: Boolean,
    inicioMs: Long?,
    ultimoPunto: PuntoGps?,
    distancia: String,
    metricasEnColumna: Boolean
) {
    val ahoraMs by produceState(Clock.System.now().toEpochMilliseconds(), grabando, inicioMs) {
        if (grabando) {
            while (true) {
                value = Clock.System.now().toEpochMilliseconds()
                delay(1000)
            }
        }
    }
    val segundos = if (grabando && inicioMs != null) {
        ((ahoraMs - inicioMs) / 1000).coerceAtLeast(0)
    } else {
        0L
    }
    val precision = ultimoPunto?.precisionM
    // El último punto puede llegar justo después de la actualización del cronómetro.
    val senalReciente = ultimoPunto != null && ahoraMs - ultimoPunto.tiempoMs in -1_000L..12_000L
    val colores = MaterialTheme.colorScheme
    val (estadoGps, colorGps) = when {
        !grabando -> "GPS en espera" to colores.onSurfaceVariant
        !senalReciente || precision == null -> "GPS sin señal" to colores.error
        precision <= 15f -> "GPS: señal buena" to colores.primary
        else -> "GPS: señal regular" to colores.tertiary
    }

    Surface(shape = MaterialTheme.shapes.large, color = colores.surfaceContainer) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(Espacio.normal),
            verticalArrangement = Arrangement.spacedBy(Espacio.corto)
        ) {
            if (metricasEnColumna) {
                MetricaGrabacion("Tiempo", formatoCronometro(segundos))
                MetricaGrabacion("Distancia", distancia)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(Espacio.normal)) {
                    MetricaGrabacion("Tiempo", formatoCronometro(segundos), Modifier.weight(1f))
                    MetricaGrabacion("Distancia", distancia, Modifier.weight(1f))
                }
            }
            Row(
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                horizontalArrangement = Arrangement.spacedBy(Espacio.corto),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Canvas(Modifier.size(8.dp)) { drawCircle(colorGps) }
                Text(estadoGps, color = colorGps, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun MetricaGrabacion(etiqueta: String, valor: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(etiqueta, style = MaterialTheme.typography.bodyMedium)
        Text(valor, style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"))
    }
}

private fun formatoCronometro(segundos: Long): String =
    "${(segundos / 60).toString().padStart(2, '0')}:${(segundos % 60).toString().padStart(2, '0')}"
