package com.jeanpierre.ruvi.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

sealed interface Pantalla {
    sealed interface Pestana : Pantalla
    data object Principal : Pestana
    data object Grabar : Pantalla
    data object MisAportes : Pestana
    data object Ajustes : Pestana
    data class Detalle(val id: String) : Pantalla
    data class DetalleLinea(val id: String) : Pantalla
    data object Solicitudes : Pantalla
    data object RevisionModeracion : Pantalla
    data class Acceso(val motivo: MotivoAcceso) : Pantalla
}

enum class MotivoAcceso(val solicitud: String, val aviso: String?) {
    CUENTA("Accede a tu cuenta de Ruvi", null),
    MODERAR("Inicia sesión para reportar contenido o proponer una fusión", "Ya puedes enviar tu solicitud."),
    SUBIR(
        "Para subir tu ruta y que otros la vean, inicia sesión",
        "Tu ruta se subirá cuando haya conexión y tu sesión esté activa."
    ),
    VOTAR(
        "Para votar si esta línea sigue vigente, inicia sesión",
        "Ya puedes elegir «Sigue vigente» o «Ya no» para esta línea."
    )
}

/**
 * Pila de navegación mínima basada en el estado de Compose. No depende de una
 * librería externa, lo que evita incompatibilidades de versiones con
 * Kotlin 2.4.21 / Compose Multiplatform 1.12.2.
 */
class Navegador {
    private var pila by mutableStateOf(listOf<Pantalla>(Pantalla.Principal))

    val actual: Pantalla get() = pila.last()

    fun ir(pantalla: Pantalla) {
        if (pantalla != actual) pila = pila + pantalla
    }

    internal fun redirigirLinea(origen: String, principal: String) {
        if (origen != principal && actual == Pantalla.DetalleLinea(origen)) {
            pila = pila.dropLast(1) + Pantalla.DetalleLinea(principal)
        }
    }

    fun seleccionar(pestana: Pantalla.Pestana) {
        // Atrás desde cualquier pestaña secundaria vuelve al mapa, sin acumular visitas.
        if (pestana == actual) return
        pila = if (pestana == Pantalla.Principal) listOf(pestana)
        else listOf(Pantalla.Principal, pestana)
    }

    /** Vuelve atrás. Devuelve false si ya estamos en la pantalla raíz. */
    fun atras(): Boolean {
        if (pila.size <= 1) return false
        pila = pila.dropLast(1)
        return true
    }

}
