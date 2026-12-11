package es.guardianos.senior.service

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import es.guardianos.senior.core.calls.CallGuard
import es.guardianos.senior.core.calls.CallGuardDecision
import es.guardianos.senior.core.calls.CallGuardReason
import es.guardianos.senior.data.PreferencesManager
import es.guardianos.senior.data.SeniorDatabase

/**
 * Filtro de llamadas de desconocidos.
 *
 * La agenda de casa manda: los telefonos de la pestaña Familia, los que la familia añada a mano y el
 * 112 pasan siempre. Un numero que nadie conoce no hace sonar el movil, para que el mayor no reciba
 * publicidad ni engaños. Para poder filtrar de verdad hace falta el rol de filtrado de llamadas, que
 * el sistema concede desde Android 10 (antes solo podia el marcador por defecto).
 */
object CallGuardCenter {

    private const val TAG = "CallGuardCenter"

    /** El rol de filtrado existe desde Android 10. */
    fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    /** El movil ya ha dado el permiso de filtrado a esta app. */
    fun hasRole(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val manager = context.getSystemService(RoleManager::class.java) ?: return false
        return manager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) &&
            manager.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)
    }

    /** Pantalla del sistema para conceder el filtrado; null si este movil no lo soporta. */
    fun roleRequestIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val manager = context.getSystemService(RoleManager::class.java) ?: return null
        if (!manager.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) return null
        return manager.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING)
    }

    /**
     * Decision para una llamada entrante. Ante cualquier fallo (base cerrada, preferencias raras) se
     * deja pasar la llamada: una llamada de mas es mejor que una de menos.
     */
    suspend fun decide(context: Context, rawNumber: String?): CallGuardDecision {
        return try {
            val config = PreferencesManager.callGuardConfigNow(context)
            val contacts = SeniorDatabase.getInstance(context).caregiverDao().getAllOnce()
                .map { it.phone }
            CallGuard.decide(
                rawNumber = rawNumber,
                allowedNumbers = contacts + config.allowedNumbers,
                enabled = config.enabled,
                blockHidden = config.blockHidden,
            )
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo decidir la llamada; se deja pasar", e)
            CallGuardDecision(block = false, reason = CallGuardReason.OFF)
        }
    }
}
