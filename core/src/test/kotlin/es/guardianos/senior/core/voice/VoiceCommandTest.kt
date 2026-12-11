package es.guardianos.senior.core.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceCommandTest {

    private fun intent(text: String) = VoiceCommands.parse(text).intent

    @Test
    fun `entiende la hora con tildes y signos`() {
        assertEquals(VoiceIntent.TIME, intent("¿Qué hora es?"))
        assertEquals(VoiceIntent.TIME, intent("dime la hora"))
    }

    @Test
    fun `no confunde ahora con la hora`() {
        assertEquals(VoiceIntent.UNKNOWN, intent("Ahora no quiero nada"))
    }

    @Test
    fun `entiende la fecha`() {
        assertEquals(VoiceIntent.DATE, intent("¿Qué día es hoy?"))
        assertEquals(VoiceIntent.DATE, intent("dime la fecha"))
    }

    @Test
    fun `entiende el tiempo y la lluvia`() {
        assertEquals(VoiceIntent.WEATHER, intent("¿Qué tiempo hace?"))
        assertEquals(VoiceIntent.WEATHER, intent("¿Va a llover hoy?"))
    }

    @Test
    fun `entiende las noticias`() {
        assertEquals(VoiceIntent.NEWS, intent("Pon las noticias"))
    }

    @Test
    fun `entiende los avisos de medicinas`() {
        assertEquals(VoiceIntent.REMINDERS, intent("¿Tengo que tomar la pastilla?"))
        assertEquals(VoiceIntent.REMINDERS, intent("¿Qué avisos tengo hoy?"))
    }

    @Test
    fun `entiende donde estoy`() {
        assertEquals(VoiceIntent.WHERE_AM_I, intent("¿Dónde estoy?"))
    }

    @Test
    fun `entiende la radio`() {
        assertEquals(VoiceIntent.RADIO, intent("Pon la radio"))
        assertEquals(VoiceIntent.RADIO, intent("ponme música"))
    }

    @Test
    fun `reconoce el nombre de la familia`() {
        val command = VoiceCommands.parse("Llama a Pilar", listOf("Pilar", "Juan"))
        assertEquals(VoiceIntent.CALL, command.intent)
        assertEquals("Pilar", command.contactName)
    }

    @Test
    fun `prefiere el nombre completo`() {
        val command = VoiceCommands.parse(
            "llama a María Jesús",
            listOf("María", "María Jesús"),
        )
        assertEquals("María Jesús", command.contactName)
    }

    @Test
    fun `sabe que quiere llamar aunque no reconozca a quien`() {
        val command = VoiceCommands.parse("Llama a mi hija", listOf("Pilar"))
        assertEquals(VoiceIntent.CALL, command.intent)
        assertNull(command.contactName)
    }

    @Test
    fun `resuelve la llamada por el papel familiar`() {
        val roles = mapOf("hija" to "Pilar", "medico" to "Doctor Ruiz")

        assertEquals("Pilar", VoiceCommands.parse("llama a mi hija", listOf("Pilar"), roles).contactName)
        assertEquals("Doctor Ruiz", VoiceCommands.parse("llama al médico", listOf("Doctor Ruiz"), roles).contactName)
        assertNull(VoiceCommands.parse("llama a mi vecino", listOf("Pilar"), roles).contactName)
    }

    @Test
    fun `el nombre dicho gana al papel`() {
        val roles = mapOf("hija" to "Pilar")
        val command = VoiceCommands.parse("llama a Lucía, mi hija", listOf("Lucía", "Pilar"), roles)
        assertEquals("Lucía", command.contactName)
    }

    @Test
    fun `una frase cualquiera no inventa nada`() {
        assertEquals(VoiceIntent.UNKNOWN, intent("Buenos días, ¿qué tal?"))
        assertEquals(VoiceIntent.UNKNOWN, intent(""))
    }
}
