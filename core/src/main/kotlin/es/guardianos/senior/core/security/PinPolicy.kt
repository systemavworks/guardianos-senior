/*
 * Portado de AbueloOS (MIT) — https://github.com/htsecurity/movil-abuelos
 * Origen: android/src/org/abueloos/os/FamilyRules.java (hash del numero secreto y bloqueo).
 *
 * Reglas puras (sin android.*) del PIN de mantenimiento: se puede comprobar en una JVM normal.
 */
package es.guardianos.senior.core.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object PinPolicy {
    /** El PIN del panel tiene entre 4 y 8 digitos. */
    const val MIN_PIN_LENGTH = 4
    const val MAX_PIN_LENGTH = 8

    /** Fallos seguidos antes de bloquear el panel. */
    const val MAX_WRONG_PINS = 3

    /** El primer bloqueo dura 5 minutos; cada uno posterior dobla (10, 20, 40...) hasta 24 horas. */
    const val FIRST_LOCKOUT_MS = 5 * 60_000L
    const val MAX_LOCKOUT_MS = 24 * 3_600_000L
    const val MAX_LOCK_ROUNDS = 1_000

    private const val HASH_VERSION = "v1"
    private const val HASH_ITERATIONS = 20_000
    private const val SALT_BYTES = 16
    private const val HASH_BITS = 256
    private const val MAX_ITERATIONS = 1_000_000

    /** PINs que cualquiera adivina en dos intentos. Nunca se aceptan. */
    private val WEAK_PINS = setOf(
        "1234", "12345", "123456", "1234567", "12345678",
        "0123", "0000", "1111", "2222", "3333", "4444",
        "5555", "6666", "7777", "8888", "9999", "000000",
        "111111", "1212", "2121", "1010", "4321", "54321",
        "654321", "87654321", "112233", "6969",
    )

    /** Solo digitos y longitud permitida. */
    fun isValidPin(pin: String?): Boolean {
        if (pin == null) return false
        if (pin.length !in MIN_PIN_LENGTH..MAX_PIN_LENGTH) return false
        return pin.all { it in '0'..'9' }
    }

    /**
     * Motivo (en espanol) por el que el PIN no vale, o null si es aceptable.
     * Un PIN aceptable no esta en la lista de debiles, no repite el mismo digito ni es una
     * secuencia ascendente o descendente.
     */
    fun pinProblem(pin: String?): String? {
        if (!isValidPin(pin)) {
            return "El PIN debe tener entre $MIN_PIN_LENGTH y $MAX_PIN_LENGTH digitos."
        }
        val clean = pin!!
        if (clean in WEAK_PINS) return "Ese PIN es demasiado facil de adivinar. Elige otro."
        if (clean.toSet().size == 1) return "No repitas el mismo digito. Elige otro PIN."
        if (isSequence(clean, 1) || isSequence(clean, -1)) {
            return "No uses digitos seguidos. Elige otro PIN."
        }
        return null
    }

    /**
     * "v1:iteraciones:sal:hash" (Base64), nunca el numero. Null si el PIN no es valido.
     * El hash es PBKDF2-HMAC-SHA256 con sal aleatoria de 16 bytes.
     */
    fun newPinRecord(pin: String, random: SecureRandom = SecureRandom()): String? {
        if (!isValidPin(pin)) return null
        val salt = ByteArray(SALT_BYTES)
        random.nextBytes(salt)
        val hash = pbkdf2(pin, salt, HASH_ITERATIONS) ?: return null
        val encoder = Base64.getEncoder()
        return "$HASH_VERSION:$HASH_ITERATIONS:${encoder.encodeToString(salt)}:${encoder.encodeToString(hash)}"
    }

    /** True cuando el PIN es el del registro. Un registro danado nunca coincide. */
    fun pinMatches(record: String?, pin: String?): Boolean {
        if (record == null || !isValidPin(pin)) return false
        val parts = record.split(":")
        if (parts.size != 4 || parts[0] != HASH_VERSION) return false
        return try {
            val iterations = parts[1].toInt()
            if (iterations < 1 || iterations > MAX_ITERATIONS) return false
            val salt = Base64.getDecoder().decode(parts[2])
            val expected = Base64.getDecoder().decode(parts[3])
            val actual = pbkdf2(pin!!, salt, iterations) ?: return false
            MessageDigest.isEqual(expected, actual)
        } catch (e: IllegalArgumentException) {
            false
        }
    }

    /** Duracion del bloqueo de la ronda indicada (ronda 1 = el primer bloqueo). */
    fun lockoutMs(round: Int): Long {
        if (round <= 1) return FIRST_LOCKOUT_MS
        var ms = FIRST_LOCKOUT_MS
        var i = 1
        while (i < round && ms < MAX_LOCKOUT_MS) {
            ms *= 2
            i++
        }
        return minOf(ms, MAX_LOCKOUT_MS)
    }

    private fun isSequence(pin: String, step: Int): Boolean {
        if (pin.length < 3) return false
        return pin.zipWithNext().all { (a, b) -> b - a == step }
    }

    private fun pbkdf2(pin: String, salt: ByteArray, iterations: Int): ByteArray? {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, HASH_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } catch (e: Exception) {
            null
        } finally {
            spec.clearPassword()
        }
    }
}
