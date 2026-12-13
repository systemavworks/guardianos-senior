package es.guardianos.senior.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import es.guardianos.senior.data.SeniorDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Ha llegado la hora de un aviso.
 *
 * Aqui se arreglan las dos cosas que rompian el producto:
 *
 * - La pantalla de confirmacion se pide como notificacion a pantalla completa. Un receptor no puede
 *   abrir una actividad desde segundo plano (Android 10+ lo bloquea en silencio), asi que el aviso
 *   se quedaba en una notificacion que habia que tocar con el movil bloqueado delante.
 * - Al terminar se deja programada la ocurrencia siguiente. Una alarma es de un solo uso: sin esto,
 *   un aviso diario sonaba una vez y no volvia a sonar hasta reiniciar el movil.
 */
class ReminderBroadcastReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val (reminderId, title, message) = ReminderCoordinator.parseReminderIntent(intent)
        val appContext = context.applicationContext
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val safeTitle = title.ifBlank { "RECORDATORIO" }
                val safeMessage = message.ifBlank { "Tienes una tarea pendiente" }
                val prompt = ReminderCoordinator.reminderPromptIntent(
                    context = appContext,
                    reminderId = reminderId,
                    title = safeTitle,
                    message = safeMessage
                )
                // En una ventana del modo tranquilo el aviso se ve pero no se oye.
                val quiet = QuietHoursManager.isQuietNow(appContext)
                LoudNotificationHelper.sendLoudAlert(
                    context = appContext,
                    title = safeTitle,
                    message = safeMessage,
                    type = "exact_reminder_$reminderId",
                    silent = quiet,
                    fullScreenIntent = prompt,
                )
                if (!quiet) {
                    CompanionSpeaker.initialize(appContext)
                    CompanionSpeaker.speak(safeMessage)
                }
                rescheduleNext(appContext, reminderId)
            } finally {
                pending.finish()
            }
        }
    }

    /** Marca la de hoy como avisada y deja puesta la siguiente. */
    private suspend fun rescheduleNext(context: Context, reminderId: String) {
        if (reminderId.isBlank()) return
        try {
            val dao = SeniorDatabase.getInstance(context).reminderDao()
            val reminder = dao.getById(reminderId) ?: return
            dao.markTriggeredToday(reminderId, ReminderCoordinator.todayIsoDate())
            MemoryReminderWorker.scheduleExact(context, reminder)
        } catch (e: Exception) {
            // Un fallo al reprogramar no puede tumbar el aviso que ya se ha dado.
            Log.w(TAG, "No se pudo dejar programado el aviso siguiente", e)
        }
    }

    private companion object {
        const val TAG = "ReminderReceiver"
    }
}
