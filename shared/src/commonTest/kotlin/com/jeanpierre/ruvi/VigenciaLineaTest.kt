package com.jeanpierre.ruvi

import com.jeanpierre.ruvi.domain.EstadoVigencia
import com.jeanpierre.ruvi.domain.VigenciaLinea
import com.jeanpierre.ruvi.domain.clasificarVigencia
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days

class VigenciaLineaTest {
    @Test
    fun exigeDosVotosYAlMenosSesentaPorCiento() {
        assertEquals(EstadoVigencia.SIN_CONFIRMAR, clasificarVigencia(0, 0, 2, 60))
        assertEquals(EstadoVigencia.SIN_CONFIRMAR, clasificarVigencia(1, 1, 2, 60))
        assertEquals(EstadoVigencia.DUDOSA, clasificarVigencia(2, 1, 2, 60))
        assertEquals(EstadoVigencia.VIGENTE, clasificarVigencia(2, 2, 2, 60))
        assertEquals(EstadoVigencia.VIGENTE, clasificarVigencia(5, 3, 2, 60))
        assertEquals(EstadoVigencia.DUDOSA, clasificarVigencia(100, 59, 2, 60))
    }

    @Test
    fun unResumenDejaDeSerActualAlVencerElPrimerVotoDeLaVentana() {
        val primerVoto = 10_000L
        val vencimiento = primerVoto + 90.days.inWholeMilliseconds
        val resumen = VigenciaLinea(EstadoVigencia.VIGENTE, 2, primerVoto + 5_000, vencimiento)
        assertTrue(resumen.vigenteEn(vencimiento - 1))
        assertFalse(resumen.vigenteEn(vencimiento))
        assertTrue(VigenciaLinea(EstadoVigencia.SIN_CONFIRMAR, 0, null, null).vigenteEn(vencimiento))
    }
}
