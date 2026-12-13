package es.guardianos.senior.core.emergency

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Aviso de emergencia: a quien se avisa, como se llega al 112 y que se le cuenta a la familia. Los
 * casos que importan son los tristes: sin permiso, sin GPS, sin familia configurada.
 */
class EmergencyEscalationTest {

    private val hija = EmergencyContact(name = "Ana", phone = "+34 600 11 22 33")
    private val hijo = EmergencyContact(name = "Luis", phone = "600 44 55 66")
    private val vecino = EmergencyContact(name = "Marta", phone = "965 12 34 56")
    private val zona = ZoneId.of("Europe/Madrid")
    private val cuando = Instant.parse("2026-12-13T17:04:00Z")

    @Test
    fun `solo se avisa a quien la familia ha marcado`() {
        val plan = EmergencyEscalation.plan(
            contacts = listOf(hija, vecino.copy(notifyInEmergency = false)),
            canSendSms = true,
            call = CallCapability.DIRECT_CALL,
        )

        assertEquals(listOf("Ana"), plan.targetNames)
    }

    @Test
    fun `un telefono vacio o roto no recibe nada`() {
        val plan = EmergencyEscalation.plan(
            contacts = listOf(
                hija.copy(phone = "   "),
                hijo.copy(phone = "1"),
                vecino.copy(phone = ""),
                hija,
            ),
            canSendSms = true,
            call = CallCapability.DIRECT_CALL,
        )

        assertEquals(listOf("Ana"), plan.targetNames)
    }

    @Test
    fun `el mismo telefono repetido recibe un solo aviso`() {
        val plan = EmergencyEscalation.plan(
            contacts = listOf(hija, hija.copy(name = "Ana (movil nuevo)", phone = "34600112233")),
            canSendSms = true,
            call = CallCapability.DIRECT_CALL,
        )

        assertEquals(1, plan.smsTargets.size)
    }

    @Test
    fun `sin permiso de sms no se promete ningun aviso`() {
        val plan = EmergencyEscalation.plan(
            contacts = listOf(hija, hijo),
            canSendSms = false,
            call = CallCapability.DIRECT_CALL,
        )

        assertTrue(plan.smsTargets.isEmpty())
        assertTrue(plan.smsPermissionMissing)
        assertFalse(plan.anyoneToNotify)
    }

    @Test
    fun `sin permiso de llamada se abre el marcador`() {
        val plan = EmergencyEscalation.plan(
            contacts = listOf(hija),
            canSendSms = true,
            call = CallCapability.DIALER_ONLY,
        )

        assertEquals(EmergencyCallRoute.OPEN_DIALER, plan.call)
    }

    @Test
    fun `una tablet sin telefonia no finge que llama`() {
        val plan = EmergencyEscalation.plan(
            contacts = listOf(hija),
            canSendSms = true,
            call = CallCapability.NO_TELEPHONY,
        )

        assertEquals(EmergencyCallRoute.NONE, plan.call)
    }

    @Test
    fun `sin familia la llamada al 112 sigue en pie`() {
        val plan = EmergencyEscalation.plan(
            contacts = emptyList(),
            canSendSms = true,
            call = CallCapability.DIRECT_CALL,
        )

        assertFalse(plan.anyoneToNotify)
        assertFalse(plan.smsPermissionMissing)
        assertEquals(EmergencyCallRoute.DIRECT_CALL, plan.call)
    }

    @Test
    fun `el sms cuenta la hora la direccion y que se llama al 112`() {
        val plan = EmergencyEscalation.plan(listOf(hija), true, CallCapability.DIRECT_CALL)
        val cuerpo = EmergencyEscalation.smsBody(
            at = cuando,
            zone = zona,
            place = EmergencyPlace(
                label = "Calle Mayor 3, Madrid",
                mapsUrl = "https://maps.google.com/?q=40.41,-3.70",
            ),
            plan = plan,
        )

        assertTrue(cuerpo.contains("13/12 18:04"))
        assertTrue(cuerpo.contains("Calle Mayor 3, Madrid"))
        assertTrue(cuerpo.contains("https://maps.google.com/?q=40.41,-3.70"))
        assertTrue(cuerpo.contains("Se esta llamando al 112"))
        assertFalse(cuerpo.contains("Sin ubicacion"))
    }

    @Test
    fun `sin ubicacion el sms lo dice en vez de inventarla`() {
        val plan = EmergencyEscalation.plan(listOf(hija), true, CallCapability.DIRECT_CALL)
        val cuerpo = EmergencyEscalation.smsBody(cuando, zona, place = null, plan = plan)

        assertTrue(cuerpo.contains("Sin ubicacion"))
        assertFalse(cuerpo.contains("Mapa:"))
    }

    @Test
    fun `con solo el mapa el sms no se inventa una calle`() {
        val plan = EmergencyEscalation.plan(listOf(hija), true, CallCapability.DIRECT_CALL)
        val cuerpo = EmergencyEscalation.smsBody(
            cuando,
            zona,
            EmergencyPlace(label = "  ", mapsUrl = "https://maps.google.com/?q=1,2"),
            plan,
        )

        assertTrue(cuerpo.contains("Mapa: https://maps.google.com/?q=1,2"))
        assertFalse(cuerpo.contains("Esta en"))
    }

    @Test
    fun `si solo se abre el marcador el sms pide que se llame`() {
        val plan = EmergencyEscalation.plan(listOf(hija), true, CallCapability.DIALER_ONLY)
        val cuerpo = EmergencyEscalation.smsBody(cuando, zona, place = null, plan = plan)

        assertTrue(cuerpo.contains("Se ha abierto el marcador del 112"))
    }

    @Test
    fun `si el movil no puede llamar la familia tiene que hacerlo`() {
        val plan = EmergencyEscalation.plan(listOf(hija), true, CallCapability.NO_TELEPHONY)
        val cuerpo = EmergencyEscalation.smsBody(cuando, zona, place = null, plan = plan)

        assertTrue(cuerpo.contains("llamad vosotros"))
    }

    @Test
    fun `el aviso hablado cambia con los segundos que quedan`() {
        assertTrue(EmergencyEscalation.spokenPrompt(12).contains("Quedan 12 segundos"))
        assertTrue(EmergencyEscalation.spokenPrompt(1).contains("Queda 1 segundo"))
    }

    @Test
    fun `el resumen hablado dice a cuantos ha avisado y que pasa con el 112`() {
        assertTrue(
            EmergencyEscalation.spokenOutcome(listOf("Ana"), EmergencyCallRoute.DIRECT_CALL)
                .contains("He avisado a Ana")
        )
        assertTrue(
            EmergencyEscalation.spokenOutcome(listOf("Ana", "Luis"), EmergencyCallRoute.OPEN_DIALER)
                .contains("2 familiares")
        )
        assertTrue(
            EmergencyEscalation.spokenOutcome(emptyList(), EmergencyCallRoute.NONE)
                .contains("Pide ayuda en voz alta")
        )
    }
}
