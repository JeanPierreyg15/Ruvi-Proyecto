package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.domain.PuntoGps

@Composable
fun RutaCanvas(
    puntos: List<PuntoGps>,
    modifier: Modifier = Modifier,
    comparacion: List<PuntoGps> = emptyList()
) {
    val colorTraza = MaterialTheme.colorScheme.primary
    val colorComparacion = MaterialTheme.colorScheme.tertiary
    Canvas(modifier = modifier) {
        if (puntos.size < 2) return@Canvas

        val encuadre = puntos + comparacion
        val minLat = encuadre.minOf { it.lat }
        val maxLat = encuadre.maxOf { it.lat }
        val minLon = encuadre.minOf { it.lon }
        val maxLon = encuadre.maxOf { it.lon }
        val rangoLat = (maxLat - minLat).coerceAtLeast(1e-6)
        val rangoLon = (maxLon - minLon).coerceAtLeast(1e-6)
        val margen = 24f

        fun punto(p: PuntoGps): Offset {
            val x = ((p.lon - minLon) / rangoLon).toFloat()
            val y = 1f - ((p.lat - minLat) / rangoLat).toFloat()
            return Offset(
                margen + x * (size.width - 2 * margen),
                margen + y * (size.height - 2 * margen)
            )
        }

        fun camino(traza: List<PuntoGps>) = Path().apply {
            traza.forEachIndexed { i, p ->
                val o = punto(p)
                if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y)
            }
        }
        if (comparacion.size >= 2) {
            drawPath(
                camino(comparacion), colorComparacion,
                style = Stroke(
                    width = 10.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 6.dp.toPx()))
                )
            )
        }
        drawPath(camino(puntos), colorTraza, style = Stroke(width = 5.dp.toPx()))
        // inicio en verde, fin en rojo
        drawCircle(Color(0xFF2E7D32), 16f, punto(puntos.first()))
        drawCircle(Color(0xFFC62828), 16f, punto(puntos.last()))
    }
}

