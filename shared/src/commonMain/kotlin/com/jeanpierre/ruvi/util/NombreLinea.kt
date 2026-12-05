package com.jeanpierre.ruvi.util

import com.jeanpierre.ruvi.domain.Linea
import kotlin.math.abs

private val Numeros = Regex("[0-9]+")

internal fun nombreLineaValido(nombre: String): Boolean {
    val nombreRecortado = nombre.trim()
    return nombreRecortado.length >= 3 && nombreRecortado.any { it.isLetterOrDigit() }
}

internal fun nombreSinTipo(nombre: String, tipo: String): String {
    val prefijo = Regex("^${Regex.escape(tipo)}s?(?=$|[^\\p{L}])[\\s:–—-]*", RegexOption.IGNORE_CASE)
    return nombre.trim().replaceFirst(prefijo, "")
}

internal fun lineaDuplicada(nombre: String, tipo: String, catalogo: List<Linea>): Linea? {
    val clave = normalizarNombreLinea(nombreSinTipo(nombre, tipo))
    if (clave.isEmpty()) return null
    return catalogo.firstOrNull {
        it.tipo.equals(tipo, ignoreCase = true) && normalizarNombreLinea(nombreSinTipo(it.nombre, tipo)) == clave
    }
}

internal fun normalizarNombreLinea(nombre: String): String = buildString {
    nombre.lowercase().forEach { letra ->
        if (letra.isLetterOrDigit()) {
            append(
                when (letra) {
                    'á', 'à', 'ä' -> 'a'
                    'é', 'è', 'ë' -> 'e'
                    'í', 'ì', 'ï' -> 'i'
                    'ó', 'ò', 'ö' -> 'o'
                    'ú', 'ù', 'ü' -> 'u'
                    else -> letra
                }
            )
        }
    }
}

internal fun nombresDeLineaParecidos(primero: String, segundo: String): Boolean {
    val a = normalizarNombreLinea(primero)
    val b = normalizarNombreLinea(segundo)
    if (a.isEmpty() || b.isEmpty()) return false
    if (a == b) return true
    if (minOf(a.length, b.length) < 4) return false
    // Una diferencia en el número suele identificar otra línea, no un error de escritura.
    if (Numeros.findAll(a).map { it.value }.toList() != Numeros.findAll(b).map { it.value }.toList()) return false
    val tolerancia = minOf(a.length, b.length) / 4
    if (abs(a.length - b.length) > tolerancia) return false

    var anterior = IntArray(b.length + 1) { it }
    var actual = IntArray(b.length + 1)
    for (i in a.indices) {
        actual[0] = i + 1
        for (j in b.indices) {
            val sustitucion = if (a[i] == b[j]) 0 else 1
            actual[j + 1] = minOf(actual[j] + 1, anterior[j + 1] + 1, anterior[j] + sustitucion)
        }
        val intercambiar = anterior
        anterior = actual
        actual = intercambiar
    }
    return anterior[b.length] <= tolerancia
}
