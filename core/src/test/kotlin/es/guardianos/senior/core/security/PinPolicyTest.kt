package es.guardianos.senior.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PinPolicyTest {

    @Test
    fun `acepta de 4 a 8 digitos`() {
        assertTrue(PinPolicy.isValidPin("4726"))
        assertTrue(PinPolicy.isValidPin("47261589"))
        assertFalse(PinPolicy.isValidPin("472"))
        assertFalse(PinPolicy.isValidPin("472615890"))
        assertFalse(PinPolicy.isValidPin("47a6"))
        assertFalse(PinPolicy.isValidPin(""))
        assertFalse(PinPolicy.isValidPin(null))
    }

    @Test
    fun `rechaza los PIN faciles de adivinar`() {
        assertNotNull(PinPolicy.pinProblem("1234"))
        assertNotNull(PinPolicy.pinProblem("0000"))
        assertNotNull(PinPolicy.pinProblem("111111"))
        assertNotNull(PinPolicy.pinProblem("4321"))
        assertNotNull(PinPolicy.pinProblem("2222"))
        assertNull(PinPolicy.pinProblem("4726"))
    }

    @Test
    fun `rechaza secuencias aunque no esten en la lista`() {
        assertNotNull(PinPolicy.pinProblem("3456"))
        assertNotNull(PinPolicy.pinProblem("9876"))
    }

    @Test
    fun `el registro no contiene el PIN y solo vale con el PIN correcto`() {
        val record = PinPolicy.newPinRecord("4726")
        assertNotNull(record)
        assertFalse(record!!.contains("4726"))
        assertTrue(record.startsWith("v1:20000:"))
        assertTrue(PinPolicy.pinMatches(record, "4726"))
        assertFalse(PinPolicy.pinMatches(record, "4727"))
        assertFalse(PinPolicy.pinMatches(record, null))
        assertFalse(PinPolicy.pinMatches(record, "1234"))
    }

    @Test
    fun `dos registros del mismo PIN son distintos por la sal`() {
        val first = PinPolicy.newPinRecord("4726")
        val second = PinPolicy.newPinRecord("4726")
        assertNotNull(first)
        assertNotNull(second)
        assertNotEquals(first, second)
        assertTrue(PinPolicy.pinMatches(first, "4726"))
        assertTrue(PinPolicy.pinMatches(second, "4726"))
    }

    @Test
    fun `un registro danado nunca coincide`() {
        assertFalse(PinPolicy.pinMatches("", "4726"))
        assertFalse(PinPolicy.pinMatches("basura", "4726"))
        assertFalse(PinPolicy.pinMatches("v1:0:c2FsdA==:aGFzaA==", "4726"))
        assertFalse(PinPolicy.pinMatches("v2:20000:c2FsdA==:aGFzaA==", "4726"))
        assertFalse(PinPolicy.pinMatches("v1:20000:no-es-base64:no-es-base64", "4726"))
    }

    @Test
    fun `no se genera registro para un PIN invalido`() {
        assertNull(PinPolicy.newPinRecord("12"))
        assertNull(PinPolicy.newPinRecord("abcd"))
    }

    @Test
    fun `el bloqueo empieza en 5 minutos y dobla hasta 24 horas`() {
        assertEquals(5 * 60_000L, PinPolicy.lockoutMs(1))
        assertEquals(10 * 60_000L, PinPolicy.lockoutMs(2))
        assertEquals(20 * 60_000L, PinPolicy.lockoutMs(3))
        assertEquals(40 * 60_000L, PinPolicy.lockoutMs(4))
        assertEquals(PinPolicy.MAX_LOCKOUT_MS, PinPolicy.lockoutMs(10))
        assertEquals(PinPolicy.MAX_LOCKOUT_MS, PinPolicy.lockoutMs(1_000))
    }
}
