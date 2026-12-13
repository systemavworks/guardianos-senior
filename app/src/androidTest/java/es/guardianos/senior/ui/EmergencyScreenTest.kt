package es.guardianos.senior.ui

import androidx.compose.ui.test.advanceEventTime
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import es.guardianos.senior.core.emergency.EmergencyCallRoute
import es.guardianos.senior.core.emergency.EmergencyContact
import es.guardianos.senior.core.emergency.EmergencyPlan
import es.guardianos.senior.service.EmergencyKind
import es.guardianos.senior.service.EmergencyReport
import es.guardianos.senior.ui.theme.GuardianOSSeniorTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * La pantalla de emergencia es la que decide si el mayor recibe ayuda: tiene que ofrecer siempre una
 * salida ("ESTOY BIEN") y contar la verdad de lo que ha pasado (a quien se aviso y si el 112 se ha
 * abierto), sin prometer mensajes que no han salido.
 */
class EmergencyScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private fun setContent(phase: Phase, onCancel: () -> Unit = {}, onClose: () -> Unit = {}) {
        compose.setContent {
            GuardianOSSeniorTheme {
                EmergencyContent(
                    kind = EmergencyKind.PERSONAL,
                    phase = phase,
                    onCancel = onCancel,
                    onClose = onClose,
                )
            }
        }
    }

    @Test
    fun laCuentaAtrasEnseñaElTiempoYUnaSalida() {
        setContent(Phase.Countdown(secondsLeft = 12))

        compose.onNodeWithText("EMERGENCIA").assertIsDisplayed()
        compose.onNodeWithText("12").assertIsDisplayed()
        compose.onNodeWithText("ESTOY BIEN").assertIsDisplayed()
    }

    @Test
    fun elBotonVerdeParaLaEmergencia() {
        var cancelled = false
        setContent(Phase.Countdown(secondsLeft = 3), onCancel = { cancelled = true })

        // El boton tiene el mismo "press guard" que el resto: hay que mantener el dedo.
        compose.onNodeWithText("ESTOY BIEN").performTouchInput {
            down(center)
            advanceEventTime(200)
            up()
        }
        compose.waitForIdle()

        assertTrue(cancelled)
    }

    @Test
    fun elParteDiceAQuienSeHaAvisadoYQueLlama() {
        val plan = EmergencyPlan(
            smsTargets = listOf(EmergencyContact("Ana", "600112233")),
            call = EmergencyCallRoute.DIRECT_CALL,
        )
        val report = EmergencyReport(
            kind = EmergencyKind.PERSONAL,
            plan = plan,
            sentTo = listOf("Ana"),
            callStarted = true,
        )
        setContent(Phase.Done(report, callStarted = true))

        compose.onNodeWithText("Avisados por mensaje: Ana.").assertIsDisplayed()
        compose.onNodeWithText("Llamando al 112.").assertIsDisplayed()
    }

    @Test
    fun siElServicioYaAvisoNoSeDiceQueNoHayFamilia() {
        val report = EmergencyReport(
            kind = EmergencyKind.FALL,
            plan = EmergencyPlan(
                smsTargets = listOf(EmergencyContact("Ana", "600112233")),
                call = EmergencyCallRoute.DIRECT_CALL,
            ),
            alreadyNotified = true,
        )
        setContent(Phase.Done(report, callStarted = false))

        compose.onNodeWithText("La familia ya está avisada por mensaje.").assertIsDisplayed()
        compose.onNodeWithText("No hay familia configurada para avisar por mensaje.")
            .assertDoesNotExist()
    }

    @Test
    fun sinPermisoDeSmsLoDiceEnVezDeFingir() {
        val report = EmergencyReport(
            kind = EmergencyKind.FALL,
            plan = EmergencyPlan(smsPermissionMissing = true, call = EmergencyCallRoute.DIRECT_CALL),
            callStarted = false,
        )
        setContent(Phase.Done(report, callStarted = false))

        compose.onNodeWithText("No he podido avisar por mensaje: falta el permiso de SMS.")
            .assertIsDisplayed()
        compose.onNodeWithText("No he podido abrir la llamada. Marca el 112 tú mismo.")
            .assertIsDisplayed()
    }
}
