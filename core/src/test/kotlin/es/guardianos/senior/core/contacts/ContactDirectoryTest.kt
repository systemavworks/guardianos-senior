package es.guardianos.senior.core.contacts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Orden y etiquetas de la pantalla LLAMAR: lo que el mayor espera ver sin buscar. */
class ContactDirectoryTest {

    private fun contact(
        id: String,
        name: String,
        relation: String = "",
        isPrimary: Boolean = false,
        phone: String = "600000000",
    ) = DirectoryContact(id = id, name = name, phone = phone, relation = relation, isPrimary = isPrimary)

    @Test
    fun `el principal va primero y despues la familia directa`() {
        val ordered = ContactDirectory.arrange(
            listOf(
                contact("v", "Andrés", relation = "Vecino"),
                contact("m", "Doctor Ruiz", relation = "Médico"),
                contact("p", "Pilar", relation = "Cuidador", isPrimary = true),
                contact("h", "Lucía", relation = "Hija"),
                contact("j", "Mario", relation = "Hijo"),
            )
        )

        assertEquals(listOf("p", "h", "j", "m", "v"), ordered.map { it.id })
    }

    @Test
    fun `los contactos sin telefono no se ofrecen`() {
        val ordered = ContactDirectory.arrange(
            listOf(
                contact("s", "Sin número", phone = " "),
                contact("h", "Lucía", relation = "Hija"),
            )
        )

        assertEquals(listOf("h"), ordered.map { it.id })
    }

    @Test
    fun `un papel desconocido no rompe el orden`() {
        val ordered = ContactDirectory.arrange(
            listOf(
                contact("x", "Zoe", relation = "Sobrina"),
                contact("h", "Lucía", relation = "Hija"),
            )
        )

        assertEquals(listOf("h", "x"), ordered.map { it.id })
    }

    @Test
    fun `normaliza tildes mayusculas y espacios`() {
        assertEquals("medico", ContactDirectory.normalize("  MÉDICO  "))
        assertEquals("Médico", ContactDirectory.canonicalRelation("medico"))
        assertEquals(ContactDirectory.FALLBACK_RELATION, ContactDirectory.canonicalRelation("  "))
    }

    @Test
    fun `la voz resuelve el papel con el primer contacto del orden`() {
        val speakers = ContactDirectory.relationSpeakers(
            listOf(
                contact("h2", "Ana", relation = "Hija"),
                contact("h1", "Lucía", relation = "Hija", isPrimary = true),
                contact("m", "Doctor Ruiz", relation = "Médico"),
            )
        )

        assertEquals("Lucía", speakers["hija"])
        assertEquals("Doctor Ruiz", speakers["medico"])
        assertTrue(speakers.keys.all { it == ContactDirectory.normalize(it) })
    }
}
