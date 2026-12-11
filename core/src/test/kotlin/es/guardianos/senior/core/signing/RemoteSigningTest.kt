package es.guardianos.senior.core.signing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteSigningTest {

    private val code = "ABCDEFGHJKLMNPQR"
    private val issuedAt = 1_700_000_000_000L
    private val signature = "77q0N8EgEaH4Hz3EGJ9cooPm1TpFwjPtYJ2Q0gvuIQY="

    @Test
    fun `normaliza el codigo dictado por telefono`() {
        assertEquals(code, RemoteSigning.normalizeCode("abcd-efgh-jklm-npqr"))
        assertEquals(code, RemoteSigning.normalizeCode(" ABCD EFGH JKLM NPQR "))
        assertNull(RemoteSigning.normalizeCode("ABCD-EFGH-JKLM-NPQ"))
        assertNull(RemoteSigning.normalizeCode("ABCD-EFGH-JKLM-NPQI"))
        assertNull(RemoteSigning.normalizeCode("ABCD-EFGH-JKLM-NPQ0"))
        assertNull(RemoteSigning.normalizeCode(null))
    }

    @Test
    fun `formatea y genera codigos validos`() {
        assertEquals("ABCD-EFGH-JKLM-NPQR", RemoteSigning.formatCode(code))
        val fresh = RemoteSigning.newCode()
        assertEquals(RemoteSigning.CODE_LENGTH, fresh.length)
        assertEquals(fresh, RemoteSigning.normalizeCode(fresh))
        assertEquals("", RemoteSigning.formatCode(null))
    }

    @Test
    fun `el texto canonico no cambia de forma`() {
        assertEquals(
            "v1\ncmd-1\ncarmen\nhide_app\ncom.whatsapp\n\n\n1700000000000",
            RemoteSigning.canonical("cmd-1", "carmen", "hide_app", "com.whatsapp", "", "", issuedAt),
        )
    }

    @Test
    fun `la firma coincide con el vector documentado`() {
        val computed = RemoteSigning.sign(
            code, "cmd-1", "carmen", "hide_app", "com.whatsapp", "", "", issuedAt,
        )
        assertEquals(signature, computed)
    }

    @Test
    fun `cambiar un solo campo invalida la firma`() {
        val other = RemoteSigning.sign(code, "cmd-2", "carmen", "hide_app", "com.whatsapp", "", "", issuedAt)
        assertFalse(RemoteSigning.signatureMatches(signature, other))
        assertFalse(RemoteSigning.signatureMatches(signature, null))
        assertFalse(RemoteSigning.signatureMatches(null, signature))
        assertTrue(RemoteSigning.signatureMatches(signature, signature))
    }

    @Test
    fun `verify acepta la orden fresca y bien firmada`() {
        assertTrue(
            RemoteSigning.verify(
                code, "cmd-1", "carmen", "hide_app", "com.whatsapp", "", "", issuedAt, signature,
                nowMs = issuedAt + 60_000L,
            ),
        )
    }

    @Test
    fun `verify rechaza ordenes viejas, futuras o con otro codigo`() {
        // 49 horas despues: ya no vale.
        assertFalse(
            RemoteSigning.verify(
                code, "cmd-1", "carmen", "hide_app", "com.whatsapp", "", "", issuedAt, signature,
                nowMs = issuedAt + 49 * 3_600_000L,
            ),
        )
        // 11 minutos antes de la fecha de la orden: tampoco.
        assertFalse(
            RemoteSigning.verify(
                code, "cmd-1", "carmen", "hide_app", "com.whatsapp", "", "", issuedAt, signature,
                nowMs = issuedAt - 11 * 60_000L,
            ),
        )
        // Otro codigo de emparejamiento.
        assertFalse(
            RemoteSigning.verify(
                "ZZZZZZZZZZZZZZZZ", "cmd-1", "carmen", "hide_app", "com.whatsapp", "", "", issuedAt,
                signature, nowMs = issuedAt,
            ),
        )
    }

    @Test
    fun `la frescura respeta la ventana de 48 horas y 10 minutos`() {
        assertTrue(RemoteSigning.isFresh(issuedAt, issuedAt))
        assertTrue(RemoteSigning.isFresh(issuedAt, issuedAt + RemoteSigning.MAX_AGE_MS))
        assertFalse(RemoteSigning.isFresh(issuedAt, issuedAt + RemoteSigning.MAX_AGE_MS + 1L))
        assertTrue(RemoteSigning.isFresh(issuedAt, issuedAt - RemoteSigning.MAX_FUTURE_MS))
        assertFalse(RemoteSigning.isFresh(issuedAt, issuedAt - RemoteSigning.MAX_FUTURE_MS - 1L))
    }

    @Test
    fun `firmar con un codigo invalido devuelve null`() {
        assertNull(RemoteSigning.sign("NO-VALE", "cmd-1", "carmen", "hide_app", "com.whatsapp", "", "", issuedAt))
        assertNotNull(RemoteSigning.sign(code, "cmd-1", "carmen", "hide_app", "com.whatsapp", "", "", issuedAt))
    }
}
