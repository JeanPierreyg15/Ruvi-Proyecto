package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.data.RutaResumen
import com.jeanpierre.ruvi.util.formatoDistancia
import com.jeanpierre.ruvi.util.formatoSoles

@Composable
fun PantallaMisAportes(
    rutas: List<RutaResumen>,
    onRutaClick: (String) -> Unit,
    onVolver: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TextButton(onClick = onVolver) { Text("← Volver") }
        Text("Mis aportes (${rutas.size})", style = MaterialTheme.typography.titleLarge)

        if (rutas.isEmpty()) {
            Text("Aún no has guardado rutas.")
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(rutas, key = { it.id }) { r ->
                Column(Modifier.fillMaxWidth().clickable { onRutaClick(r.id) }) {
                    Text(r.nombre, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${r.tipo.replaceFirstChar { it.uppercase() }} · " +
                                "${formatoSoles(r.tarifa)} · ${formatoDistancia(r.distanciaM)} · ${r.estadoSync}"
                    )
                }
            }
        }
    }
}
