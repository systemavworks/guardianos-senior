/*
 * Palabra secreta de la familia: alternativa al PIN para entrar en el panel cuando el cuidador no
 * recuerda los numeros. Se guarda igual de protegida que el PIN (PBKDF2 + sal) y nunca en claro.
 *
 * Reglas puras (sin android.*) para poder probarlas en una JVM normal.
 */
package es.guardianos.senior.core.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.text.Normalizer
import java.util.Base64
import java.util.Locale
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object SecretWordPolicy {
    const val MIN_LENGTH = 4
    const val MAX_LENGTH = 24

    private const val VERSION = "w1"
    private const val ITERATIONS = 20_000
    private const val SALT_BYTES = 16
    private const val HASH_BITS = 256
    private const val MAX_ITERATIONS = 1_000_000

    /** Palabras que cualquiera probaria primero. */
    private val WEAK_WORDS = setOf(
        "hola", "clave", "secreto", "contrasena", "password", "abuelo", "abuela",
        "familia", "amor", "casa", "1234", "0000",
    )

    private val MARKS = Regex("\\p{Mn}+")
    private val SPACES = Regex("\\s+")

    /**
     * Forma canonica: minusculas, sin acentos y con espacios simples. Asi "  Mamá  Carmen " y
     * "mama carmen" son la misma palabra, que es lo que espera quien la escribe con prisa.
     */
    fun normalize(raw: String?): String {
        if (raw == null) return ""
        val plain = Normalizer.normalize(raw.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(MARKS, "")
        return plain.filter { it.isLetterOrDigit() || it == ' ' }
            .replace(SPACES, " ")
            .trim()
    }

    /** Motivo (en espanol) por el que la palabra no vale, o null si es aceptable. */
    fun problem(raw: String?): String? {
        val word = normalize(raw)
        if (word.length < MIN_LENGTH || word.length > MAX_LENGTH) {
            return "La palabra secreta debe tener entre $MIN_LENGTH y $MAX_LENGTH letras."
        }
        if (word.none { it.isLetter() }) {
            return "La palabra secreta debe tener alguna letra."
        }
        if (word in WEAK_WORDS) {
            return "Esa palabra es demasiado facil de adivinar. Elige otra."
        }
        if (word.toSet().size == 1) {
            return "No repitas la misma letra. Elige otra palabra."
        }
        return null
    }

    /** "w1:iteraciones:sal:hash" (Base64), nunca la palabra. Null si la palabra no vale. */
    fun newRecord(word: String, random: SecureRandom = SecureRandom()): String? {
        if (problem(word) != null) return null
        val salt = ByteArray(SALT_BYTES)
        random.nextBytes(salt)
        val hash = pbkdf2(normalize(word), salt, ITERATIONS) ?: return null
        val encoder = Base64.getEncoder()
        return "$VERSION:$ITERATIONS:${encoder.encodeToString(salt)}:${encoder.encodeToString(hash)}"
    }

    /** True cuando la palabra coincide. Un registro danado nunca coincide. */
    fun matches(record: String?, word: String?): Boolean {
        if (record == null || word.isNullOrBlank()) return false
        val parts = record.split(":")
        if (parts.size != 4 || parts[0] != VERSION) return false
        val normalized = normalize(word)
        if (normalized.isEmpty()) return false
        return try {
            val iterations = parts[1].toInt()
            if (iterations < 1 || iterations > MAX_ITERATIONS) return false
            val salt = Base64.getDecoder().decode(parts[2])
            val expected = Base64.getDecoder().decode(parts[3])
            val actual = pbkdf2(normalized, salt, iterations) ?: return false
            MessageDigest.isEqual(expected, actual)
        } catch (e: IllegalArgumentException) {
            false
        }
    }

    private fun pbkdf2(word: String, salt: ByteArray, iterations: Int): ByteArray? {
        val spec = PBEKeySpec(word.toCharArray(), salt, iterations, HASH_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } catch (e: Exception) {
            null
        } finally {
            spec.clearPassword()
        }
    }
}
