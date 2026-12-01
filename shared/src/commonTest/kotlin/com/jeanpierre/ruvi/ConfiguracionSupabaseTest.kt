package com.jeanpierre.ruvi

import com.jeanpierre.ruvi.data.ConfiguracionSupabase
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ConfiguracionSupabaseTest {
    @Test
    fun requiereAmbosValoresParaEstarDisponible() {
        assertTrue(ConfiguracionSupabase("https://proyecto.example", "clave-de-prueba").disponible)
        assertFalse(ConfiguracionSupabase("", "clave-de-prueba").disponible)
        assertFalse(ConfiguracionSupabase("https://proyecto.example", " ").disponible)
        assertFalse(ConfiguracionSupabase("", "").disponible)
    }
}
