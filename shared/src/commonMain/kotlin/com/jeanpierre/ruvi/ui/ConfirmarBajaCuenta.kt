package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.ui.tema.Espacio

@Composable
internal fun ConfirmarBajaCuenta(
    correo: String,
    desconectado: Boolean,
    eliminando: Boolean,
    error: String?,
    onCancelar: () -> Unit,
    onConfirmar: (String) -> Unit
) {
    var contrasena by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { if (!eliminando) onCancelar() },
        title = { Text("¿Eliminar tu cuenta?") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Espacio.corto)
            ) {
                Text(correo)
                Text(
                    "Se eliminarán tu cuenta, recorridos, fotos, votos y solicitudes. También se borrarán " +
                        "los aportes de esta cuenta que quedaron sin enviar en este teléfono. Esta acción es permanente."
                )
                if (desconectado) Text("Conéctate a internet para confirmar la eliminación.")
                OutlinedTextField(
                    value = contrasena,
                    onValueChange = { contrasena = it },
                    label = { Text("Contraseña de tu cuenta") },
                    enabled = !eliminando,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = PasswordVisualTransformation()
                )
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onCancelar, enabled = !eliminando, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancelar")
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val confirmacion = contrasena
                    contrasena = ""
                    onConfirmar(confirmacion)
                },
                enabled = !eliminando && !desconectado && contrasena.isNotEmpty(),
                modifier = Modifier.heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError)
            ) { Text(if (eliminando) "Eliminando…" else "Eliminar cuenta") }
        }
    )
}
