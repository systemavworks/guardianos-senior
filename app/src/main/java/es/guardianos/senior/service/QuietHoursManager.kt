package es.guardianos.senior.service

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.provider.Settings
import android.util.Log
import es.guardianos.senior.core.quiet.QuietSchedule
import es.guardianos.senior.data.PreferencesManager
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Modo tranquilo.
 *
 * La familia fija en el panel los ratos en que el movil no debe sonar (la misa, la consulta del
 * medico, la siesta). Mientras dura la ventana el movil queda en silencio y al terminar vuelve el
 * sonido que tenia antes. No se toca el modo "No molestar" del sistema: solo el tono de llamada, que
 * es lo que entiende cualquiera y lo que se puede deshacer sin sorpresas.
 *
 * Si el movil no ha dado el permiso de acceso a las politicas de notificacion
 * (`ACCESS_NOTIFICATION_POLICY`), no se silencia nada y el panel lo dice: mejor no prometer silencio
 * que dejar al mayor sin saber por que no suena.
 */
object QuietHoursManager {

    const val ACTION_QUIET_TICK = "es.guardianos.senior.QUIET_TICK"

    private const val REQUEST_CODE = 7301
    private const val TAG = "QuietHoursManager"

    /** El movil deja cambiar el tono de llamada (permiso de politicas de notificacion). */
    fun canChangeSound(context: Context): Boolean {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return manager.isNotificationPolicyAccessGranted
    }

    /** Ajustes del sistema donde se concede el permiso de sonido. */
    fun policyAccessIntent(): Intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)

    fun tickIntent(context: Context): Intent =
        Intent(context, QuietTickReceiver::class.java).setAction(ACTION_QUIET_TICK)

    private fun tickPendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            tickIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** True si ahora mismo toca silencio (lo consultan los avisos para no hablar en la misa). */
    suspend fun isQuietNow(context: Context): Boolean {
        val config = PreferencesManager.quietConfigNow(context)
        if (!config.enabled || config.windows.isEmpty()) return false
        val now = LocalDateTime.now()
        return QuietSchedule.isQuiet(
            config.windows,
            QuietSchedule.dayIndexOf(now.toLocalDate()),
            now.hour * 60 + now.minute,
        )
    }

    /**
     * Aplica lo que toca ahora mismo y deja programado el proximo cambio. Se llama al abrir la app,
     * al arrancar el movil, al cambiar la hora y cada vez que la familia toca el panel.
     */
    suspend fun sync(context: Context) {
        val config = PreferencesManager.quietConfigNow(context)
        val now = LocalDateTime.now()
        applyConfig(context, config, now)
        scheduleNext(context, config, now)
    }

    /** Cambia el tono si hace falta. Devuelve true si de verdad se ha tocado el sonido. */
    private suspend fun applyConfig(
        context: Context,
        config: PreferencesManager.QuietConfig,
        now: LocalDateTime,
    ): Boolean {
        if (!canChangeSound(context)) return false
        val quiet = config.enabled && QuietSchedule.isQuiet(
            config.windows,
            QuietSchedule.dayIndexOf(now.toLocalDate()),
            now.hour * 60 + now.minute,
        )
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val saved = PreferencesManager.savedRingerNow(context)
        return try {
            if (quiet) {
                if (audio.ringerMode == AudioManager.RINGER_MODE_SILENT) {
                    false
                } else {
                    if (saved < 0) PreferencesManager.setSavedRinger(context, audio.ringerMode)
                    audio.ringerMode = AudioManager.RINGER_MODE_SILENT
                    true
                }
            } else if (saved >= 0) {
                audio.ringerMode = saved
                PreferencesManager.setSavedRinger(context, -1)
                true
            } else {
                false
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "El movil no deja cambiar el tono de llamada", e)
            false
        }
    }

    /**
     * Deja una sola alarma para el proximo cambio de estado. Si no hay ventanas activas, la quita:
     * asi no queda nada despertando al movil por un modo que ya no existe.
     */
    private fun scheduleNext(
        context: Context,
        config: PreferencesManager.QuietConfig,
        now: LocalDateTime,
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pending = tickPendingIntent(context)
        val change = if (config.enabled && config.windows.isNotEmpty()) {
            QuietSchedule.nextChange(
                config.windows,
                QuietSchedule.dayIndexOf(now.toLocalDate()),
                now.hour * 60 + now.minute,
            )
        } else {
            null
        }
        if (change == null) {
            alarmManager.cancel(pending)
            return
        }
        val trigger = now.withSecond(0).withNano(0).plusMinutes(change.minutesFromNow.toLong())
        val triggerAt = trigger.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        AlarmScheduler.scheduleAt(context, triggerAt, pending)
    }
}
