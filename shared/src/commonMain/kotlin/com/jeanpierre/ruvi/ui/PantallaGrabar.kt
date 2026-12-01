package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.domain.Grabador
import com.jeanpierre.ruvi.util.formatoDistancia

@Composable
fun PantallaGrabar(
    grabador: Grabador,
    oscuro: Boolean,
    onIniciar: () -> Unit,
    onDetener: () -> Unit,
    onVolver: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TextButton(onClick = onVolver) { Text("← Volver") }
        Text("Grabar ruta", style = MaterialTheme.typography.headlineSmall)

        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            val puntos = grabador.puntos.toList()
            if (motorMapaDisponible()) {
                MapaGrabacion(puntos, grabador.grabando, oscuro, Modifier.fillMaxSize())
            } else {
                RutaCanvas(puntos, Modifier.fillMaxSize())
            }
        }

        Text("Puntos: ${grabador.puntos.size} · Distancia: ${formatoDistancia(grabador.distanciaM())}")

        Button(onClick = { if (grabador.grabando) onDetener() else onIniciar() }) {
            Text(if (grabador.grabando) "Detener" else "Iniciar grabación")
        }
    }
}
