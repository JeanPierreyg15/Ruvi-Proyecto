package com.jeanpierre.ruvi.domain

/**
 * Almacenamiento del borrador de la grabación en curso. La implementación vive
 * en la capa de datos; el dominio solo conoce la interfaz.
 */
interface BorradorGrabacion {
    fun iniciar()
    fun agregar(punto: PuntoGps)
    fun puntos(): List<PuntoGps>
    fun limpiar()
}
