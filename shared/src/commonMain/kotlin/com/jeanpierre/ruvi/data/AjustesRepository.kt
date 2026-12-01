package com.jeanpierre.ruvi.data

import com.jeanpierre.ruvi.db.RuviDatabase
import com.jeanpierre.ruvi.domain.Tema

class AjustesRepository(private val db: RuviDatabase) {

    fun leerTema(): Tema =
        Tema.desde(db.ruviQueries.leerPreferencia(CLAVE_TEMA).executeAsOneOrNull())

    fun guardarTema(tema: Tema) {
        db.ruviQueries.guardarPreferencia(CLAVE_TEMA, tema.clave)
    }

    private companion object {
        const val CLAVE_TEMA = "tema"
    }
}
