package es.guardianos.senior.service

import android.Manifest
import android.app.Instrumentation
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import es.guardianos.senior.data.ReminderEntity
import es.guardianos.senior.data.ReminderType
import es.guardianos.senior.data.SeniorDatabase
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime

/**
 * El aviso de las 9:00 tiene que dejar puesto el de mañana.
 *
 * Antes la alarma se consumia al sonar y no se volvia a programar: la pastilla sonaba un dia y
 * nunca mas. Este test dispara el receptor de verdad y comprueba las dos mitades: que el aviso sale
 * con pantalla completa y que queda una alarma pendiente para la ocurrencia siguiente.
 */
@RunWith(AndroidJUnit4::class)
class ReminderReceiverTest {

    private lateinit var context: Context
    private lateinit var manager: NotificationManager

    private val reminderId = "receiver_test"
    private val notificationId get() = "exact_reminder_$reminderId".hashCode()

    @Before
    fun setUp() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        context = instrumentation.targetContext
        manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        LoudNotificationHelper.initChannel(context)
        grantNotifications(instrumentation)
    }

    @After
    fun tearDown() = runBlocking {
        manager.cancel(notificationId)
        val dao = SeniorDatabase.getInstance(context).reminderDao()
        dao.getById(reminderId)?.let { reminder -> MemoryReminderWorker.cancel(context, reminder) }
        dao.deleteById(reminderId)
    }

    @Test
    fun alDispararSeQuedaProgramadaLaSiguienteOcurrencia() = runBlocking {
        val dao = SeniorDatabase.getInstance(context).reminderDao()
        // Un minuto antes de ahora: la proxima vez que toca este aviso ya es mañana.
        val justBefore = LocalDateTime.now().minusMinutes(1)
        val reminder = ReminderEntity(
            id = reminderId,
            type = ReminderType.MEDICATION,
            content = "Tomar la pastilla",
            hour = justBefore.hour,
            minute = justBefore.minute,
            daysOfWeek = "1111111",
        )
        dao.insert(reminder)
        MemoryReminderWorker.cancel(context, reminder)

        context.sendBroadcast(
            ReminderCoordinator.reminderAlarmIntent(
                context = context,
                reminderId = reminderId,
                title = "RECUERDO: Medicación",
                message = "Tomar la pastilla",
            )
        )

        val posted = await(notificationId)
        assertNotNull("el receptor no publico el aviso", posted)
        assertNotNull(
            "el aviso tiene que poder abrirse a pantalla completa",
            posted!!.fullScreenIntent,
        )

        waitUntil { dao.getById(reminderId)?.lastTriggeredDate == ReminderCoordinator.todayIsoDate() }
        assertEquals(
            "la ocurrencia de hoy tiene que quedar marcada como avisada",
            ReminderCoordinator.todayIsoDate(),
            dao.getById(reminderId)?.lastTriggeredDate,
        )
        assertNotNull(
            "tiene que quedar programada la ocurrencia siguiente",
            PendingIntent.getBroadcast(
                context,
                reminderId.hashCode(),
                ReminderCoordinator.reminderAlarmIntent(context, reminderId, "", ""),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            ),
        )
    }

    private suspend fun await(id: Int, timeoutMs: Long = 10_000): Notification? {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            manager.activeNotifications.firstOrNull { it.id == id }?.let { return it.notification }
            delay(100)
        }
        return null
    }

    private suspend fun waitUntil(timeoutMs: Long = 5_000, check: suspend () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (check()) return
            delay(100)
        }
    }

    private fun grantNotifications(instrumentation: Instrumentation) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        runCatching {
            val descriptor = instrumentation.uiAutomation.executeShellCommand(
                "pm grant ${context.packageName} ${Manifest.permission.POST_NOTIFICATIONS}"
            )
            ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
        }
    }
}
