package es.guardianos.senior.core.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLayoutTest {

    @Test
    fun `acepta claves cortas y personalizadas`() {
        assertTrue(HomeLayout.isValidKey("call"))
        assertTrue(HomeLayout.isValidKey("photos"))
        assertTrue(HomeLayout.isValidKey("custom:family-chat"))
        assertTrue(HomeLayout.isValidKey("a"))
    }

    @Test
    fun `rechaza claves que el backend no guarda`() {
        assertFalse(HomeLayout.isValidKey(null))
        assertFalse(HomeLayout.isValidKey(""))
        assertFalse(HomeLayout.isValidKey("Call"))
        assertFalse(HomeLayout.isValidKey("1call"))
        assertFalse(HomeLayout.isValidKey("_call"))
        assertFalse(HomeLayout.isValidKey("call me"))
        assertFalse(HomeLayout.isValidKey("a".repeat(25)))
        assertFalse(HomeLayout.isValidKey("custom:"))
        assertFalse(HomeLayout.isValidKey("custom:con espacio"))
    }

    @Test
    fun `sanitize quita nulos, invalidas y repetidas`() {
        val clean = HomeLayout.sanitize(listOf("call", null, "call", "Fotos", "photos"))
        assertEquals(listOf("call", "photos"), clean)
    }

    @Test
    fun `sanitize no admite mas de 24 claves`() {
        val many = (0..40).map { "key$it" }
        assertEquals(HomeLayout.MAX_TILE_KEYS, HomeLayout.sanitize(many).size)
    }

    @Test
    fun `arrange respeta el orden pedido por la familia`() {
        val available = listOf("call", "photos", "whatsapp", "help", "emergency")
        val ordered = HomeLayout.arrange(available, listOf("emergency", "call", "photos"))
        assertEquals(listOf("emergency", "call", "photos", "whatsapp", "help"), ordered)
    }

    @Test
    fun `arrange ignora claves desconocidas y no pierde botones`() {
        val available = listOf("call", "photos")
        val ordered = HomeLayout.arrange(available, listOf("custom:familia", "photos"))
        assertEquals(listOf("photos", "call"), ordered)
    }

    @Test
    fun `arrange sin orden guardado deja el orden natural`() {
        val available = listOf("call", "photos", "whatsapp")
        assertEquals(available, HomeLayout.arrange(available, null))
        assertEquals(available, HomeLayout.arrange(available, emptyList()))
    }

    @Test
    fun `arrange no repite botones aunque la lista insista`() {
        val available = listOf("call", "photos")
        val ordered = HomeLayout.arrange(available, listOf("call", "call", "call"))
        assertEquals(listOf("call", "photos"), ordered)
    }
}
