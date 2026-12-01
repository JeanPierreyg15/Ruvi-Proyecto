package com.jeanpierre.ruvi.util

import kotlin.math.roundToInt

fun formatoSoles(v: Double): String {
    val c = (v * 100).roundToInt()
    return "S/ ${c / 100}.${(c % 100).toString().padStart(2, '0')}"
}

fun formatoDuracion(s: Long): String {
    val m = s / 60
    val r = s % 60
    return if (m > 0) "$m min $r s" else "$r s"
}

fun formatoDistancia(m: Double): String =
    if (m >= 1000) "${(m / 100).roundToInt() / 10.0} km" else "${m.toInt()} m"

