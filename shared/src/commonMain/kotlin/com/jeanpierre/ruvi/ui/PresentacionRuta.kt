package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.data.RutaResumen
import com.jeanpierre.ruvi.ui.tema.Espacio
import com.jeanpierre.ruvi.ui.tema.TipoTransporte
import com.jeanpierre.ruvi.util.formatoSoles
import kotlin.time.Instant

internal fun tarifaVisible(tarifa: Double): String =
    if (tarifa == 0.0) "Sin tarifa" else formatoSoles(tarifa)

internal fun nombreVisible(ruta: RutaResumen): String {
    val tipo = TipoTransporte.desde(ruta.tipo) ?: return ruta.nombre
    val prefijo = Regex("^${tipo.clave}s?(?=$|[^\\p{L}])[\\s:–—-]*", RegexOption.IGNORE_CASE)
    return ruta.nombre.trim().replaceFirst(prefijo, "").ifBlank { "Ruta sin nombre" }
}

internal fun estadoVisible(estado: String): String = when (estado) {
    "pendiente" -> "Solo en este teléfono"
    "sincronizado" -> "Sincronizada"
    else -> "Estado desconocido"
}

internal fun fechaRuta(tiempoMs: Long): String {
    if (tiempoMs <= 0L) return "Fecha no disponible"
    // Los recorridos de Ica usan la fecha de Perú (UTC−05:00).
    val fecha = Instant.fromEpochMilliseconds(tiempoMs - 5 * 60 * 60 * 1000L).toString()
        .substringBefore('T').split('-')
    return "${fecha[2]}/${fecha[1]}/${fecha[0]}"
}

@Composable
internal fun EncabezadoSecundario(titulo: String, onVolver: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Espacio.corto)
    ) {
        TextButton(onClick = onVolver, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("‹ Volver")
        }
        Text(
            titulo,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.weight(1f).semantics { heading() }
        )
    }
}
