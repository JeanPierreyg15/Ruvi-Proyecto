package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.domain.Tema

@Composable
fun PantallaAjustes(
    tema: Tema,
    onCambiarTema: (Tema) -> Unit,
    onAbrirAjustesBateria: () -> Unit,
    onVolver: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TextButton(onClick = onVolver) { Text("← Volver") }
        Text("Ajustes", style = MaterialTheme.typography.headlineSmall)

        Text("Tema", style = MaterialTheme.typography.titleMedium)
        Tema.entries.forEach { opcion ->
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onCambiarTema(opcion) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = tema == opcion, onClick = { onCambiarTema(opcion) })
                Text(opcion.etiqueta)
            }
        }

        Spacer(Modifier.height(16.dp))

        Text("Batería", style = MaterialTheme.typography.titleMedium)
        Text(
            "Si tu teléfono es Xiaomi, Huawei u Oppo, puede cerrar la grabación en segundo plano. " +
                    "Excluye Ruvi de la optimización de batería para que la grabación no se corte."
        )
        Button(onClick = onAbrirAjustesBateria) { Text("Abrir ajustes de batería") }
    }
}
