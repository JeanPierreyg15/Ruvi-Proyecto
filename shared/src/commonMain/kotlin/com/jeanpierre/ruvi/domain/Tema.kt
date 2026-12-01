package com.jeanpierre.ruvi.domain

enum class Tema(val clave: String, val etiqueta: String) {
    SISTEMA("sistema", "Sistema"),
    CLARO("claro", "Claro"),
    OSCURO("oscuro", "Oscuro");

    companion object {
        fun desde(clave: String?): Tema = Tema.entries.firstOrNull { it.clave == clave } ?: SISTEMA
    }
}
