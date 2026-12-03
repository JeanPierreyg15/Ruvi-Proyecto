package com.jeanpierre.ruvi.domain

enum class EstadoVigencia(val clave: String, val etiqueta: String) {
    VIGENTE("vigente", "Vigente"),
    DUDOSA("dudosa", "Dudosa"),
    SIN_CONFIRMAR("sin_confirmar", "Sin confirmar")
}

data class VigenciaLinea(
    val estado: EstadoVigencia,
    val cantidad: Long,
    val ultimoMs: Long?,
    val venceMs: Long?
) {
    internal fun vigenteEn(ahora: Long): Boolean = venceMs == null || ahora < venceMs
}

// Los umbrales y la ventana se definen en vigencia_de_lineas y viajan en la respuesta.
internal fun clasificarVigencia(cantidad: Long, favorables: Long, minimo: Int, porcentaje: Int): EstadoVigencia =
    when {
        cantidad < minimo -> EstadoVigencia.SIN_CONFIRMAR
        favorables * 100 >= cantidad * porcentaje -> EstadoVigencia.VIGENTE
        else -> EstadoVigencia.DUDOSA
    }

enum class EstadoVoto { PENDIENTE, SUBIENDO, SUBIDO, ERROR }

data class MiVoto(
    val vigente: Boolean,
    val estado: EstadoVoto,
    val mensaje: String?,
    val permanente: Boolean
)
