package es.guardianos.senior.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecretWordPolicyTest {

    @Test
    fun `acepta palabras de 4 a 24 letras`() {
        assertNull(SecretWordPolicy.problem("nieve"))
        assertNull(SecretWordPolicy.problem("la casa del pueblo"))
        assertNull(SecretWordPolicy.problem("Carmen2024"))
    }

    @Test
    fun `rechaza palabras demasiado cortas o largas`() {
        assertNotNull(SecretWordPolicy.problem("sol"))
        assertNotNull(SecretWordPolicy.problem("a".repeat(25)))
        assertNotNull(SecretWordPolicy.problem(""))
        assertNotNull(SecretWordPolicy.problem(null))
    }

    @Test
    fun `rechaza palabras faciles de adivinar`() {
        assertNotNull(SecretWordPolicy.problem("hola"))
        assertNotNull(SecretWordPolicy.problem("secreto"))
        assertNotNull(SecretWordPolicy.problem("abuela"))
    }

    @Test
    fun `normaliza mayusculas acentos y espacios`() {
        assertEquals("mama carmen", SecretWordPolicy.normalize("  Mamá   Carmen "))
        assertEquals("pena", SecretWordPolicy.normalize("PEÑA"))
        assertEquals("", SecretWordPolicy.normalize(null))
    }

    @Test
    fun `el registro no guarda la palabra y solo vale con la correcta`() {
        val record = SecretWordPolicy.newRecord("Mamá Carmen")
        assertNotNull(record)
        assertFalse(record!!.contains("carmen"))
        assertTrue(record.startsWith("w1:20000:"))
        assertTrue(SecretWordPolicy.matches(record, "mama carmen"))
        assertTrue(SecretWordPolicy.matches(record, "  MAMÁ   CARMEN "))
        assertFalse(SecretWordPolicy.matches(record, "mama carme"))
        assertFalse(SecretWordPolicy.matches(record, "otra cosa"))
    }

    @Test
    fun `un registro danado o vacio nunca coincide`() {
        assertFalse(SecretWordPolicy.matches(null, "mama carmen"))
        assertFalse(SecretWordPolicy.matches("", "mama carmen"))
        assertFalse(SecretWordPolicy.matches("basura", "mama carmen"))
        assertFalse(SecretWordPolicy.matches("w1:0:AAAA:AAAA", "mama carmen"))
    }

    @Test
    fun `no se puede guardar una palabra rechazada`() {
        assertNull(SecretWordPolicy.newRecord("hola"))
        assertNull(SecretWordPolicy.newRecord("abc"))
    }
}
