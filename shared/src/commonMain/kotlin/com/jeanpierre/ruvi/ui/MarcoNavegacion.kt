package com.jeanpierre.ruvi.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private val Pestanas = listOf(
    Pantalla.Principal to "Mapa",
    Pantalla.MisAportes to "Mis rutas",
    Pantalla.Ajustes to "Ajustes"
)

@Composable
internal fun MarcoNavegacion(
    pantalla: Pantalla,
    onSeleccionar: (Pantalla.Pestana) -> Unit,
    contenido: @Composable () -> Unit
) {
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (pantalla is Pantalla.Pestana) {
                val colores = MaterialTheme.colorScheme
                NavigationBar {
                    Pestanas.forEach { (pestana, nombre) ->
                        NavigationBarItem(
                            selected = pantalla == pestana,
                            onClick = { onSeleccionar(pestana) },
                            modifier = Modifier.semantics { contentDescription = nombre },
                            icon = { IconoPestana(pestana) },
                            label = { Text(nombre, style = MaterialTheme.typography.labelMedium) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = colores.onSecondaryContainer,
                                selectedTextColor = colores.onSurface,
                                indicatorColor = colores.secondaryContainer,
                                unselectedIconColor = colores.onSurfaceVariant,
                                unselectedTextColor = colores.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        }
    ) { espacio ->
        Box(Modifier.padding(espacio).consumeWindowInsets(espacio)) { contenido() }
    }
}

@Composable
private fun IconoPestana(pestana: Pantalla.Pestana) {
    val color = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val unidad = size.width / 24f
        val ancho = 1.8f * unidad
        fun punto(x: Float, y: Float) = Offset(x * unidad, y * unidad)
        fun linea(x: Float, y: Float, finX: Float, finY: Float) =
            drawLine(color, punto(x, y), punto(finX, finY), ancho, StrokeCap.Round)

        when (pestana) {
            Pantalla.Principal -> {
                val contorno = Path().apply {
                    moveTo(3 * unidad, 6 * unidad)
                    lineTo(9 * unidad, 3 * unidad)
                    lineTo(15 * unidad, 6 * unidad)
                    lineTo(21 * unidad, 3 * unidad)
                    lineTo(21 * unidad, 18 * unidad)
                    lineTo(15 * unidad, 21 * unidad)
                    lineTo(9 * unidad, 18 * unidad)
                    lineTo(3 * unidad, 21 * unidad)
                    close()
                }
                drawPath(contorno, color, style = Stroke(ancho, join = StrokeJoin.Round))
                linea(9f, 4f, 9f, 18f)
                linea(15f, 6f, 15f, 20f)
            }
            Pantalla.MisAportes -> {
                listOf(6f, 12f, 18f).forEach { y ->
                    drawCircle(color, unidad, punto(4f, y))
                    linea(8f, y, 20f, y)
                }
            }
            Pantalla.Ajustes -> {
                listOf(6f to 8f, 12f to 16f, 18f to 11f).forEach { (y, x) ->
                    linea(3f, y, 21f, y)
                    drawCircle(color, 2.5f * unidad, punto(x, y))
                }
            }
        }
    }
}
