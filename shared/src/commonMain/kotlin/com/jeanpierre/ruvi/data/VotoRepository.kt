package com.jeanpierre.ruvi.data

import com.jeanpierre.ruvi.db.RuviDatabase
import kotlin.uuid.Uuid

/** Persistencia local. La interacción de voto se incorpora en C2. */
class VotoRepository(private val db: RuviDatabase) {
    fun guardar(lineaId: String, usuarioId: String, vigente: Boolean, creadoEn: Long): String =
        db.transactionWithResult {
            val q = db.ruviQueries
            val valor = if (vigente) 1L else 0L
            val existente = q.votoDeUsuarioEnLinea(usuarioId, lineaId).executeAsOneOrNull()
            if (existente == null) {
                val id = Uuid.random().toString()
                q.insertarVoto(id, lineaId, usuarioId, valor, creadoEn)
                id
            } else {
                q.actualizarVoto(valor, existente, valor)
                existente
            }
        }
}
