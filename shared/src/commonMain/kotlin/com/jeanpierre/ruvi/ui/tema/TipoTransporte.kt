package com.jeanpierre.ruvi.ui.tema

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

internal enum class TipoTransporte(
    val clave: String,
    val etiqueta: String,
    private val claro: Color,
    private val oscuro: Color
) {
    MICRO("micro", "Micro", Color(0xFF0066A1), Color(0xFF81CDFF)),
    COMBI("combi", "Combi", Color(0xFF934400), Color(0xFFFFB870)),
    COLECTIVO("colectivo", "Colectivo", Color(0xFF8C2863), Color(0xFFFFA9D8));

    fun color(modoOscuro: Boolean) = if (modoOscuro) oscuro else claro

    companion object {
        fun desde(clave: String) = entries.firstOrNull { it.clave.equals(clave, ignoreCase = true) }
    }
}

/** Siluetas diferenciadas incluso sin color. Las acompaña siempre una etiqueta de texto. */
@Composable
internal fun IconoTransporte(tipo: TipoTransporte, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(20.dp)) {
        val unidad = size.minDimension / 24
        val techo = when (tipo) {
            TipoTransporte.MICRO -> 3f
            TipoTransporte.COMBI -> 6f
            TipoTransporte.COLECTIVO -> 10f
        }
        drawRoundRect(
            color = color,
            topLeft = Offset(2 * unidad, techo * unidad),
            size = Size(20 * unidad, (18 - techo) * unidad),
            cornerRadius = CornerRadius(3 * unidad),
            style = Stroke(2 * unidad)
        )
        drawLine(color, Offset(2 * unidad, 14 * unidad), Offset(22 * unidad, 14 * unidad), 2 * unidad)
        if (tipo == TipoTransporte.MICRO) {
            drawLine(color, Offset(12 * unidad, 4 * unidad), Offset(12 * unidad, 14 * unidad), 2 * unidad)
        }
        drawCircle(color, 2 * unidad, Offset(6 * unidad, 20 * unidad))
        drawCircle(color, 2 * unidad, Offset(18 * unidad, 20 * unidad))
    }
}
