package es.guardianos.senior.core.calls

import kotlin.math.abs

/** Por que el movil deja pasar o para una llamada entrante. */
enum class CallGuardReason {
    /** El filtro esta apagado: todo pasa. */
    OFF,

    /** El 112 siempre pasa, aunque no este en la agenda. */
    EMERGENCY,

    /** El numero esta en la agenda de casa o en la lista de permitidos. */
    KNOWN_NUMBER,

    /** Numero con digitos que no conocemos. */
    BLOCKED_UNKNOWN,

    /** Llamada oculta, privada o sin numero. */
    BLOCKED_HIDDEN,
}

data class CallGuardDecision(val block: Boolean, val reason: CallGuardReason)

/**
 * Reglas puras del filtro de llamadas de desconocidos.
 *
 * La idea es la de una casa: si llama alguien de la agenda (hija, hijo, cuidador, medico, vecino) o
 * el 112, el telefono suena; si llama un numero que nadie conoce, el movil no molesta. Todo se decide
 * aqui, sin Android, para poder probar los casos incomodos (prefijo +34, numeros con espacios,
 * llamadas ocultas) en la JVM.
 */
object CallGuard {

    /** El 112 pasa siempre: es la unica llamada que no se puede perder. */
    const val EMERGENCY_NUMBER = "112"

    /** Con menos digitos que esto no se compara por terminacion (evita lios con el 112). */
    private const val MIN_SUFFIX_DIGITS = 6

    /** Marcas que usan las operadoras cuando el numero no se enseña. */
    private val HIDDEN_MARKERS = setOf(
        "anonymous", "unknown", "private", "restricted", "unavailable",
        "oculto", "desconocido", "privado", "numero oculto",
    )

    /**
     * Solo digitos, sin prefijo de España ni prefijo internacional. Devuelve null si no hay numero
     * (llamada oculta, texto sin digitos o demasiado corto para ser un telefono).
     */
    fun normalizeNumber(raw: String?): String? {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return null
        if (HIDDEN_MARKERS.any { clean.equals(it, ignoreCase = true) }) return null

        var digits = clean.filter { it.isDigit() }
        if (digits.isEmpty()) return null
        if (digits.startsWith("00")) digits = digits.removePrefix("00")
        // "+34 600 00 00 00", "0034600000000" y "34600000000" son el mismo movil.
        if (digits.length > 9 && digits.startsWith("34")) digits = digits.removePrefix("34")
        return if (digits.length < 3) null else digits
    }

    /**
     * True si los dos textos son el mismo telefono. Se compara por terminacion porque la agenda
     * puede guardar "+34 600..." y la operadora entregar "600...": con seis digitos o mas de
     * coincidencia es la misma linea, no una casualidad.
     */
    fun sameNumber(first: String?, second: String?): Boolean {
        val a = normalizeNumber(first) ?: return false
        val b = normalizeNumber(second) ?: return false
        if (a == b) return true
        if (a.length < MIN_SUFFIX_DIGITS || b.length < MIN_SUFFIX_DIGITS) return false
        if (abs(a.length - b.length) > 4) return false
        return a.endsWith(b) || b.endsWith(a)
    }

    /**
     * Decision para una llamada entrante. [allowedNumbers] son los telefonos de la agenda y los que
     * la familia haya añadido a mano; los huecos o los numeros mal escritos se ignoran.
     */
    fun decide(
        rawNumber: String?,
        allowedNumbers: Collection<String?>,
        enabled: Boolean,
        blockHidden: Boolean = true,
    ): CallGuardDecision {
        if (!enabled) return CallGuardDecision(block = false, reason = CallGuardReason.OFF)

        val number = normalizeNumber(rawNumber)
            ?: return CallGuardDecision(block = blockHidden, reason = CallGuardReason.BLOCKED_HIDDEN)

        if (sameNumber(number, EMERGENCY_NUMBER)) {
            return CallGuardDecision(block = false, reason = CallGuardReason.EMERGENCY)
        }
        if (allowedNumbers.any { sameNumber(number, it) }) {
            return CallGuardDecision(block = false, reason = CallGuardReason.KNOWN_NUMBER)
        }
        return CallGuardDecision(block = true, reason = CallGuardReason.BLOCKED_UNKNOWN)
    }

    /** "600000000" -> "600 00 00 00"; lo que no sea un numero se deja tal cual. */
    fun prettyNumber(raw: String?): String {
        val digits = normalizeNumber(raw)
            ?: return raw?.trim()?.takeIf { it.isNotEmpty() } ?: "Número oculto"
        if (digits.length != 9) return digits
        return "${digits.take(3)} ${digits.drop(3).take(2)} ${digits.drop(5).take(2)} ${digits.drop(7)}"
    }
}
