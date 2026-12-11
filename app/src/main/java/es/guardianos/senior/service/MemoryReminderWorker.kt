package es.guardianos.senior.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import androidx.work.*
import es.guardianos.senior.data.*
import es.guardianos.senior.data.SeniorDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

class MemoryReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val db = SeniorDatabase.getInstance(applicationContext)
        val dao = db.reminderDao()
        val now = Calendar.getInstance()
        val currentHour = now.get(Calendar.HOUR_OF_DAY)
        val currentMin = now.get(Calendar.MINUTE)
        val today = ReminderCoordinator.todayIsoDate()
        val dayIndex = ReminderCoordinator.dayIndexMondayFirst()

        val dueReminders = dao.getPendingReminders(currentHour, currentMin, dayIndex, today)
        dueReminders.forEach { reminder ->
            val title = "RECUERDO: ${reminder.type.label}"
            val message = reminder.content

            LoudNotificationHelper.sendLoudAlert(
                context = applicationContext,
                title = title,
                message = message,
                type = "reminder_${reminder.id}"
            )
            CompanionSpeaker.initialize(applicationContext)
            CompanionSpeaker.speak(message)
            dao.markTriggeredToday(reminder.id, today)

            applicationContext.startActivity(
                ReminderCoordinator.reminderPromptIntent(
                    context = applicationContext,
                    reminderId = reminder.id,
                    title = title,
                    message = message
                )
            )
            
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
                CompanionSpeaker.speak("Orientacion temporal. Ahora mismo es $orientation")
            }
        }

        // Aviso diario de lista de compra (18:00) si hay pendientes.
        if (currentHour == 18 && currentMin in 0..14) {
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
                        type = "shopping_digest"
                    )
                    CompanionSpeaker.speak(shoppingMessage)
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

    companion object {
        fun scheduleDaily(context: Context) {
            val workRequest = PeriodicWorkRequestBuilder<MemoryReminderWorker>(
                15, TimeUnit.MINUTES // Chequea cada 15min
            )
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "daily_reminders",
                ExistingPeriodicWorkPolicy.KEEP,
                workRequest
            )
        }

        fun scheduleExact(context: Context, reminder: ReminderEntity): Boolean {
            val title = "RECUERDO: ${reminder.type.label}"
            val message = reminder.content
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                reminder.id.hashCode(),
                ReminderCoordinator.reminderAlarmIntent(context, reminder.id, title, message),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            // A la hora exacta, sin segundos ni milisegundos heredados del momento del alta.
            val triggerTime = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, reminder.hour)
                set(Calendar.MINUTE, reminder.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (before(Calendar.getInstance())) add(Calendar.DATE, 1)
            }.timeInMillis
            return AlarmScheduler.scheduleAt(context, triggerTime, pendingIntent)
        }

        /**
         * Tras un arranque o una actualizacion: vuelve a poner la alarma de cada recordatorio y el
         * chequeo periodico de cada 15 minutos (las alarmas se pierden al reiniciar y al actualizar).
         */
        suspend fun rescheduleAll(context: Context) {
            val dao = SeniorDatabase.getInstance(context).reminderDao()
            dao.getAllOnce()
                .filter { it.recurring && it.daysOfWeek.contains('1') }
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
