package es.guardianos.senior.service
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Build
import androidx.core.app.NotificationCompat
import es.guardianos.senior.R
import es.guardianos.senior.ui.MainActivity

/**
 * Avisos importantes del movil.
 *
 * Hay dos canales: el ruidoso de siempre (suena aunque el movil este en silencio, porque usa el
 * volumen de alarma) y uno callado para el modo tranquilo. Durante una ventana de silencio el aviso
 * sigue apareciendo en pantalla, pero no suena: el mayor esta en misa o en el medico y no debe
 * escucharse una alarma. La voz tampoco habla en ese rato (lo decide quien manda el aviso).
 */
object LoudNotificationHelper {
    private const val CHANNEL_ID = "loud_alerts"
    private const val QUIET_CHANNEL_ID = "quiet_alerts"

    fun sendLoudAlert(context: Context, title: String, message: String, type: String, silent: Boolean = false) {
        if (!silent) {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && audioManager.isWiredHeadsetOn) {
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
            }
        }

        val builder = NotificationCompat.Builder(
            context,
            if (silent) QUIET_CHANNEL_ID else CHANNEL_ID
        )
            .setSmallIcon(R.drawable.ic_emergency)
            .setContentTitle(title)
            .setContentText(message)
            .setContentIntent(PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))

        if (silent) {
            builder
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setSilent(true)
        } else {
            builder
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setSound(android.provider.Settings.System.DEFAULT_ALARM_ALERT_URI)
                .setVibrate(longArrayOf(0, 1000, 500, 1000, 500, 1000))
        }

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(type.hashCode(), builder.build())
    }

    fun initChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(CHANNEL_ID, "Alertas Ruidosas", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(android.provider.Settings.System.DEFAULT_ALARM_ALERT_URI, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 1000, 500, 1000)
            }
            val quietChannel = NotificationChannel(
                QUIET_CHANNEL_ID,
                "Avisos en modo tranquilo",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Recordatorios que aparecen sin sonido durante las horas de silencio"
                setSound(null, null)
                enableVibration(false)
            }
            manager.createNotificationChannel(channel)
            manager.createNotificationChannel(quietChannel)
        }
    }
}
