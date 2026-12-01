package com.jeanpierre.ruvi.ui

import androidx.compose.runtime.mutableStateListOf

sealed interface Pantalla {
    data object Principal : Pantalla
    data object Grabar : Pantalla
    data object MisAportes : Pantalla
    data object Ajustes : Pantalla
    data class Detalle(val id: String) : Pantalla
}

/**
 * Pila de navegación mínima basada en el estado de Compose. No depende de una
 * librería externa, lo que evita incompatibilidades de versiones con
 * Kotlin 2.4.21 / Compose Multiplatform 1.12.2.
 */
class Navegador {
    private val pila = mutableStateListOf<Pantalla>(Pantalla.Principal)

    val actual: Pantalla get() = pila.last()

    fun ir(pantalla: Pantalla) {
        pila.add(pantalla)
    }

    /** Vuelve atrás. Devuelve false si ya estamos en la pantalla raíz. */
    fun atras(): Boolean {
        if (pila.size <= 1) return false
        pila.removeAt(pila.lastIndex)
        return true
    }

    fun aPrincipal() {
        pila.clear()
        pila.add(Pantalla.Principal)
    }
}
