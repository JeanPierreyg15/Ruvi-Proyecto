package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import com.jeanpierre.ruvi.data.RutaResumen
import com.jeanpierre.ruvi.domain.Linea
import com.jeanpierre.ruvi.ui.tema.TipoTransporte
import com.jeanpierre.ruvi.util.formatoSoles
import com.jeanpierre.ruvi.util.nombreSinTipo
import kotlin.time.Instant

internal fun tarifaVisible(tarifa: Double): String =
    if (tarifa == 0.0) "Sin tarifa" else formatoSoles(tarifa)

internal fun nombreVisible(linea: Linea): String {
    val tipo = TipoTransporte.desde(linea.tipo) ?: return linea.nombre
    return nombreSinTipo(linea.nombre, tipo.clave).ifBlank { "Línea sin nombre" }
}

internal fun estadoVisible(ruta: RutaResumen, desconectado: Boolean = false): String = when (ruta.traza.estadoSync) {
    "pendiente" -> when {
        ruta.borradoPendiente -> "Borrado pendiente"
        desconectado && ruta.usuarioId != null -> "Sin conexión: se subirá cuando haya internet"
        else -> "Solo en este teléfono"
    }
    "subiendo" -> if (ruta.borradoPendiente) "Borrando…" else "Subiendo…"
    "sincronizado" -> "Subida"
    "error" -> if (ruta.borradoPendiente) "Error al borrar" else "Error al subir"
    else -> "Estado desconocido"
}

private val MesesCortos = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")

internal fun fechaRuta(tiempoMs: Long, corta: Boolean = false): String {
    if (tiempoMs <= 0L) return "Fecha no disponible"
    // Los recorridos de Ica usan la fecha de Perú (UTC−05:00).
    val fecha = Instant.fromEpochMilliseconds(tiempoMs - 5 * 60 * 60 * 1000L).toString()
        .substringBefore('T').split('-')
    val (anio, mes, dia) = fecha
    return if (corta) "${dia.toInt()} ${MesesCortos[mes.toInt() - 1]}" else "$dia/$mes/$anio"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EncabezadoSecundario(
    titulo: String,
    onVolver: (() -> Unit)? = null,
    acciones: @Composable RowScope.() -> Unit = {}
) {
    TopAppBar(
        windowInsets = WindowInsets(0),
        title = {
            Text(titulo, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
        },
        actions = acciones,
        navigationIcon = {
            if (onVolver != null) {
                IconButton(
                    onClick = onVolver,
                    modifier = Modifier.size(48.dp).semantics { contentDescription = "Volver" }
                ) {
                    val color = LocalContentColor.current
                    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
                    Canvas(Modifier.size(24.dp)) {
                        val centroY = size.height / 2
                        val punta = size.width * if (rtl) 0.78f else 0.22f
                        val fin = size.width - punta
                        val medio = size.width / 2
                        val grosor = 2.dp.toPx()
                        val inicio = Offset(punta, centroY)
                        drawLine(color, inicio, Offset(fin, centroY), grosor, StrokeCap.Round)
                        drawLine(color, inicio, Offset(medio, centroY - 7.dp.toPx()), grosor, StrokeCap.Round)
                        drawLine(color, inicio, Offset(medio, centroY + 7.dp.toPx()), grosor, StrokeCap.Round)
                    }
                }
            }
        }
    )
}
