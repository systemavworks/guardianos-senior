package es.guardianos.senior.core.contacts

import java.text.Normalizer
import java.util.Locale

/**
 * Un contacto de la agenda familiar tal como lo enseña la pantalla LLAMAR.
 *
 * Es una copia del [es.guardianos.senior.data.CaregiverEntity] sin dependencias de Android para
 * poder probar el orden y las etiquetas en la JVM.
 */
data class DirectoryContact(
    val id: String,
    val name: String,
    val phone: String,
    val relation: String = "",
    val isPrimary: Boolean = false,
)

/**
 * Reglas de la pantalla LLAMAR: que papeles existen, en que orden aparecen y como se llaman en voz
 * alta. El mayor no busca "un contacto": busca "mi hija" o "el medico", asi que el orden manda.
 */
object ContactDirectory {

    /** Papeles del panel familiar, del mas usado al cajon de sastre. */
    val RELATIONS: List<String> = listOf("Hija", "Hijo", "Cuidador", "Médico", "Vecino", "Otro")

    /** Etiqueta para quien no tiene papel asignado (contactos antiguos). */
    const val FALLBACK_RELATION = "Contacto"

    /** Minusculas, sin tildes y con un solo espacio: "Médico" y "medico" son lo mismo. */
    fun normalize(text: String?): String {
        if (text.isNullOrBlank()) return ""
        val lowered = text.lowercase(Locale.ROOT)
        val plain = Normalizer.normalize(lowered, Normalizer.Form.NFD)
            .replace("[\\p{Mn}]".toRegex(), "")
        return plain
            .replace("[^a-z0-9]+".toRegex(), " ")
            .trim()
            .replace("\\s+".toRegex(), " ")
    }

    /** "medico" -> "Médico"; vacio -> "Contacto"; un papel libre se respeta tal cual. */
    fun canonicalRelation(relation: String?): String {
        val normalized = normalize(relation)
        if (normalized.isEmpty()) return FALLBACK_RELATION
        return RELATIONS.firstOrNull { normalize(it) == normalized } ?: relation.orEmpty().trim()
    }

    /** Posicion del papel en la pantalla: 0 = hija/hijo, al final los "otros". */
    fun rank(relation: String?): Int {
        val normalized = normalize(canonicalRelation(relation))
        val index = RELATIONS.indexOfFirst { normalize(it) == normalized }
        return if (index >= 0) index else RELATIONS.size
    }

    /**
     * Contactos llamables en el orden en que el mayor los busca: primero el principal, luego la
     * familia directa, el cuidador, el medico, el vecino y al final el resto. Sin telefono no se
     * enseña, porque un boton que no llama es peor que no tenerlo.
     */
    fun arrange(contacts: List<DirectoryContact>): List<DirectoryContact> = contacts
        .filter { it.phone.isNotBlank() }
        .sortedWith(
            compareBy<DirectoryContact>(
                { if (it.isPrimary) 0 else 1 },
                { rank(it.relation) },
                { normalize(it.name) },
            )
        )

    /**
     * Mapa "papel hablado" -> nombre, para PREGUNTAR: con dos hijas gana la primera (la principal
     * va delante), y solo se guarda el primer nombre de cada papel.
     */
    fun relationSpeakers(contacts: List<DirectoryContact>): Map<String, String> {
        val speakers = LinkedHashMap<String, String>()
        for (contact in arrange(contacts)) {
            val spoken = normalize(canonicalRelation(contact.relation))
                .split(' ')
                .firstOrNull()
                .orEmpty()
            if (spoken.isNotEmpty() && contact.name.isNotBlank() && spoken !in speakers) {
                speakers[spoken] = contact.name
            }
        }
        return speakers
    }
}
