package com.jeanpierre.ruvi

import com.jeanpierre.ruvi.util.contrasenaValida
import com.jeanpierre.ruvi.util.correoValido
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ValidacionAccesoTest {
    @Test
    fun admiteCorreoConEtiquetaSubdominioYEspaciosExteriores() {
        assertTrue(correoValido("  pasajera+ruvi@correo.example.com "))
        assertTrue(correoValido("A.B@example.pe"))
    }

    @Test
    fun rechazaCorreosIncompletosOPartesMalFormadas() {
        listOf("", "persona", "@example.com", "persona@", "a..b@example.com", "a b@example.com",
            "a@-example.com", "a@example", "a@example..com", "a@@example.com").forEach {
            assertFalse(correoValido(it), "No debe aceptar: $it")
        }
    }

    @Test
    fun limitaLaLongitudDelCorreoYDeSuParteLocal() {
        val dominio = List(4) { "a".repeat(62) }.joinToString(".") + ".pe"
        assertFalse(correoValido("a@$dominio"))
        assertTrue(correoValido("${"a".repeat(64)}@example.com"))
        assertFalse(correoValido("${"a".repeat(65)}@example.com"))
    }

    @Test
    fun exigeAlMenosOchoCaracteresDeContrasena() {
        assertFalse(contrasenaValida(""))
        assertFalse(contrasenaValida("sol1234"))
        assertTrue(contrasenaValida("sol12345"))
        assertTrue(contrasenaValida("una clave larga"))
    }
}
