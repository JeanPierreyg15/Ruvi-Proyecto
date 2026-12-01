package com.jeanpierre.ruvi

import com.jeanpierre.ruvi.domain.PuntoGps
import com.jeanpierre.ruvi.util.TrazaCandidata
import com.jeanpierre.ruvi.util.sugerirLinea
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SugerenciaLineaTest {
    private val inicio = PuntoGps(-14.0678, -75.7340, 0)
    private val fin = inicio.copy(lon = -75.7240, tiempoMs = 1000)
    private val grabacion = listOf(inicio, fin)

    private fun candidata(id: String, desplazamientoM: Double): TrazaCandidata =
        TrazaCandidata(
            id,
            grabacion.map { it.copy(lat = it.lat + desplazamientoM / 111_132.0) }
        )

    @Test
    fun sugiereLaCandidataConLosDosExtremosMasCerca() {
        val lejana = candidata("paralela", 120.0)
        val cercana = candidata("cercana", 25.0)
        assertEquals(cercana, sugerirLinea(grabacion, listOf(lejana, cercana)))
    }

    @Test
    fun elUmbralEsEstrictoEnAmbosExtremos() {
        val terminaLejos = TrazaCandidata("corta", listOf(inicio, fin.copy(lon = -75.7280)))
        assertEquals("dentro", sugerirLinea(grabacion, listOf(candidata("dentro", 149.9)))?.lineaId)
        assertNull(sugerirLinea(grabacion, listOf(terminaLejos, candidata("fuera", 150.1))))
        assertNull(sugerirLinea(grabacion, listOf(terminaLejos.copy(puntos = listOf(inicio.copy(lon = -75.730), fin)))))
    }

    @Test
    fun comparaContraSegmentosYFuncionaEnSentidoOpuesto() {
        val larga = TrazaCandidata(
            "larga",
            listOf(fin.copy(lon = -75.7200), inicio.copy(lon = -75.7380))
        )
        assertEquals(larga, sugerirLinea(grabacion, listOf(larga)))
    }

    @Test
    fun noCombinaExtremosDeDosTrazasDeLaMismaLinea() {
        val primera = TrazaCandidata("linea", listOf(inicio, inicio.copy(lon = -75.7330)))
        val segunda = TrazaCandidata("linea", listOf(fin.copy(lon = -75.7250), fin))
        assertNull(sugerirLinea(grabacion, listOf(primera, segunda)))
        assertNull(sugerirLinea(emptyList(), listOf(primera)))
        assertNull(sugerirLinea(grabacion, listOf(TrazaCandidata("sinRecorrido", listOf(inicio)))))
    }
}
