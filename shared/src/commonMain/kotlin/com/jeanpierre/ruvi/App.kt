package com.jeanpierre.ruvi

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.domain.PuntoGps
import com.jeanpierre.ruvi.util.distanciaTotalMetros

// Ruta falsa en Ica (cerca de la Plaza de Armas)
private val rutaFalsa = listOf(
    PuntoGps(-14.0678, -75.7286, 0),
    PuntoGps(-14.0690, -75.7270, 10_000),
    PuntoGps(-14.0710, -75.7265, 20_000),
    PuntoGps(-14.0725, -75.7240, 30_000),
    PuntoGps(-14.0750, -75.7230, 40_000),
)

@Composable
fun App() {
    MaterialTheme {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Ruvi", style = MaterialTheme.typography.headlineMedium)
            Text("Puntos: ${rutaFalsa.size}")
            Text("Distancia: ${distanciaTotalMetros(rutaFalsa).toInt()} m")

            Canvas(modifier = Modifier.fillMaxWidth().height(300.dp)) {
                val minLat = rutaFalsa.minOf { it.lat }
                val maxLat = rutaFalsa.maxOf { it.lat }
                val minLon = rutaFalsa.minOf { it.lon }
                val maxLon = rutaFalsa.maxOf { it.lon }
                val margen = 24f

                fun punto(p: PuntoGps): Offset {
                    val x = ((p.lon - minLon) / (maxLon - minLon)).toFloat()
                    val y = 1f - ((p.lat - minLat) / (maxLat - minLat)).toFloat()
                    return Offset(
                        margen + x * (size.width - 2 * margen),
                        margen + y * (size.height - 2 * margen)
                    )
                }

                val path = Path()
                rutaFalsa.forEachIndexed { i, p ->
                    val o = punto(p)
                    if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
                }
                drawPath(path, Color(0xFF6650A4), style = Stroke(width = 8f))
                rutaFalsa.forEach { drawCircle(Color(0xFFD0BCFF), 10f, punto(it)) }
            }
        }
    }
}