package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.data.RutaResumen
import com.jeanpierre.ruvi.domain.PuntoGps

private val TIPOS = listOf("micro", "combi", "colectivo")

@Composable
fun PantallaPrincipal(
    rutas: List<RutaResumen>,
    oscuro: Boolean,
    cargarPuntos: (String) -> List<PuntoGps>,
    onRutaClick: (String) -> Unit,
    onGrabar: () -> Unit,
    onAportes: () -> Unit,
    onAjustes: () -> Unit
) {
    var filtros by remember { mutableStateOf(TIPOS.toSet()) }

    val visibles = remember(rutas, filtros) {
        rutas
            .filter { it.tipo.lowercase() in filtros }
            .map { RutaMapa(it.id, it.nombre, it.tipo, cargarPuntos(it.id)) }
    }

    Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
        Text(
            "Ruvi",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TIPOS.forEach { tipo ->
                FilterChip(
                    selected = tipo in filtros,
                    onClick = {
                        filtros = if (tipo in filtros) filtros - tipo else filtros + tipo
                    },
                    label = { Text(tipo.replaceFirstChar { it.uppercase() }) }
                )
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp)) {
            if (motorMapaDisponible()) {
                MapaRutas(visibles, oscuro, Modifier.fillMaxSize(), onRutaClick)
            } else {
                RutaCanvas(
                    puntos = visibles.firstOrNull()?.puntos ?: emptyList(),
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(onClick = onGrabar, modifier = Modifier.weight(1f)) { Text("Grabar") }
            OutlinedButton(onClick = onAportes, modifier = Modifier.weight(1f)) { Text("Mis aportes") }
            OutlinedButton(onClick = onAjustes, modifier = Modifier.weight(1f)) { Text("Ajustes") }
        }
    }
}
