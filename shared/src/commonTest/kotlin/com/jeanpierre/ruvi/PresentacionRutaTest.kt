package com.jeanpierre.ruvi

import com.jeanpierre.ruvi.data.RutaResumen
import com.jeanpierre.ruvi.domain.Linea
import com.jeanpierre.ruvi.domain.Traza
import com.jeanpierre.ruvi.ui.estadoVisible
import kotlin.test.Test
import kotlin.test.assertEquals

class PresentacionRutaTest {
    @Test
    fun unaRutaPendientePropiaSinConexionExplicaCuandoSeSubira() {
        assertEquals(
            "Sin conexión: se subirá cuando haya internet",
            estadoVisible(resumen(estado = "pendiente", usuarioId = "cuenta"), desconectado = true)
        )
    }

    @Test
    fun unaRutaInvitadaSinConexionSigueIndicandoQueSoloEstaEnElTelefono() {
        assertEquals(
            "Solo en este teléfono",
            estadoVisible(resumen(estado = "pendiente", usuarioId = null), desconectado = true)
        )
    }

    @Test
    fun unBorradoPendienteNoSePresentaComoSubidaSinConexion() {
        assertEquals(
            "Borrado pendiente",
            estadoVisible(
                resumen(estado = "pendiente", usuarioId = "cuenta", borradoPendiente = true),
                desconectado = true
            )
        )
    }

    private fun resumen(
        estado: String,
        usuarioId: String?,
        borradoPendiente: Boolean = false
    ) = RutaResumen(
        linea = Linea("linea", "Línea", "micro", 0.0),
        traza = Traza("traza", "linea", 100.0, 60, 1, estado, null),
        usuarioId = usuarioId,
        borradoPendiente = borradoPendiente,
        puedeEstarEnNube = false,
        ultimoError = null,
        errorPermanente = false
    )
}
