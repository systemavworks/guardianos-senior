package es.guardianos.senior.core.calls

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Filtro de desconocidos: prefijos, numeros ocultos y la agenda de casa. */
class CallGuardTest {

    private val hija = "+34 600 11 22 33"
    private val medico = "965 12 34 56"

    @Test
    fun `normaliza prefijos espacios y guiones`() {
        assertEquals("600112233", CallGuard.normalizeNumber("+34 600 11 22 33"))
        assertEquals("600112233", CallGuard.normalizeNumber("0034600112233"))
        assertEquals("600112233", CallGuard.normalizeNumber("34600112233"))
        assertEquals("600112233", CallGuard.normalizeNumber("600-11-22-33"))
        assertEquals("112", CallGuard.normalizeNumber("112"))
    }

    @Test
    fun `las llamadas ocultas no tienen numero`() {
        assertNull(CallGuard.normalizeNumber(null))
        assertNull(CallGuard.normalizeNumber("   "))
        assertNull(CallGuard.normalizeNumber("anonymous"))
        assertNull(CallGuard.normalizeNumber("PRIVATE"))
        assertNull(CallGuard.normalizeNumber("oculto"))
        assertNull(CallGuard.normalizeNumber("1"))
    }

    @Test
    fun `el mismo telefono se reconoce con y sin prefijo`() {
        assertTrue(CallGuard.sameNumber(hija, "600112233"))
        assertTrue(CallGuard.sameNumber(medico, "+34965123456"))
        assertFalse(CallGuard.sameNumber("600112233", "600112234"))
        // El 112 no se confunde con un numero que acabe en 112.
        assertFalse(CallGuard.sameNumber("112", "9112"))
    }

    @Test
    fun `con el filtro apagado pasa todo`() {
        val decision = CallGuard.decide("600999999", listOf(hija), enabled = false)
        assertFalse(decision.block)
        assertEquals(CallGuardReason.OFF, decision.reason)
    }

    @Test
    fun `un desconocido se para y la familia pasa`() {
        assertEquals(
            CallGuardDecision(true, CallGuardReason.BLOCKED_UNKNOWN),
            CallGuard.decide("600 99 99 99", listOf(hija, medico), enabled = true),
        )
        assertEquals(
            CallGuardDecision(false, CallGuardReason.KNOWN_NUMBER),
            CallGuard.decide("+34 965123456", listOf(hija, medico), enabled = true),
        )
    }

    @Test
    fun `el 112 pasa siempre`() {
        val decision = CallGuard.decide("112", emptyList(), enabled = true)
        assertFalse(decision.block)
        assertEquals(CallGuardReason.EMERGENCY, decision.reason)
    }

    @Test
    fun `las llamadas ocultas se pueden dejar pasar o parar`() {
        assertEquals(
            CallGuardDecision(true, CallGuardReason.BLOCKED_HIDDEN),
            CallGuard.decide(null, listOf(hija), enabled = true, blockHidden = true),
        )
        assertEquals(
            CallGuardDecision(false, CallGuardReason.BLOCKED_HIDDEN),
            CallGuard.decide("anonymous", listOf(hija), enabled = true, blockHidden = false),
        )
    }

    @Test
    fun `los numeros mal apuntados de la lista no rompen nada`() {
        val decision = CallGuard.decide("600998877", listOf("", "  ", "abc", null), enabled = true)
        assertTrue(decision.block)
        assertEquals(CallGuardReason.BLOCKED_UNKNOWN, decision.reason)
    }

    @Test
    fun `el numero se enseña agrupado`() {
        assertEquals("600 11 22 33", CallGuard.prettyNumber("+34600112233"))
        assertEquals("112", CallGuard.prettyNumber("112"))
        assertEquals("Número oculto", CallGuard.prettyNumber(null))
    }
}
