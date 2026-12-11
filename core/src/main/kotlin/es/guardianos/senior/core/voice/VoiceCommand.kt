package es.guardianos.senior.core.voice

import java.text.Normalizer
import java.util.Locale

/** Lo que el mayor puede pedir con PREGUNTAR. */
enum class VoiceIntent {
    TIME,
    DATE,
    WEATHER,
    NEWS,
    REMINDERS,
    WHERE_AM_I,
    CALL,
    RADIO,

    /** No se ha entendido: la app responde "no te he entendido" en vez de inventarse nada. */
    UNKNOWN,
}

/**
 * Orden ya interpretada. [contactName] solo viene relleno cuando se ha reconocido a alguien de la
 * familia dentro de la frase ("llama a Pilar").
 */
data class VoiceCommand(
    val intent: VoiceIntent,
    val contactName: String? = null,
)

/**
 * Interpreta frases cortas en espanol dichas al boton PREGUNTAR.
 *
 * No usa modelos ni red: son reglas con palabras clave. Se prefiere entender poco y bien antes que
 * contestar algo equivocado, asi que en caso de duda devuelve [VoiceIntent.UNKNOWN].
 */
object VoiceCommands {

    private val CALL_STARTERS = setOf("llama", "llamar", "llamada", "telefonea")

    private val TIME_WORDS = setOf("hora", "horas")
    private val DATE_WORDS = setOf("fecha", "dia", "mes")
    private val WEATHER_WORDS = setOf(
        "tiempo", "llueve", "llover", "lluvia", "paraguas", "frio", "calor",
        "temperatura", "nieve", "grados", "sol",
    )
    private val NEWS_WORDS = setOf("noticias", "noticia", "novedades", "actualidad")
    private val REMINDER_WORDS = setOf(
        "medicina", "medicinas", "pastilla", "pastillas", "aviso", "avisos",
        "recordatorio", "recordatorios", "recuerda", "recuerdame", "tarea", "tareas",
    )
    private val RADIO_WORDS = setOf("radio", "musica", "emisora")

    /** Minusculas, sin tildes y con un solo espacio entre palabras. */
    fun normalize(text: String): String {
        val lowered = text.lowercase(Locale.ROOT)
        val plain = Normalizer.normalize(lowered, Normalizer.Form.NFD)
            .replace("[\\p{Mn}]".toRegex(), "")
        return plain
            .replace("[^a-z0-9]+".toRegex(), " ")
            .trim()
            .replace("\\s+".toRegex(), " ")
    }

    /**
     * [contactRoles] relaciona el papel familiar ya normalizado ("hija", "medico") con el nombre
     * del contacto: asi "llama a mi hija" marca el numero correcto sin decir el nombre.
     */
    fun parse(
        raw: String,
        contactNames: List<String> = emptyList(),
        contactRoles: Map<String, String> = emptyMap(),
    ): VoiceCommand {
        val text = normalize(raw)
        if (text.isEmpty()) return VoiceCommand(VoiceIntent.UNKNOWN)
        val words = text.split(' ')

        matchContact(text, words, contactNames)?.let { match ->
            return VoiceCommand(VoiceIntent.CALL, match)
        }
        if (words.any { it in CALL_STARTERS }) {
            // "Llama a mi hija" / "llama al medico": se resuelve por el papel del contacto.
            matchRole(text, contactRoles)?.let { match ->
                return VoiceCommand(VoiceIntent.CALL, match)
            }
            // Se sabe que quiere llamar, pero no a quien.
            return VoiceCommand(VoiceIntent.CALL)
        }

        if (words.any { it in TIME_WORDS }) return VoiceCommand(VoiceIntent.TIME)
        if (words.any { it in DATE_WORDS }) return VoiceCommand(VoiceIntent.DATE)
        if (words.any { it in WEATHER_WORDS }) return VoiceCommand(VoiceIntent.WEATHER)
        if (words.any { it in NEWS_WORDS }) return VoiceCommand(VoiceIntent.NEWS)
        if (words.any { it in REMINDER_WORDS }) return VoiceCommand(VoiceIntent.REMINDERS)
        if ("donde" in words && "estoy" in words) return VoiceCommand(VoiceIntent.WHERE_AM_I)
        if (words.any { it in RADIO_WORDS }) return VoiceCommand(VoiceIntent.RADIO)

        return VoiceCommand(VoiceIntent.UNKNOWN)
    }

    /**
     * Busca el papel familiar dentro de la frase ("llama a mi hija"). Se compara la frase completa
     * para no confundir "hijo" con "hija" ni "medico" con "medicina"; si hubiera dos coincidencias,
     * gana la etiqueta mas larga.
     */
    private fun matchRole(text: String, contactRoles: Map<String, String>): String? =
        contactRoles.entries
            .filter { (role, name) -> role.isNotBlank() && name.isNotBlank() && text.contains(role) }
            .maxByOrNull { it.key.length }
            ?.value

    /**
     * Busca un nombre de la familia dentro de la frase. Se compara por nombre completo y por la
     * primera palabra ("Maria Jesus" responde tambien a "llama a Maria"), porque el reconocedor de
     * voz rara vez acierta el nombre completo.
     */
    private fun matchContact(
        text: String,
        words: List<String>,
        contactNames: List<String>,
    ): String? {
        if (words.none { it in CALL_STARTERS }) return null
        val normalized = contactNames.map { it to normalize(it) }
        // Primero el nombre completo, para no confundir "Maria" con "Maria Jesus".
        normalized
            .filter { it.second.isNotBlank() && text.contains(it.second) }
            .maxByOrNull { it.second.length }
            ?.let { return it.first }
        normalized
            .mapNotNull { (original, plain) ->
                val first = plain.split(' ').firstOrNull().orEmpty()
                if (first.isNotBlank() && words.contains(first)) original else null
            }
            .firstOrNull()
            ?.let { return it }
        return null
    }
}
