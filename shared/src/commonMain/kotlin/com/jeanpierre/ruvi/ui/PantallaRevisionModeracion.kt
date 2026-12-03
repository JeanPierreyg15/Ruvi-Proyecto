package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.jeanpierre.ruvi.data.ModeracionRepository
import com.jeanpierre.ruvi.domain.MotivoReporte
import com.jeanpierre.ruvi.domain.RevisionPendiente
import com.jeanpierre.ruvi.ui.tema.Espacio
import kotlinx.coroutines.CancellationException

@Composable
internal fun PantallaRevisionModeracion(
    cuenta: String?, desconectado: Boolean, moderacion: ModeracionRepository, onVolver: () -> Unit
) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        EncabezadoSecundario("Revisión de moderación", onVolver)
        if (cuenta == null || desconectado) {
            Text("Conéctate con una sesión verificada para consultar los pendientes.", Modifier.padding(Espacio.normal))
            return@Column
        }
        var filas by remember(cuenta) { mutableStateOf(emptyList<RevisionPendiente>()) }
        var consulta by remember(cuenta) { mutableIntStateOf(0) }
        var despues by remember(cuenta) { mutableStateOf<RevisionPendiente?>(null) }
        var cargando by remember(cuenta) { mutableStateOf(true) }
        var hayMas by remember(cuenta) { mutableStateOf(false) }
        var error by remember(cuenta) { mutableStateOf<String?>(null) }
        LaunchedEffect(cuenta, consulta) {
            cargando = true
            error = null
            try {
                val pagina = moderacion.pendientes(despues)
                filas = if (despues == null) pagina else filas + pagina
                hayMas = pagina.size == 100
            } catch (cancelacion: CancellationException) {
                throw cancelacion
            } catch (fallo: Exception) {
                filas = emptyList()
                despues = null
                error = moderacion.mensaje(fallo)
            } finally {
                cargando = false
            }
        }
        LazyColumn(contentPadding = PaddingValues(Espacio.normal), verticalArrangement = Arrangement.spacedBy(Espacio.corto)) {
            item { Text("Reportes y propuestas pendientes. Las resoluciones se realizan en el SQL Editor.") }
            items(filas, key = { "${it.tipo}:${it.id}" }) { fila ->
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(Espacio.normal), verticalArrangement = Arrangement.spacedBy(Espacio.minimo)) {
                        val motivo = MotivoReporte.entries.firstOrNull { it.clave == fila.motivo }?.etiqueta
                        Text(if (fila.tipo == "fusion") "Propuesta de fusión" else motivo ?: "Reporte",
                            style = MaterialTheme.typography.titleMedium)
                        Text(if (fila.destino == null) fila.linea else "${fila.linea} → ${fila.destino}")
                        fila.comentario?.let { Text(it) }
                        Text("ID: ${fila.id}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                when {
                    cargando -> Text("Consultando pendientes…")
                    error != null -> {
                        Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = { consulta++ }) { Text("Reintentar consulta") }
                    }
                    filas.isEmpty() -> Text("No hay pendientes.")
                    hayMas -> TextButton(onClick = { despues = filas.last(); consulta++ }) {
                        Text("Ver más pendientes")
                    }
                }
            }
        }
    }
}
