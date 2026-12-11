package es.guardianos.senior.data

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import es.guardianos.senior.core.security.PinGate
import es.guardianos.senior.core.security.PinPolicy
import es.guardianos.senior.core.security.SecretWordPolicy
import kotlinx.coroutines.flow.first

/**
 * Puerta del panel de mantenimiento: comprueba el PIN contra su hash y lleva la cuenta de fallos
 * con el bloqueo exponencial de [PinGate] (5 min, 10 min, 20 min... hasta 24 h).
 */
object CaregiverPinManager {

    sealed interface Result {
        /** PIN correcto. */
        data object Ok : Result

        /** Todavia no hay PIN: la familia tiene que crear uno. */
        data object NotSet : Result

        /** PIN incorrecto; quedan [failuresLeft] intentos antes del bloqueo. */
        data class Wrong(val failuresLeft: Int) : Result

        /** Panel bloqueado durante [remainingMs] milisegundos. */
        data class Locked(val remainingMs: Long, val message: String) : Result

        /** El PIN propuesto no vale ([message] explica por que). */
        data class Weak(val message: String) : Result
    }

    data class Status(
        val isSet: Boolean,
        val locked: Boolean = false,
        val remainingMs: Long = 0L,
        val failuresLeft: Int = PinPolicy.MAX_WRONG_PINS,
        val message: String? = null,
        /** Hay palabra secreta de la familia: se puede entrar sin recordar el PIN. */
        val hasSecretWord: Boolean = false,
    )

    private class Clock(val wallMs: Long, val elapsedMs: Long, val bootCount: Int)

    private fun clock(context: Context): Clock = Clock(
        wallMs = System.currentTimeMillis(),
        elapsedMs = SystemClock.elapsedRealtime(),
        bootCount = runCatching {
            Settings.Global.getInt(
                context.contentResolver,
                Settings.Global.BOOT_COUNT,
                PinGate.UNKNOWN_BOOT,
            )
        }.getOrDefault(PinGate.UNKNOWN_BOOT),
    )

    /** Migra el PIN en claro de la v1.0.0 (ver [PreferencesManager.migrateCaregiverPin]). */
    suspend fun migrateLegacyPin(context: Context) {
        PreferencesManager.migrateCaregiverPin(context.applicationContext)
    }

    /** Estado actual de la puerta, sin intentar entrar. */
    suspend fun status(context: Context): Status {
        val appContext = context.applicationContext
        val state = PreferencesManager.caregiverPinState(appContext).first()
        val record = state.record
        if (record.isNullOrBlank()) return Status(isSet = false)

        val gate = PinGate.decode(state.gate)
        val hasSecretWord = !state.secretWord.isNullOrBlank()
        val now = clock(appContext)
        val remaining = gate.remainingMs(now.wallMs, now.elapsedMs, now.bootCount)
        if (remaining > 0L) {
            // Solo se lee: reanclar se hace al verificar, no en cada consulta.
            return Status(
                isSet = true,
                locked = true,
                remainingMs = remaining,
                failuresLeft = 0,
                message = "Demasiados intentos. Espera ${PinGate.describeWait(remaining)}.",
                hasSecretWord = hasSecretWord,
            )
        }
        return Status(
            isSet = true,
            failuresLeft = (PinPolicy.MAX_WRONG_PINS - gate.failures).coerceAtLeast(0),
            hasSecretWord = hasSecretWord,
        )
    }

    /** Crea (o cambia) el PIN. Rechaza PIN debiles y PIN que no cumplen el formato. */
    suspend fun create(context: Context, pin: String): Result {
        val appContext = context.applicationContext
        PinPolicy.pinProblem(pin)?.let { return Result.Weak(it) }
        if (PinPolicy.newPinRecord(pin) == null) {
            return Result.Weak("No se pudo guardar el PIN. Intentalo de nuevo.")
        }
        PreferencesManager.setCaregiverPin(appContext, pin)
        return Result.Ok
    }

    /** Comprueba el PIN aplicando el bloqueo por intentos fallidos. */
    suspend fun verify(context: Context, pin: String): Result =
        attempt(context) { state -> PinPolicy.pinMatches(state.record, pin) }

    /** Igual que [verify], pero con la palabra secreta: comparten intentos y bloqueo. */
    suspend fun verifySecretWord(context: Context, word: String): Result =
        attempt(context) { state -> SecretWordPolicy.matches(state.secretWord, word) }

    /**
     * Crea o cambia la palabra secreta. Se llama con la puerta ya abierta (desde los ajustes), asi
     * que no vuelve a pedir el PIN.
     */
    suspend fun setSecretWord(context: Context, word: String): Result {
        SecretWordPolicy.problem(word)?.let { return Result.Weak(it) }
        val saved = PreferencesManager.setSecretWord(context.applicationContext, word)
        return if (saved) Result.Ok else Result.Weak("No se pudo guardar la palabra. Intentalo de nuevo.")
    }

    /** Borra la palabra secreta: vuelve a entrar solo con el PIN. */
    suspend fun clearSecretWord(context: Context) {
        PreferencesManager.clearSecretWord(context.applicationContext)
    }

    /** Comprueba lo que diga [matches] y lleva la cuenta de fallos en la misma puerta. */
    private suspend fun attempt(
        context: Context,
        matches: (PreferencesManager.CaregiverPinState) -> Boolean,
    ): Result {
        val appContext = context.applicationContext
        val state = PreferencesManager.caregiverPinState(appContext).first()
        val record = state.record
        if (record.isNullOrBlank()) return Result.NotSet

        val gate = PinGate.decode(state.gate)
        val now = clock(appContext)
        val remaining = gate.remainingMs(now.wallMs, now.elapsedMs, now.bootCount)
        if (remaining > 0L) {
            val anchored = gate.reanchored(now.wallMs, now.elapsedMs, now.bootCount)
            if (anchored != gate) PreferencesManager.setCaregiverPinGate(appContext, anchored)
            return Result.Locked(
                remainingMs = remaining,
                message = "Demasiados intentos. Espera ${PinGate.describeWait(remaining)}.",
            )
        }

        if (matches(state)) {
            PreferencesManager.setCaregiverPinGate(appContext, PinGate().afterRightPin())
            return Result.Ok
        }

        val after = gate.afterWrongPin(now.wallMs, now.elapsedMs, now.bootCount)
        PreferencesManager.setCaregiverPinGate(appContext, after)
        if (after.isLockedStored) {
            val left = after.remainingMs(now.wallMs, now.elapsedMs, now.bootCount)
            return Result.Locked(
                remainingMs = left,
                message = "Demasiados intentos. Espera ${PinGate.describeWait(left)}.",
            )
        }
        return Result.Wrong(failuresLeft = (PinPolicy.MAX_WRONG_PINS - after.failures).coerceAtLeast(0))
    }
}
