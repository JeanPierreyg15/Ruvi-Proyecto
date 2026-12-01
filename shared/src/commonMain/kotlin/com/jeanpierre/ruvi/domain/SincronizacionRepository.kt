package com.jeanpierre.ruvi.domain

data class TrabajoSincronizacion(val id: String, val borrar: Boolean, val intentos: Long)

interface SincronizacionRepository {
    fun recuperarInterrumpidos()
    fun pendientes(usuario: String): List<TrabajoSincronizacion>
    suspend fun procesar(trabajo: TrabajoSincronizacion, usuario: String)
    fun reintentar(id: String, usuario: String)
    fun solicitarBorrado(id: String, usuario: String?): Boolean
}
