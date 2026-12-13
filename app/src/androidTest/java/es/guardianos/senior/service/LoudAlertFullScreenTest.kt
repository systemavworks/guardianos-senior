package es.guardianos.senior.service

import android.Manifest
import android.app.Instrumentation
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * El aviso de la pastilla tiene que poder abrirse solo con el movil bloqueado.
 *
 * Desde Android 10 un receptor no puede lanzar una actividad desde segundo plano, asi que la unica
 * via que queda es `fullScreenIntent`. Si esto se rompe, el mayor se queda mirando una notificacion
 * que no sabe tocar.
 */
@RunWith(AndroidJUnit4::class)
class LoudAlertFullScreenTest {

    private lateinit var context: Context
    private lateinit var manager: NotificationManager

    @Before
    fun setUp() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        context = instrumentation.targetContext
        manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        LoudNotificationHelper.initChannel(context)
        grantNotifications(instrumentation)
    }

    @Test
    fun elAvisoDeUnRecordatorioTraePantallaCompleta() {
        val type = "test_fullscreen"
        val prompt = ReminderCoordinator.reminderPromptIntent(
            context = context,
            reminderId = "recordatorio_1",
            title = "RECUERDO: Medicación",
            message = "Tomar la pastilla",
        )

        LoudNotificationHelper.sendLoudAlert(
            context = context,
            title = "RECUERDO: Medicación",
            message = "Tomar la pastilla",
            type = type,
            fullScreenIntent = prompt,
        )

        val posted = await(type.hashCode())
        assertNotNull("no se llego a publicar el aviso", posted)
        val notification = posted!!
        assertNotNull(
            "sin fullScreenIntent la pantalla no se abre con el movil bloqueado",
            notification.fullScreenIntent,
        )
        assertEquals(Notification.CATEGORY_ALARM, notification.category)
        assertNotNull("tocar el aviso tiene que abrir la confirmacion", notification.contentIntent)
        assertEquals(context.packageName, notification.fullScreenIntent!!.creatorPackage)
        manager.cancel(type.hashCode())
    }

    @Test
    fun elAvisoDelModoTranquiloTambienSeAbreSinSonar() {
        val type = "test_quiet_fullscreen"
        val prompt = ReminderCoordinator.reminderPromptIntent(
            context = context,
            reminderId = "recordatorio_2",
            title = "RECUERDO: Comida",
            message = "Comer",
        )

        LoudNotificationHelper.sendLoudAlert(
            context = context,
            title = "RECUERDO: Comida",
            message = "Comer",
            type = type,
            silent = true,
            fullScreenIntent = prompt,
        )

        val posted = await(type.hashCode())
        assertNotNull(posted)
        assertNotNull("en modo tranquilo el aviso se ve aunque no suene", posted!!.fullScreenIntent)
        manager.cancel(type.hashCode())
    }

    @Test
    fun unAvisoSinPantallaCompletaNoSeInventaUna() {
        val type = "test_no_fullscreen"

        LoudNotificationHelper.sendLoudAlert(
            context = context,
            title = "LISTA DE COMPRA",
            message = "Recuerda comprar pan",
            type = type,
        )

        val posted = await(type.hashCode())
        assertNotNull(posted)
        assertNull(posted!!.fullScreenIntent)
        manager.cancel(type.hashCode())
    }

    private fun await(id: Int, timeoutMs: Long = 5_000): Notification? {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val found = manager.activeNotifications.firstOrNull { it.id == id }
            if (found != null) return found.notification
            Thread.sleep(50)
        }
        return null
    }

    /**
     * Desde Android 13 no se publica nada sin POST_NOTIFICATIONS. En un movil de verdad lo concede la
     * familia; en el emulador se da por shell para que el test no dependa de tocar la pantalla.
     */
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
