package com.jeanpierre.ruvi.domain

enum class ObjetivoReporte(val clave: String) { LINEA("linea"), TRAZA("traza"), FOTO("foto") }

enum class MotivoReporte(val clave: String, val etiqueta: String) {
    RUTA_INCORRECTA("ruta_incorrecta", "Ruta incorrecta"),
    INFORMACION_FALSA("informacion_falsa", "Información falsa"),
    FOTO_INAPROPIADA("foto_inapropiada", "Contenido inapropiado en una foto"),
    DUPLICADA("duplicada", "Duplicada"),
    OTRO("otro", "Otro")
}

internal const val MAXIMO_COMENTARIO_REPORTE = 280

internal fun caracteresDeComentario(texto: String): Int =
    texto.indices.count { i -> i == 0 || !texto[i].isLowSurrogate() || !texto[i - 1].isHighSurrogate() }

data class CandidataFusion(val id: String, val nombre: String, val distanciaM: Double, val puntos: List<PuntoGps>)

data class SolicitudModeracion(
    val id: String, val titulo: String, val estado: String, val mensaje: String?, val permanente: Boolean
)

data class RevisionPendiente(
    val id: String, val tipo: String, val linea: String, val destino: String?,
    val motivo: String?, val comentario: String?
)

sealed interface ResultadoSolicitud {
    data object Guardada : ResultadoSolicitud
    data class Error(val mensaje: String) : ResultadoSolicitud
}
