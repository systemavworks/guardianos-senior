package es.guardianos.senior.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import android.util.Log

/**
 * Alarmas exactas con salida airada: desde Android 12 hace falta SCHEDULE_EXACT_ALARM y el usuario
 * puede quitarlo. Si no esta, se programa una alarma inexacta (llega con unos minutos de margen)
 * en lugar de lanzar SecurityException y perder el aviso.
 */
internal object AlarmScheduler {

    private const val TAG = "AlarmScheduler"

    /** Programa [pendingIntent] para [triggerAtMs]. Devuelve true si la alarma es exacta. */
    fun scheduleAt(context: Context, triggerAtMs: Long, pendingIntent: PendingIntent): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !alarmManager.canScheduleExactAlarms()) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
                false
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
                true
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Sin permiso de alarmas exactas; se programa una alarma inexacta", e)
            runCatching {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
            }
            false
        }
    }

    /** True si el movil deja programar alarmas exactas (siempre true por debajo de Android 12). */
    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return alarmManager.canScheduleExactAlarms()
    }
}
