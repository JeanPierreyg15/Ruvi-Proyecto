package com.jeanpierre.ruvi.util

import com.jeanpierre.ruvi.domain.PuntoGps
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot

/**
 * Simplifica una traza con el algoritmo Douglas-Peucker. Conserva siempre el
 * primer y el último punto. La tolerancia se mide en metros.
 */
fun simplificarRuta(puntos: List<PuntoGps>, toleranciaM: Double = 5.0): List<PuntoGps> {
    if (puntos.size <= 2) return puntos

    val mantener = BooleanArray(puntos.size)
    mantener[0] = true
    mantener[puntos.lastIndex] = true

    val pila = ArrayDeque<Pair<Int, Int>>()
    pila.addLast(0 to puntos.lastIndex)

    while (pila.isNotEmpty()) {
        val (inicio, fin) = pila.removeLast()
        var indiceLejano = -1
        var distanciaMaxima = toleranciaM

        for (i in (inicio + 1) until fin) {
            val d = distanciaPuntoSegmento(puntos[i], puntos[inicio], puntos[fin])
            if (d > distanciaMaxima) {
                distanciaMaxima = d
                indiceLejano = i
            }
        }

        if (indiceLejano != -1) {
            mantener[indiceLejano] = true
            pila.addLast(inicio to indiceLejano)
            pila.addLast(indiceLejano to fin)
        }
    }

    return puntos.filterIndexed { i, _ -> mantener[i] }
}

/**
 * Distancia aproximada (en metros) de [p] al segmento [a]-[b]. Se proyecta a
 * un plano local; es suficiente para la tolerancia de una traza urbana.
 */
internal fun distanciaPuntoSegmento(p: PuntoGps, a: PuntoGps, b: PuntoGps): Double {
    val metrosPorGradoLat = 111_132.0
    val metrosPorGradoLon = 111_320.0 * cos(a.lat * PI / 180.0)

    fun x(q: PuntoGps) = q.lon * metrosPorGradoLon
    fun y(q: PuntoGps) = q.lat * metrosPorGradoLat

    val px = x(p)
    val py = y(p)
    val ax = x(a)
    val ay = y(a)
    val bx = x(b)
    val by = y(b)

    val dx = bx - ax
    val dy = by - ay
    val largo2 = dx * dx + dy * dy
    if (largo2 < 1e-9) return hypot(px - ax, py - ay)

    val t = (((px - ax) * dx + (py - ay) * dy) / largo2).coerceIn(0.0, 1.0)
    val cx = ax + t * dx
    val cy = ay + t * dy
    return hypot(px - cx, py - cy)
}
