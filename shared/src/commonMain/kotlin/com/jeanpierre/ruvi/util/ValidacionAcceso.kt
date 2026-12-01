package com.jeanpierre.ruvi.util

internal const val LONGITUD_MINIMA_CONTRASENA = 8

private val PatronCorreo = Regex(
    """[A-Za-z0-9!#${'$'}%&'*+/=?^_`{|}~-]+(?:\.[A-Za-z0-9!#${'$'}%&'*+/=?^_`{|}~-]+)*@(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\.)+[A-Za-z]{2,63}"""
)

internal fun correoValido(correo: String): Boolean {
    val normalizado = correo.trim()
    return normalizado.length <= 254 &&
        normalizado.substringBefore('@').length <= 64 &&
        PatronCorreo.matches(normalizado)
}

internal fun contrasenaValida(contrasena: String): Boolean =
    contrasena.length >= LONGITUD_MINIMA_CONTRASENA
