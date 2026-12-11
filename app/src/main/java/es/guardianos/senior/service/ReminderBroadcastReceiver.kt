package es.guardianos.senior.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ReminderBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val (reminderId, title, message) = ReminderCoordinator.parseReminderIntent(intent)
        val appContext = context.applicationContext
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                // En una ventana del modo tranquilo el aviso se ve pero no se oye.
                val quiet = QuietHoursManager.isQuietNow(appContext)
                LoudNotificationHelper.sendLoudAlert(
                    context = appContext,
                    title = if (title.isBlank()) "RECORDATORIO" else title,
                    message = if (message.isBlank()) "Tienes una tarea pendiente" else message,
                    type = "exact_reminder_$reminderId",
                    silent = quiet,
                )
                if (!quiet) {
                    CompanionSpeaker.initialize(appContext)
                    CompanionSpeaker.speak(message.ifBlank { "Tienes un recordatorio pendiente" })
                }

                appContext.startActivity(
                    ReminderCoordinator.reminderPromptIntent(
                        context = appContext,
                        reminderId = reminderId,
                        title = title.ifBlank { "RECORDATORIO" },
                        message = message.ifBlank { "Tienes una tarea pendiente" }
                    )
                )
            } finally {
                pending.finish()
            }
        }
    }
}
