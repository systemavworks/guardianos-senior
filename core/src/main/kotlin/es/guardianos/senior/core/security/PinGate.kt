/*
 * Portado de AbueloOS (MIT) — https://github.com/htsecurity/movil-abuelos
 * Origen: android/src/org/abueloos/os/FamilyRules.java (PinLock / WrongPin / currentLock).
 *
 * Estado del bloqueo del PIN, medido con dos relojes: el de pared (sobrevive al reinicio, pero
 * cualquiera puede moverlo en Ajustes) y elapsedRealtime (no se puede mover, pero empieza de cero
 * en cada arranque). bootCount dice a que arranque pertenece el plazo de elapsedRealtime, y
 * leftAtWriteMs es lo que quedaba al guardar: asi un reinicio nunca acorta el bloqueo.
 */
package es.guardianos.senior.core.security

data class PinGate(
    val failures: Int = 0,
    val rounds: Int = 0,
    val lockDurationMs: Long = 0L,
    val lockUntilWallMs: Long = 0L,
    val lockUntilElapsedMs: Long = 0L,
    val bootCount: Int = UNKNOWN_BOOT,
    val leftAtWriteMs: Long = 0L,
) {
    /** Hay un bloqueo guardado (puede haber terminado ya: ver remainingMs). */
    val isLockedStored: Boolean get() = lockDurationMs > 0L

    /** Milisegundos que quedan de bloqueo ahora mismo (0 si no hay bloqueo activo). */
    fun remainingMs(nowWallMs: Long, nowElapsedMs: Long, bootCount: Int): Long {
        if (!isLockedStored) return 0L
        val duration = minOf(lockDurationMs, PinPolicy.MAX_LOCKOUT_MS)
        val wallLeft = lockUntilWallMs - nowWallMs
        val elapsedLeft = lockUntilElapsedMs - nowElapsedMs
        val sameBoot = bootCount == this.bootCount && elapsedLeft <= duration
        val left = if (sameBoot) {
            maxOf(wallLeft, elapsedLeft)
        } else {
            maxOf(wallLeft, minOf(maxOf(0L, leftAtWriteMs), duration))
        }
        if (left <= 0L) return 0L
        return minOf(left, duration)
    }

    fun isLocked(nowWallMs: Long, nowElapsedMs: Long, bootCount: Int): Boolean =
        remainingMs(nowWallMs, nowElapsedMs, bootCount) > 0L

    /** El bloqueo guardado anclado al arranque actual (para poder guardarlo de nuevo). */
    fun reanchored(nowWallMs: Long, nowElapsedMs: Long, bootCount: Int): PinGate {
        val left = remainingMs(nowWallMs, nowElapsedMs, bootCount)
        if (left <= 0L) return cleared()
        return copy(
            lockDurationMs = minOf(lockDurationMs, PinPolicy.MAX_LOCKOUT_MS),
            lockUntilWallMs = nowWallMs + left,
            lockUntilElapsedMs = nowElapsedMs + left,
            bootCount = bootCount,
            leftAtWriteMs = left,
        )
    }

    /**
     * El tercer PIN equivocado seguido bloquea el panel por el tiempo de la ronda y vuelve a
     * empezar la cuenta de fallos. Las rondas se acumulan, asi que cada bloqueo dura el doble.
     */
    fun afterWrongPin(nowWallMs: Long, nowElapsedMs: Long, bootCount: Int): PinGate {
        val nextFailures = maxOf(0, failures) + 1
        if (nextFailures < PinPolicy.MAX_WRONG_PINS) return copy(failures = nextFailures)
        val round = minOf(PinPolicy.MAX_LOCK_ROUNDS, maxOf(0, minOf(rounds, PinPolicy.MAX_LOCK_ROUNDS)) + 1)
        val duration = PinPolicy.lockoutMs(round)
        return copy(
            failures = 0,
            rounds = round,
            lockDurationMs = duration,
            lockUntilWallMs = nowWallMs + duration,
            lockUntilElapsedMs = nowElapsedMs + duration,
            bootCount = bootCount,
            leftAtWriteMs = duration,
        )
    }

    /** PIN correcto: no queda nada del bloqueo ni de las rondas. */
    fun afterRightPin(): PinGate = PinGate()

    private fun cleared(): PinGate = PinGate(failures = failures, rounds = rounds)

    /** Texto compacto para DataStore: "g1|fallos|rondas|duracion|plazoPared|plazoElapsed|boot|resto". */
    fun encode(): String = listOf(
        ENCODING_VERSION,
        failures,
        rounds,
        lockDurationMs,
        lockUntilWallMs,
        lockUntilElapsedMs,
        bootCount,
        leftAtWriteMs,
    ).joinToString("|")

    companion object {
        /** No se pudo leer Settings.Global.BOOT_COUNT. */
        const val UNKNOWN_BOOT = -1
        private const val ENCODING_VERSION = "g1"

        fun decode(raw: String?): PinGate {
            if (raw.isNullOrBlank()) return PinGate()
            val parts = raw.split("|")
            if (parts.size != 8 || parts[0] != ENCODING_VERSION) return PinGate()
            return try {
                PinGate(
                    failures = parts[1].toInt().coerceAtLeast(0),
                    rounds = parts[2].toInt().coerceIn(0, PinPolicy.MAX_LOCK_ROUNDS),
                    lockDurationMs = parts[3].toLong().coerceAtLeast(0L),
                    lockUntilWallMs = parts[4].toLong(),
                    lockUntilElapsedMs = parts[5].toLong(),
                    bootCount = parts[6].toInt(),
                    leftAtWriteMs = parts[7].toLong().coerceAtLeast(0L),
                )
            } catch (e: NumberFormatException) {
                PinGate()
            }
        }

        /** "20 minutos", "1 hora", "1 hora y 20 minutos" (minutos redondeados hacia arriba). */
        fun describeWait(ms: Long): String {
            if (ms <= 0L) return "un momento"
            val totalMinutes = ((ms + 59_999L) / 60_000L).toInt()
            if (totalMinutes <= 1) return "1 minuto"
            val hours = totalMinutes / 60
            val minutes = totalMinutes % 60
            return when {
                hours == 0 -> "$minutes minutos"
                minutes == 0 -> if (hours == 1) "1 hora" else "$hours horas"
                else -> {
                    val h = if (hours == 1) "1 hora" else "$hours horas"
                    "$h y $minutes minutos"
                }
            }
        }
    }
}
