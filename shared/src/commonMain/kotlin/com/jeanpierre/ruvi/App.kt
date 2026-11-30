package com.jeanpierre.ruvi

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.jeanpierre.ruvi.domain.Grabador
import com.jeanpierre.ruvi.domain.PuntoGps
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import com.jeanpierre.ruvi.data.RutaRepository

@Composable
fun App(grabador: Grabador,
        repositorio: RutaRepository,
        onIniciar: () -> Unit,
        onDetener: () -> Unit) {
    MaterialTheme {
        var rutas by remember { mutableStateOf(repositorio.listar()) }
        LaunchedEffect(grabador.grabando) { rutas = repositorio.listar() }
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Ruvi", style = MaterialTheme.typography.headlineMedium)
            Text("Puntos: ${grabador.puntos.size}")
            Text("Distancia: ${grabador.distanciaM().toInt()} m")

            Button(onClick = {
                if (grabador.grabando) onDetener() else onIniciar()
            }) {
                Text(if (grabador.grabando) "Detener" else "Iniciar grabación")
            }

            Canvas(modifier = Modifier.fillMaxWidth().height(300.dp)) {
                val pts = grabador.puntos.toList()
                if (pts.size < 2) return@Canvas

                val minLat = pts.minOf { it.lat }
                val maxLat = pts.maxOf { it.lat }
                val minLon = pts.minOf { it.lon }
                val maxLon = pts.maxOf { it.lon }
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

                val path = Path()
                pts.forEachIndexed { i, p ->
                    val o = punto(p)
                    if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
                }
                drawPath(path, Color(0xFF6650A4), style = Stroke(width = 8f))
                pts.forEach { drawCircle(Color(0xFFD0BCFF), 10f, punto(it)) }
            }
            Text("Mis aportes (${rutas.size})", style = MaterialTheme.typography.titleMedium)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(rutas) { r ->
                    Text("${r.nombre} · ${r.distanciaM.toInt()} m · ${r.duracionS}s · ${r.estadoSync}")
                }
            }
        }
    }
}