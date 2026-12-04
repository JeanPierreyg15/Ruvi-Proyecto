package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.domain.EstadoSesion
import com.jeanpierre.ruvi.domain.MapaSinConexion
import com.jeanpierre.ruvi.domain.ResultadoAuth
import com.jeanpierre.ruvi.domain.Tema
import com.jeanpierre.ruvi.ui.tema.Espacio
import kotlinx.coroutines.launch

@Composable
fun PantallaAjustes(
    tema: Tema,
    sesion: EstadoSesion,
    hayRutasSinSubir: Boolean,
    onIniciarSesion: () -> Unit,
    onCerrarSesion: suspend () -> ResultadoAuth,
    onEliminarCuenta: (() -> Unit)?,
    onSolicitudes: (() -> Unit)?,
    onRevision: (() -> Unit)?,
    onCambiarTema: (Tema) -> Unit,
    onAbrirAjustesBateria: () -> Unit,
    mapaSinConexion: MapaSinConexion? = null
) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        EncabezadoSecundario("Ajustes")
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                .padding(Espacio.normal),
            verticalArrangement = Arrangement.spacedBy(Espacio.normal)
        ) {
            SeccionCuenta(sesion, hayRutasSinSubir, onIniciarSesion, onCerrarSesion, onEliminarCuenta, onSolicitudes)
            SeccionAjustes("Privacidad y términos") { EnlacesLegales() }
            if (onRevision != null) {
                SeccionAjustes("Moderación") {
                    TextButton(onClick = onRevision, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Revisar pendientes")
                    }
                }
            }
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
                                ).descripcionAccion("Tema ${opcion.etiqueta}"),
                            horizontalArrangement = Arrangement.spacedBy(Espacio.corto),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = tema == opcion, onClick = null)
                            Text(opcion.etiqueta)
                        }
                    }
                }
            }
            if (mapaSinConexion != null) {
                SeccionAjustes("Mapa sin conexión") { ControlesMapaSinConexion(mapaSinConexion) }
            }
            SeccionAjustes("Batería") {
                Text(
                    "Si tu teléfono interrumpe la grabación con la pantalla apagada, " +
                        "excluye Ruvi de la optimización de batería."
                )
                Button(
                    onClick = onAbrirAjustesBateria,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .descripcionAccion("Abrir ajustes de batería del teléfono")
                ) { Text("Abrir ajustes de batería") }
            }
        }
    }
}

@Composable
private fun SeccionCuenta(
    sesion: EstadoSesion,
    hayRutasSinSubir: Boolean,
    onIniciarSesion: () -> Unit,
    onCerrarSesion: suspend () -> ResultadoAuth,
    onEliminarCuenta: (() -> Unit)?,
    onSolicitudes: (() -> Unit)?
) {
    val alcance = rememberCoroutineScope()
    var cerrando by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmarCierre by remember(sesion) { mutableStateOf(false) }
    fun cerrar() {
        if (cerrando) return
        confirmarCierre = false
        cerrando = true
        error = null
        alcance.launch {
            try {
                val resultado = onCerrarSesion()
                error = (resultado as? ResultadoAuth.Error)?.mensaje
            } finally {
                cerrando = false
            }
        }
    }
    SeccionAjustes("Cuenta") {
        when (sesion) {
            EstadoSesion.Cargando -> Text("Comprobando la sesión…")
            EstadoSesion.Invitado -> {
                Text("Usas Ruvi sin cuenta. Tus rutas se guardan en este teléfono.")
                Button(onClick = onIniciarSesion, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Iniciar sesión")
                }
            }
            EstadoSesion.NoConfigurada -> Text("El acceso a la cuenta no está configurado en esta instalación.")
            is EstadoSesion.NoVerificada -> Text("No se pudo verificar la sesión. Revisa tu conexión.")
            is EstadoSesion.Autenticada -> Text(sesion.correo ?: "Sesión iniciada")
        }
        if (sesion is EstadoSesion.Autenticada || sesion is EstadoSesion.NoVerificada) {
            if (onSolicitudes != null) {
                TextButton(onClick = onSolicitudes, modifier = Modifier.heightIn(min = 48.dp)) { Text("Mis solicitudes") }
            }
            val etiqueta = if (cerrando) "Cerrando sesión…" else "Cerrar sesión"
            Button(
                onClick = {
                    if (hayRutasSinSubir) confirmarCierre = true else cerrar()
                },
                enabled = !cerrando,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).descripcionAccion(etiqueta)
            ) { Text(etiqueta) }
            if (onEliminarCuenta != null) {
                TextButton(
                    onClick = onEliminarCuenta,
                    enabled = !cerrando,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) { Text("Eliminar cuenta", color = MaterialTheme.colorScheme.error) }
            }
        }
        error?.let {
            Text(
                it, color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
    }
    if (confirmarCierre) {
        AlertDialog(
            onDismissRequest = { confirmarCierre = false },
            title = { Text("¿Cerrar sesión?") },
            text = { Text("Tus rutas sin subir quedarán guardadas en este teléfono hasta que vuelvas a iniciar sesión con esta cuenta.") },
            dismissButton = {
                TextButton(onClick = { confirmarCierre = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancelar")
                }
            },
            confirmButton = {
                Button(onClick = ::cerrar, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cerrar sesión") }
            }
        )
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
