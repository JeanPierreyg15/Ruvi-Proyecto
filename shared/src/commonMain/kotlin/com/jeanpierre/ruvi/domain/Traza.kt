package com.jeanpierre.ruvi.domain

data class Traza(
    val id: String,
    val lineaId: String,
    val distanciaM: Double,
    val duracionS: Long,
    val grabadaEn: Long,
    val estadoSync: String,
    val sentido: Sentido?
)

enum class Sentido(val clave: String, val etiqueta: String) {
    IDA("ida", "Ida"),
    VUELTA("vuelta", "Vuelta"),
    CIRCULAR("circular", "Circular");

    companion object {
        fun desde(clave: String?): Sentido? = entries.firstOrNull { it.clave == clave }
    }
}
