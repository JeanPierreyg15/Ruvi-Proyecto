package com.jeanpierre.ruvi.ui.tema

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

internal object IconosRuvi {
    val Grabar = trazo("Grabar", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18", "M12 7a5 5 0 1 0 0 10a5 5 0 1 0 0-10")
    val Actualizar = trazo("Actualizar", "M20 7v5h-5M20 12a8 8 0 1 0-2 6")
    val Informacion = trazo("Información", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18M12 11v5m0-8h.01")
    val Alerta = trazo("Alerta", "M12 4 22 20H2ZM12 10v4m0 3h.01")
    val Chevron = trazo("Abrir", "M9 6l6 6-6 6", espejo = true)
    val Mas = trazo("Más", "", "M12 4a2 2 0 1 0 0 4a2 2 0 1 0 0-4M12 10a2 2 0 1 0 0 4a2 2 0 1 0 0-4M12 16a2 2 0 1 0 0 4a2 2 0 1 0 0-4")
    val Usuario = trazo("Cuenta", "M8 8a4 4 0 1 0 8 0a4 4 0 1 0-8 0M4 20v-2c0-3 3-4 8-4s8 1 8 4v2")
    val Solicitudes = trazo("Solicitudes", "M6 3h8l4 4v14H6ZM14 3v5h4M9 12h6m-6 4h6")
    val Privacidad = trazo("Privacidad", "M12 3 4 6v5c0 5 3 8 8 10 5-2 8-5 8-10V6ZM9 12l2 2 4-4")
    val Apariencia = trazo("Apariencia", "M20 15A8 8 0 0 1 9 4a8 8 0 1 0 11 11ZM17 4v5m-2-2.5h4")
    val Mapa = trazo("Mapa", "M3 5l6-2 6 3 6-2v15l-6 2-6-3-6 2ZM9 3v15m6-12v15")
    val Bateria = trazo("Batería", "M7 5h3V3h4v2h3v16H7ZM12 9l-2 4h4l-2 4")
    val Salir = trazo("Salir", "M11 4H4v16h7m-1-8h11m-4-4 4 4-4 4", espejo = true)
    val Entrar = trazo("Entrar", "M13 4h7v16h-7M3 12h11m-4-4 4 4-4 4", espejo = true)
    val Eliminar = trazo("Eliminar", "M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13M10 11v5m4-5v5")
    val Tarifa = trazo("Tarifa", "M3 6h18v12H3ZM12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6")
    val Fecha = trazo("Fecha", "M4 5h16v15H4ZM4 9h16M8 3v4m8-4v4m-8 6h3m2 3h3")
    val Ruta = trazo("Ruta", "M5 15v-3a3 3 0 0 1 3-3h8a3 3 0 0 0 3-3V5M2 18a3 3 0 1 0 6 0a3 3 0 1 0-6 0M16 5a3 3 0 1 0 6 0a3 3 0 1 0-6 0")
    val Tiempo = trazo("Tiempo", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18M12 7v5l3 2")
    val Vigente = trazo("Vigente", "M5 12l4 4L19 6")
    val NoVigente = trazo("No vigente", "M6 6l12 12M18 6 6 18")
    val Reportar = trazo("Reportar", "M5 21V4c5-4 9 3 14 0v10c-5 3-9-4-14 0")
    val Fusion = trazo("Fusionar", "M5 5h3l7 7h5M5 19h3l7-7m1-4 4 4-4 4")
    val Ida = trazo("Ida", "M4 12h16m-6-6 6 6-6 6")
    val Vuelta = trazo("Vuelta", "M20 12H4m6-6-6 6 6 6")
    val Sentidos = trazo("Sentidos", "M3 8h17m-4-4 4 4-4 4m5 4H4m4-4-4 4 4 4")
    val Foto = trazo("Foto", "M3 4h18v16H3ZM3 17l5-5 4 4 3-3 6 5M16 8h.01")
    val Camara = trazo("Cámara", "M3 7h4l2-3h6l2 3h4v13H3ZM12 9a4 4 0 1 0 0 8a4 4 0 1 0 0-8")
    val Correo = trazo("Correo", "M3 5h18v14H3ZM3 6l9 7 9-7")
    val Candado = trazo("Candado", "M5 10h14v11H5Zm3 0V7a4 4 0 1 1 8 0v3m-4 5v2")
    val Mostrar = trazo("Mostrar", "M2 12s3-6 10-6 10 6 10 6-3 6-10 6-10-6-10-6ZM12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6")
    val Ocultar = trazo("Ocultar", "M3 3l18 18M10 6c7-1 12 6 12 6a15 15 0 0 1-3 3M6 8a21 21 0 0 0-4 4s3 6 10 6c1 0 2 0 3-.5")
    val AgregarCuenta = trazo("Agregar cuenta", "M8 8a4 4 0 1 0 8 0a4 4 0 1 0-8 0M4 20v-2c0-3 3-4 8-4m6 0v6m-3-3h6")
    val Descargar = trazo("Descargar", "M12 3v12m-5-5 5 5 5-5M4 16v4h16v-4")
    val Pausar = trazo("Pausar", "M9 5v14m6-14v14")
}

private fun trazo(nombre: String, lineas: String, relleno: String = "", espejo: Boolean = false): ImageVector =
    ImageVector.Builder(nombre, 24.dp, 24.dp, 24f, 24f, autoMirror = espejo).apply {
        if (lineas.isNotEmpty()) addPath(
            pathData = addPathNodes(lineas), stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round
        )
        if (relleno.isNotEmpty()) addPath(pathData = addPathNodes(relleno), fill = SolidColor(Color.Black))
    }.build()
