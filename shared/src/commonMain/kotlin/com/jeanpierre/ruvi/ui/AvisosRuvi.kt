package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.ui.tema.Espacio

@Composable
internal expect fun sinConexion(): Boolean

@Composable
internal expect fun requiereAvisoDePermisos(): Boolean

@Composable
internal expect fun AjustarContrasteBarras(oscuro: Boolean)

@Composable
internal fun AvisoSinConexion(
    modifier: Modifier = Modifier,
    mensaje: String = "Sin conexión. Puedes grabar y guardar rutas."
) {
    val colores = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        color = colores.tertiaryContainer,
        contentColor = colores.onTertiaryContainer,
        shape = MaterialTheme.shapes.medium
    ) {
        Text(
            mensaje,
            Modifier.padding(horizontal = Espacio.normal, vertical = Espacio.corto),
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
internal fun BienvenidaGrabacion(onContinuar: () -> Unit, onCancelar: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text("Antes de grabar") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Espacio.corto)
            ) {
                Text("La ubicación precisa permite dibujar tu recorrido mientras viajas.")
                Text("Las notificaciones muestran que Ruvi está grabando y te permiten detenerla sin abrir la app.")
                Text("Puedes grabar sin conexión.")
            }
        },
        confirmButton = {
            Button(
                onClick = onContinuar,
                modifier = Modifier.heightIn(min = 48.dp).descripcionAccion("Continuar a los permisos de Android")
            ) {
                Text("Continuar")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onCancelar,
                modifier = Modifier.heightIn(min = 48.dp).descripcionAccion("Ahora no, volver a grabación")
            ) {
                Text("Ahora no")
            }
        }
    )
}
