package es.guardianos.senior.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import androidx.work.*
import es.guardianos.senior.core.reminders.NextOccurrence
import es.guardianos.senior.core.reminders.ReminderSpec
import es.guardianos.senior.data.*
import es.guardianos.senior.data.SeniorDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

class MemoryReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val db = SeniorDatabase.getInstance(applicationContext)
        val dao = db.reminderDao()
        val now = LocalDateTime.now()
        val nowMinute = now.hour * 60 + now.minute
        val today = ReminderCoordinator.todayIsoDate()
        val dayIndex = ReminderCoordinator.dayIndexMondayFirst()

        // Modo tranquilo: el aviso sigue apareciendo, pero ni suena ni habla (misa, medico, siesta).
        val quiet = QuietHoursManager.isQuietNow(applicationContext)

        // Red de seguridad de la alarma exacta: tambien coge los avisos que se quedaron sin sonar
        // (el movil estaba apagado, se cerro la app a la fuerza). Con el retraso acotado, no todos.
        val dueReminders = dao.getDueReminders(nowMinute, CATCH_UP_MINUTES, dayIndex, today)
        dueReminders.forEach { reminder ->
            val title = "RECUERDO: ${reminder.type.label}"
            val message = lateMessage(reminder, nowMinute)
            val prompt = ReminderCoordinator.reminderPromptIntent(
                context = applicationContext,
                reminderId = reminder.id,
                title = title,
                message = message
            )

            LoudNotificationHelper.sendLoudAlert(
                context = applicationContext,
                title = title,
                message = message,
                type = "reminder_${reminder.id}",
                silent = quiet,
                fullScreenIntent = prompt,
            )
            if (!quiet) {
                CompanionSpeaker.initialize(applicationContext)
                CompanionSpeaker.speak(message)
            }
            dao.markTriggeredToday(reminder.id, today)
            // Si el aviso lo ha salvado este chequeo, la alarma de mañana tambien falta: se repone.
            scheduleExact(applicationContext, reminder)
            
            // Reorientación temporal si es Alzheimer
            if (reminder.type == ReminderType.REORIENTATION) {
                val orientation = LocalDateTime.now().format(
                    DateTimeFormatter.ofPattern("EEEE d MMMM, HH:mm", Locale("es", "ES"))
                )
                LoudNotificationHelper.sendLoudAlert(
                    context = applicationContext,
                    title = "HORA ACTUAL",
                    message = "Ahora mismo es $orientation",
                    type = "time_check"
                )
                if (!quiet) CompanionSpeaker.speak("Orientacion temporal. Ahora mismo es $orientation")
            }
        }

        // Aviso diario de lista de compra (18:00) si hay pendientes.
        if (now.hour == 18 && now.minute in 0..14) {
            val digestAlreadySent = db.auditDao().countByTypeAndDetails("SHOPPING_DIGEST", today) > 0
            if (!digestAlreadySent) {
                val pendingShopping = db.shoppingDao().getPendingNow(3)
                if (pendingShopping.isNotEmpty()) {
                    val itemsText = pendingShopping.joinToString(", ") { it.name }
                    val shoppingMessage = "Recuerda comprar: $itemsText"
                    LoudNotificationHelper.sendLoudAlert(
                        context = applicationContext,
                        title = "LISTA DE COMPRA",
                        message = shoppingMessage,
                        type = "shopping_digest",
                        silent = quiet,
                    )
                    if (!quiet) CompanionSpeaker.speak(shoppingMessage)
                    db.auditDao().insert(
                        AuditLogEntity(
                            type = "SHOPPING_DIGEST",
                            details = today,
                            location = null,
                            confirmed = true
                        )
                    )
                }
            }
        }

        Result.success()
    }

    /**
     * Si el aviso se coge con retraso (el movil estaba apagado, la alarma se perdio), el mayor tiene
     * que entender por que le avisan de la pastilla de las 9 a las 10 y no pensar que la app se ha
     * vuelto loca.
     */
    private fun lateMessage(reminder: ReminderEntity, nowMinute: Int): String {
        val lateMinutes = nowMinute - (reminder.hour * 60 + reminder.minute)
        if (lateMinutes < LATE_MARKER_MINUTES) return reminder.content
        return String.format(
            Locale.getDefault(),
            "Pendiente desde las %02d:%02d. %s",
            reminder.hour,
            reminder.minute,
            reminder.content,
        )
    }

    companion object {
        /** Un aviso perdido se recupera si no han pasado mas de estos minutos. */
        private const val CATCH_UP_MINUTES = 90

        /** Retraso a partir del cual el aviso dice desde que hora estaba pendiente. */
        private const val LATE_MARKER_MINUTES = 10

        fun scheduleDaily(context: Context) {
            // Sin "bateria no baja": justo cuando queda poca bateria es cuando mas falta hace que el
            // aviso de la pastilla siga sonando.
            val workRequest = PeriodicWorkRequestBuilder<MemoryReminderWorker>(
                15, TimeUnit.MINUTES // Chequea cada 15min
            ).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "daily_reminders",
                ExistingPeriodicWorkPolicy.KEEP,
                workRequest
            )
        }

        /**
         * Deja programada la proxima vez que toca este aviso. Devuelve true si la alarma es exacta.
         *
         * Se llama al crear o editar el aviso, al arrancar el movil y, sobre todo, cada vez que el
         * aviso suena: una alarma del sistema es de un solo uso, asi que sin reponerla aqui un aviso
         * diario sonaba una vez y no volvia hasta reiniciar el movil.
         */
        fun scheduleExact(context: Context, reminder: ReminderEntity): Boolean {
            val next = NextOccurrence.next(reminder.toSpec(), LocalDateTime.now()) ?: return false
            val triggerAt = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val title = "RECUERDO: ${reminder.type.label}"
            val message = reminder.content
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                reminder.id.hashCode(),
                ReminderCoordinator.reminderAlarmIntent(context, reminder.id, title, message),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            return AlarmScheduler.scheduleAt(context, triggerAt, pendingIntent)
        }

        /** Traduce la fila guardada a la regla pura que calcula la proxima ocurrencia. */
        private fun ReminderEntity.toSpec(): ReminderSpec = ReminderSpec(
            hour = hour,
            minute = minute,
            daysOfWeek = daysOfWeek,
            onDate = onDate?.let { raw -> runCatching { LocalDate.parse(raw) }.getOrNull() },
        )

        /**
         * Tras un arranque o una actualizacion: vuelve a poner la alarma de cada recordatorio y el
         * chequeo periodico de cada 15 minutos (las alarmas se pierden al reiniciar y al actualizar).
         */
        suspend fun rescheduleAll(context: Context) {
            val dao = SeniorDatabase.getInstance(context).reminderDao()
            dao.getAllOnce()
                .filter { reminder ->
                    reminder.onDate != null ||
                        (reminder.recurring && reminder.daysOfWeek.contains('1'))
                }
                .forEach { reminder -> scheduleExact(context, reminder) }
            scheduleDaily(context)
        }

        /** Quita la alarma de un recordatorio borrado (antes seguia sonando). */
        fun cancel(context: Context, reminder: ReminderEntity) {
            val intent = ReminderCoordinator.reminderAlarmIntent(context, reminder.id, "", "")
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                reminder.id.hashCode(),
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            ) ?: return
            (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }
}
