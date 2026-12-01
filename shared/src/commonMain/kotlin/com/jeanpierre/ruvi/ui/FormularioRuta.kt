package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.domain.Ruta
import com.jeanpierre.ruvi.util.formatoDistancia

private val tipos = listOf("micro", "combi", "colectivo")

@Composable
fun FormularioRuta(
    ruta: Ruta,
    onGuardar: (nombre: String, tipo: String, tarifa: Double) -> Unit,
    onDescartar: () -> Unit
) {
    var nombre by remember { mutableStateOf("") }
    var tipo by remember { mutableStateOf("combi") }
    var tarifa by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = {}, // evita cerrarlo por accidente y perder la ruta
        title = { Text("Guardar ruta") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${formatoDistancia(ruta.distanciaM)} · ${ruta.puntos.size} puntos")
                OutlinedTextField(
                    value = nombre,
                    onValueChange = { nombre = it },
                    label = { Text("Nombre de la línea") },
                    singleLine = true
                )
                Text("Tipo")
                tipos.forEach { t ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { tipo = t },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = tipo == t, onClick = { tipo = t })
                        Text(t.replaceFirstChar { it.uppercase() })
                    }
                }
                OutlinedTextField(
                    value = tarifa,
                    onValueChange = { tarifa = it },
                    label = { Text("Tarifa (S/)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = nombre.isNotBlank(),
                onClick = {
                    onGuardar(
                        nombre.trim(),
                        tipo,
                        tarifa.replace(',', '.').toDoubleOrNull() ?: 0.0
                    )
                }
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDescartar) { Text("Descartar") } }
    )
}

