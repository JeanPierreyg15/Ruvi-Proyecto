package com.jeanpierre.ruvi.domain

import kotlin.math.roundToInt

internal const val LADO_MAXIMO_FOTO = 1280
internal const val CALIDAD_JPEG_FOTO = 80
internal const val MAXIMO_BYTES_FOTO = 300_000

interface ProcesadorFoto {
    suspend fun procesar(entrada: EntradaFoto): ByteArray
}

internal fun dimensionesFoto(ancho: Int, alto: Int, ladoMaximo: Int = LADO_MAXIMO_FOTO): Pair<Int, Int> {
    require(ancho > 0 && alto > 0 && ladoMaximo > 0)
    val escala = (ladoMaximo.toDouble() / maxOf(ancho, alto)).coerceAtMost(1.0)
    return (ancho * escala).roundToInt().coerceAtLeast(1) to (alto * escala).roundToInt().coerceAtLeast(1)
}
