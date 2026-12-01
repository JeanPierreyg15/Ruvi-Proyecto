package com.jeanpierre.ruvi.domain

data class Linea(val id: String, val nombre: String, val tipo: String, val tarifa: Double)

sealed interface DestinoTraza {
    data class Existente(val lineaId: String) : DestinoTraza
    data class Nueva(val nombre: String, val tipo: String, val tarifa: Double) : DestinoTraza
}
