package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.data.RutaResumen
import com.jeanpierre.ruvi.domain.PuntoGps
import com.jeanpierre.ruvi.util.formatoDistancia
import com.jeanpierre.ruvi.util.formatoDuracion
import com.jeanpierre.ruvi.util.formatoSoles

@Composable
fun DetalleRuta(
    ruta: RutaResumen,
    puntos: List<PuntoGps>,
    oscuro: Boolean,
    onVolver: () -> Unit,
    onEliminar: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TextButton(onClick = onVolver) { Text("← Volver") }
        Text(ruta.nombre, style = MaterialTheme.typography.headlineSmall)
        Text("${ruta.tipo.replaceFirstChar { it.uppercase() }} · ${formatoSoles(ruta.tarifa)}")
        Text(
            "${formatoDistancia(ruta.distanciaM)} · ${formatoDuracion(ruta.duracionS)} · " +
                    "${puntos.size} puntos"
        )
        Text("Estado: ${ruta.estadoSync}")

        if (puntos.size >= 2) {
            if (motorMapaDisponible()) {
                MapaRuta(puntos, oscuro, Modifier.fillMaxWidth().height(380.dp))
            } else {
                RutaCanvas(puntos, Modifier.fillMaxWidth().height(380.dp))
            }
        }

        Row { TextButton(onClick = onEliminar) { Text("Eliminar ruta") } }
    }
}
