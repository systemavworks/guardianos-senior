package es.guardianos.senior.ui.screens

import es.guardianos.senior.core.contacts.DirectoryContact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lo que se oye al pulsar OÍR en LLAMAR: papel primero, nombre después. */
class CallScreenSpeechTest {

    private fun contact(id: String, name: String, relation: String) =
        DirectoryContact(id = id, name = name, phone = "600000000", relation = relation)

    @Test
    fun `nombra el papel y el nombre`() {
        val speech = contactsSpeech(
            listOf(
                contact("h", "Lucía", "Hija"),
                contact("m", "Doctor Ruiz", "Médico"),
            )
        )

        assertTrue(speech.contains("Hija: Lucía"))
        assertTrue(speech.contains("Médico: Doctor Ruiz"))
        assertTrue(speech.contains("marcador"))
    }

    @Test
    fun `avisa de cuantos mas hay`() {
        val contacts = (1..6).map { contact("c$it", "Persona $it", "Otro") }

        val speech = contactsSpeech(contacts)

        assertTrue(speech.contains("y a 2 más"))
    }

    @Test
    fun `sin telefonos lo dice con claridad`() {
        assertEquals(
            "Todavía no hay teléfonos guardados. La familia puede añadirlos en el panel.",
            contactsSpeech(emptyList()),
        )
    }
}
