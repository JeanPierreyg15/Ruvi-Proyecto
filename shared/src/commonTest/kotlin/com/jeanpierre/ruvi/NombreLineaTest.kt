package com.jeanpierre.ruvi

import com.jeanpierre.ruvi.domain.Linea
import com.jeanpierre.ruvi.util.lineaDuplicada
import com.jeanpierre.ruvi.util.nombreLineaValido
import com.jeanpierre.ruvi.util.nombresDeLineaParecidos
import com.jeanpierre.ruvi.util.normalizarNombreLinea
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NombreLineaTest {
    @Test
    fun validaElMinimoDeCaracteresYRechazaEspaciosOSignosSolas() {
        assertFalse(nombreLineaValido("  "))
        assertFalse(nombreLineaValido(" 12 "))
        assertFalse(nombreLineaValido("ab"))
        assertFalse(nombreLineaValido("—–-"))
    }

    @Test
    fun aceptaLetrasAcentuadasDigitosYEspaciosAlrededor() {
        assertTrue(nombreLineaValido(" 123 "))
        assertTrue(nombreLineaValido(" San Joaquín "))
        assertTrue(nombreLineaValido("Línea 12 – Ica Centro"))
        assertTrue(nombreLineaValido("Combi 12 – Ica Centro"))
    }

    @Test
    fun detectaElMismoNombreYTipoSinConfundirLineasParecidas() {
        val micro = Linea("micro", "Micro San Joaquín", "micro", 2.0)
        val combi = Linea("combi", "Combi San Joaquín", "combi", 1.5)
        val catalogo = listOf(micro, combi)
        assertEquals(combi, lineaDuplicada(" san-joaquin ", "combi", catalogo))
        assertEquals(micro, lineaDuplicada("MICROS: San Joaquín", "micro", catalogo))
        assertNull(lineaDuplicada("San Joaqin", "micro", catalogo))
        assertNull(lineaDuplicada("San Joaquín", "colectivo", catalogo))
        assertNull(lineaDuplicada("Combi", "combi", catalogo))
    }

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
