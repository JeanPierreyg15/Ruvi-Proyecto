package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.data.ModeracionRepository
import com.jeanpierre.ruvi.ui.tema.Espacio

@Composable
internal fun PantallaSolicitudes(cuenta: String?, moderacion: ModeracionRepository, onVolver: () -> Unit) {
    val consulta = remember(cuenta, moderacion) { cuenta?.let(moderacion::observarSolicitudes) }
    val solicitudes = consulta?.collectAsState(emptyList())?.value.orEmpty()
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        EncabezadoSecundario("Mis solicitudes", onVolver)
        LazyColumn(contentPadding = PaddingValues(Espacio.normal), verticalArrangement = Arrangement.spacedBy(Espacio.corto)) {
            if (solicitudes.isEmpty()) item { Text("Aquí aparecerán los reportes y propuestas que envíes desde este teléfono.") }
            items(solicitudes, key = { it.id }) { solicitud ->
                OutlinedCard {
                    Column(Modifier.padding(Espacio.normal), verticalArrangement = Arrangement.spacedBy(Espacio.minimo)) {
                        Text(solicitud.titulo, style = MaterialTheme.typography.titleMedium)
                        Text(when (solicitud.estado) {
                            "pendiente" -> "Pendiente de envío"
                            "subiendo" -> "Enviando…"
                            "enviada" -> "Recibida para revisión"
                            else -> solicitud.mensaje ?: "No se pudo enviar."
                        })
                        if (solicitud.estado == "error" && !solicitud.permanente && cuenta != null) {
                            TextButton(onClick = { moderacion.reintentar(cuenta, solicitud.id) },
                                modifier = Modifier.heightIn(min = 48.dp)) { Text("Reintentar envío") }
                        }
                    }
                }
            }
        }
    }
}
