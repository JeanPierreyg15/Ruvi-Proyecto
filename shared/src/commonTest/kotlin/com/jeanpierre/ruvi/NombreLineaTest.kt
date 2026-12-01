package com.jeanpierre.ruvi

import com.jeanpierre.ruvi.util.nombresDeLineaParecidos
import com.jeanpierre.ruvi.util.normalizarNombreLinea
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NombreLineaTest {
    @Test
    fun normalizaAcentosYDetectaErroresMenores() {
        assertEquals("sanjoaquin", normalizarNombreLinea(" San Joaquín "))
        assertTrue(nombresDeLineaParecidos("San Joaquín", "San Joaqin"))
        assertTrue(nombresDeLineaParecidos("Línea 7", "linea-7"))
    }

    @Test
    fun noConfundeNumerosDeLineaNiNombresDistintos() {
        assertFalse(nombresDeLineaParecidos("Línea 7", "Línea 8"))
        assertFalse(nombresDeLineaParecidos("San Joaquín", "Los Aquijes"))
        assertFalse(nombresDeLineaParecidos("", "Centro"))
    }
}
