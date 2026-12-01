package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.domain.Tema
import com.jeanpierre.ruvi.ui.tema.Espacio

@Composable
fun PantallaAjustes(
    tema: Tema,
    onCambiarTema: (Tema) -> Unit,
    onAbrirAjustesBateria: () -> Unit,
    onVolver: () -> Unit
) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Box(Modifier.padding(horizontal = Espacio.corto)) {
            EncabezadoSecundario("Ajustes", onVolver)
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                .padding(Espacio.normal),
            verticalArrangement = Arrangement.spacedBy(Espacio.normal)
        ) {
            SeccionAjustes("Apariencia") {
                Text("Elige cómo se ven Ruvi y sus mapas.")
                Column(Modifier.selectableGroup()) {
                    Tema.entries.forEach { opcion ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 52.dp)
                                .selectable(
                                    selected = tema == opcion,
                                    onClick = { onCambiarTema(opcion) },
                                    role = Role.RadioButton
                                ),
                            horizontalArrangement = Arrangement.spacedBy(Espacio.corto),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = tema == opcion, onClick = null)
                            Text(opcion.etiqueta)
                        }
                    }
                }
            }
            SeccionAjustes("Batería") {
                Text(
                    "Si tu teléfono interrumpe la grabación con la pantalla apagada, " +
                        "excluye Ruvi de la optimización de batería."
                )
                Button(
                    onClick = onAbrirAjustesBateria,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) { Text("Abrir ajustes de batería") }
            }
        }
    }
}

@Composable
private fun SeccionAjustes(titulo: String, contenido: @Composable ColumnScope.() -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Column(
            Modifier.padding(Espacio.normal),
            verticalArrangement = Arrangement.spacedBy(Espacio.corto)
        ) {
            Text(
                titulo,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium
            )
            contenido()
        }
    }
}
