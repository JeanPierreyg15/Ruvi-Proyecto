package com.jeanpierre.ruvi.domain

data class TrabajoSincronizacion(
    val id: String,
    val borrar: Boolean,
    val intentos: Long,
    val proximoIntentoMs: Long
)

interface SincronizacionRepository {
    fun adoptarInvitadas(usuario: String)
    fun recuperarInterrumpidos()
    fun pendientes(usuario: String): List<TrabajoSincronizacion>
    suspend fun procesar(trabajo: TrabajoSincronizacion, usuario: String)
    fun reintentar(id: String, usuario: String)
    fun solicitarBorrado(id: String, usuario: String?): Boolean
    fun descartarSubida(id: String, usuario: String): Boolean
    suspend fun descargarMapa(zonas: List<ZonaMapa>, cuenta: String?, forzar: Boolean = false): ResultadoDescargaMapa
    suspend fun descargarLinea(linea: Linea): ResultadoDescargaMapa
}
