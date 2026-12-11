/*
 * Portado de AbueloOS (MIT) — https://github.com/htsecurity/movil-abuelos
 * Origen: android/src/org/abueloos/os/RemoteSigning.java (docs/REMOTE_ORDERS.md §2).
 *
 * Firma de las ordenes de la familia: HMAC-SHA256 con el codigo de emparejamiento de 16
 * caracteres como clave. Sin android.*, para poder comprobarlo en una JVM normal contra los
 * vectores documentados.
 */
package es.guardianos.senior.core.signing

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object RemoteSigning {
    /** Sin las letras I ni O ni los digitos 0 ni 1: no se confunden al dictarlos. */
    const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    const val CODE_LENGTH = 16

    /** Una orden mas vieja que 48 h no se acepta. */
    const val MAX_AGE_MS = 48L * 60 * 60 * 1000

    /** Tampoco se acepta una orden con fecha en el futuro de mas de 10 minutos. */
    const val MAX_FUTURE_MS = 10L * 60 * 1000

    private const val HMAC = "HmacSHA256"
    private val RANDOM = SecureRandom()

    /** Mayusculas sin espacios ni guiones; null si no son exactamente 16 caracteres validos. */
    fun normalizeCode(code: String?): String? {
        if (code == null) return null
        val builder = StringBuilder(CODE_LENGTH)
        for (raw in code.uppercase()) {
            if (raw == ' ' || raw == '-') continue
            if (ALPHABET.indexOf(raw) < 0) return null
            builder.append(raw)
        }
        return if (builder.length == CODE_LENGTH) builder.toString() else null
    }

    /** Muestra un codigo normalizado como XXXX-XXXX-XXXX-XXXX. */
    fun formatCode(normalized: String?): String {
        if (normalized == null || normalized.length != CODE_LENGTH) return ""
        return normalized.substring(0, 4) + "-" + normalized.substring(4, 8) + "-" +
            normalized.substring(8, 12) + "-" + normalized.substring(12, 16)
    }

    /** Un codigo nuevo (80 bits) listo para leer en el movil del mayor. */
    fun newCode(): String {
        val builder = StringBuilder(CODE_LENGTH)
        repeat(CODE_LENGTH) { builder.append(ALPHABET[RANDOM.nextInt(ALPHABET.length)]) }
        return builder.toString()
    }

    /** Texto canonico que se firma: los mismos campos, en el mismo orden, siempre. */
    fun canonical(
        id: String,
        elderId: String,
        kind: String,
        target: String,
        label: String,
        args: String,
        issuedAt: Long,
    ): String = "v1\n$id\n$elderId\n$kind\n$target\n$label\n$args\n$issuedAt"

    /** HMAC-SHA256 en Base64 del texto canonico; null si el codigo no es valido. */
    fun sign(
        code: String?,
        id: String,
        elderId: String,
        kind: String,
        target: String,
        label: String,
        args: String,
        issuedAt: Long,
    ): String? {
        val normalized = normalizeCode(code) ?: return null
        return try {
            val mac = Mac.getInstance(HMAC)
            mac.init(SecretKeySpec(normalized.toByteArray(StandardCharsets.UTF_8), HMAC))
            val raw = mac.doFinal(
                canonical(id, elderId, kind, target, label, args, issuedAt)
                    .toByteArray(StandardCharsets.UTF_8)
            )
            Base64.getEncoder().encodeToString(raw)
        } catch (e: Exception) {
            null
        }
    }

    /** Comparacion en tiempo constante de la firma esperada y la recibida. */
    fun signatureMatches(expected: String?, received: String?): Boolean {
        if (expected == null || received == null) return false
        return MessageDigest.isEqual(
            expected.toByteArray(StandardCharsets.US_ASCII),
            received.toByteArray(StandardCharsets.US_ASCII),
        )
    }

    /** issuedAt tiene que estar entre ahora - 48 h y ahora + 10 min. */
    fun isFresh(issuedAt: Long, nowMs: Long): Boolean =
        issuedAt >= nowMs - MAX_AGE_MS && issuedAt <= nowMs + MAX_FUTURE_MS

    /** True cuando la firma recibida corresponde a esta orden, con el codigo dado y en plazo. */
    fun verify(
        code: String?,
        id: String,
        elderId: String,
        kind: String,
        target: String,
        label: String,
        args: String,
        issuedAt: Long,
        signature: String?,
        nowMs: Long,
    ): Boolean {
        if (!isFresh(issuedAt, nowMs)) return false
        val expected = sign(code, id, elderId, kind, target, label, args, issuedAt) ?: return false
        return signatureMatches(expected, signature)
    }
}
