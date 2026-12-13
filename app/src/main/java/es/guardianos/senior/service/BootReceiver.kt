package es.guardianos.senior.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import es.guardianos.senior.data.PreferencesManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Vuelve a programar los recordatorios cuando el movil arranca o la app se actualiza. Antes solo
 * escuchaba BOOT_COMPLETED, asi que tras cada actualizacion los avisos se quedaban sin alarma.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            // Arranque antes de desbloquear: la base de datos (almacenamiento cifrado) todavia no
            // esta disponible, asi que solo se preparan los canales de notificacion.
            Intent.ACTION_LOCKED_BOOT_COMPLETED -> LoudNotificationHelper.initChannel(context)

            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                val appContext = context.applicationContext
                LoudNotificationHelper.initChannel(appContext)
                CompanionSpeaker.initialize(appContext)
                val pending = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        MemoryReminderWorker.rescheduleAll(appContext)
                        // Las alarmas del modo tranquilo tambien se pierden al apagar el movil.
                        QuietHoursManager.sync(appContext)
                        // Y la vigilancia de caidas: si estaba encendida, se vuelve a encender. Un
                        // mayor que reinicia el movil no puede quedarse sin proteccion sin saberlo.
                        if (PreferencesManager.fallWatchEnabledNow(appContext)) {
                            runCatching {
                                ContextCompat.startForegroundService(
                                    appContext,
                                    Intent(appContext, FallDetectionService::class.java),
                                )
                            }
                        }
                    } catch (e: Exception) {
                        // Un fallo al reprogramar no debe tumbar el receptor.
                        android.util.Log.w("BootReceiver", "No se pudieron reprogramar los recordatorios", e)
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }
}
