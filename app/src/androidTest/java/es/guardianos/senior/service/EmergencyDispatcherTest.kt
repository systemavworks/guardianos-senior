package es.guardianos.senior.service

import android.Manifest
import android.content.Context
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import es.guardianos.senior.core.emergency.EmergencyCallRoute
import es.guardianos.senior.data.CaregiverEntity
import es.guardianos.senior.data.SeniorDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * El plan de emergencia sale de la pestaña Familia: solo se avisa a quien la familia ha marcado y
 * tenga un telefono marcable. Antes `notifyFallDetection` existia en la base y no lo leia nadie, asi
 * que la casilla no avisaba de nada.
 */
@RunWith(AndroidJUnit4::class)
class EmergencyDispatcherTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        context = instrumentation.targetContext
        // Sin permiso de SMS el plan sale vacio a proposito: para probar a quien se avisa, se concede
        // por shell como en el resto de tests (en un movil de verdad lo da la familia).
        runCatching {
            val descriptor = instrumentation.uiAutomation.executeShellCommand(
                "pm grant ${context.packageName} ${Manifest.permission.SEND_SMS}"
            )
            ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
        }
    }

    @After
    fun tearDown() = runBlocking {
        val dao = SeniorDatabase.getInstance(context).caregiverDao()
        dao.deleteById(ID)
        dao.deleteById("$ID-off")
    }

    @Test
    fun soloSeAvisaAlContactoMarcado() = runBlocking {
        val dao = SeniorDatabase.getInstance(context).caregiverDao()
        dao.upsert(
            CaregiverEntity(
                id = ID,
                name = "Ana",
                phone = "600112233",
                notifyFallDetection = true,
                isPrimary = false,
            )
        )
        dao.upsert(
            CaregiverEntity(
                id = "$ID-off",
                name = "Luis",
                phone = "600445566",
                notifyFallDetection = false,
                isPrimary = false,
            )
        )

        val plan = EmergencyDispatcher.plan(context)

        assertTrue(plan.targetNames.contains("Ana"))
        assertFalse(plan.targetNames.contains("Luis"))
    }

    @Test
    fun desmarcarLaCasillaDejaDeAvisar() = runBlocking {
        val dao = SeniorDatabase.getInstance(context).caregiverDao()
        dao.upsert(
            CaregiverEntity(
                id = ID,
                name = "Ana",
                phone = "600112233",
                notifyFallDetection = false,
                isPrimary = false,
            )
        )

        val plan = EmergencyDispatcher.plan(context)

        assertFalse(plan.targetNames.contains("Ana"))
    }

    @Test
    fun sinFamiliaElPlanSiguePudiendoLlamarAl112() = runBlocking {
        val plan = EmergencyDispatcher.plan(context)

        // En un emulador con telefonia la ruta nunca es NONE; en una tablet sin telefono, si.
        if (EmergencyDispatcher.callCapability(context) !=
            es.guardianos.senior.core.emergency.CallCapability.NO_TELEPHONY
        ) {
            assertTrue(plan.call != EmergencyCallRoute.NONE)
        }
        assertTrue(plan.smsTargets.none { it.name == "Ana" })
    }

    private companion object {
        const val ID = "test-emergency"
    }
}
