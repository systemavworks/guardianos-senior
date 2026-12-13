package es.guardianos.senior.core.emergency

import es.guardianos.senior.core.calls.CallGuard
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Una persona a la que se puede avisar cuando el mayor pide ayuda. */
data class EmergencyContact(
    val name: String,
    val phone: String,
    /** La familia ha marcado que a esta persona se la avise en una emergencia. */
    val notifyInEmergency: Boolean = true,
)

/**
 * Como de facil es llegar al 112 desde este movil.
 *
 * No es lo mismo tener el permiso de llamada que solo poder abrir el marcador: en una emergencia el
 * mayor puede no ser capaz de pulsar "llamar" en la pantalla del telefono, asi que la diferencia se
 * dice en voz alta y en el SMS a la familia, en vez de fingir que se ha llamado.
 */
enum class CallCapability {
    /** Permiso CALL_PHONE concedido: se marca sin preguntar. */
    DIRECT_CALL,

    /** Sin permiso de llamada: se abre el marcador con el 112 ya escrito. */
    DIALER_ONLY,

    /** Tablet o movil sin telefonia: no hay a quien llamar. */
    NO_TELEPHONY,
}

/** Como se ha resuelto la llamada al 112. */
enum class EmergencyCallRoute { DIRECT_CALL, OPEN_DIALER, NONE }

/** Todo lo que se ha podido comprobar **de verdad** antes de avisar a nadie. */
data class EmergencyPlan(
    val smsTargets: List<EmergencyContact> = emptyList(),
    val call: EmergencyCallRoute = EmergencyCallRoute.NONE,
    /** Hay familia a la que avisar, pero el movil no tiene permiso de SMS. */
    val smsPermissionMissing: Boolean = false,
) {
    val anyoneToNotify: Boolean get() = smsTargets.isNotEmpty()

    /** Nombres de los avisados, para decirlo en la pantalla sin siglas. */
    val targetNames: List<String> get() = smsTargets.map { it.name }
}

/** Donde esta el mayor, tal y como se puede contar (null = no se sabe). */
data class EmergencyPlace(val label: String?, val mapsUrl: String?)

/**
 * Reglas puras del aviso de emergencia.
 *
 * En una emergencia hay que decidir deprisa y sin mentir: a quien se avisa, si se puede llamar al 112
 * de verdad o solo abrir el marcador, y que se le cuenta a la familia cuando no hay ubicacion. Todo
 * eso vive aqui, sin Android de por medio, para poder probar los casos incomodos (sin permiso de SMS,
 * sin GPS, sin familia configurada, el mismo telefono repetido) en la JVM.
 */
object EmergencyEscalation {

    /** El unico numero que no se puede perder. */
    const val EMERGENCY_NUMBER = "112"

    /**
     * El SMS se escribe sin acentos a proposito: un mensaje de mas de 160 caracteres se parte en
     * varios segmentos y, con acentos, el limite baja a 70. En una emergencia importa que llegue
     * entero y de una pieza.
     */
    private val SMS_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM HH:mm")

    /**
     * Plan de aviso con lo que hay ahora mismo.
     *
     * - Solo se avisa a quien la familia ha marcado y tiene un telefono que se puede marcar.
     * - Un telefono repetido (la misma hija apuntada dos veces) recibe un solo SMS.
     * - Sin permiso de SMS la lista sale vacia: es mejor que la pantalla diga "no puedo avisar a
     *   nadie" a que prometa mensajes que el movil va a descartar.
     */
    fun plan(
        contacts: List<EmergencyContact>,
        canSendSms: Boolean,
        call: CallCapability,
    ): EmergencyPlan = EmergencyPlan(
        smsTargets = if (canSendSms) {
            contacts
                .filter { it.notifyInEmergency }
                .filter { usablePhone(it.phone) != null }
                .distinctBy { usablePhone(it.phone) }
        } else {
            emptyList()
        },
        call = when (call) {
            CallCapability.DIRECT_CALL -> EmergencyCallRoute.DIRECT_CALL
            CallCapability.DIALER_ONLY -> EmergencyCallRoute.OPEN_DIALER
            CallCapability.NO_TELEPHONY -> EmergencyCallRoute.NONE
        },
        smsPermissionMissing = !canSendSms,
    )

    /** Telefono marcable (misma normalizacion que el filtro de llamadas) o null. */
    fun usablePhone(phone: String?): String? = CallGuard.normalizeNumber(phone)

    /**
     * Texto que recibe la familia. Cuenta la hora, donde esta el mayor (si se sabe) y que ha pasado
     * con el 112. Cuando no hay ubicacion lo dice: un mensaje sin direccion es mejor que uno con una
     * direccion inventada.
     */
    fun smsBody(
        at: Instant,
        zone: ZoneId,
        place: EmergencyPlace?,
        plan: EmergencyPlan,
    ): String = buildString {
        append("GUARDIANOS SENIOR: EMERGENCIA. El movil de casa ha pedido ayuda el ")
        append(SMS_TIME.format(at.atZone(zone)))
        append(". ")
        val label = place?.label?.trim()?.takeIf { it.isNotEmpty() }
        val url = place?.mapsUrl?.trim()?.takeIf { it.isNotEmpty() }
        when {
            label != null && url != null -> append("Esta en $label. Mapa: $url. ")
            url != null -> append("Mapa: $url. ")
            label != null -> append("Esta en $label. ")
            else -> append("Sin ubicacion (GPS apagado o sin permiso). ")
        }
        append(
            when (plan.call) {
                EmergencyCallRoute.DIRECT_CALL -> "Se esta llamando al 112."
                EmergencyCallRoute.OPEN_DIALER -> "Se ha abierto el marcador del 112."
                EmergencyCallRoute.NONE -> "Este movil no puede llamar al 112: llamad vosotros."
            }
        )
    }

    /**
     * Lo que se dice en voz alta mientras corre la cuenta atras. Con frases cortas y el boton verde
     * por delante, porque es lo unico que el mayor tiene que hacer si se ha equivocado.
     */
    fun spokenPrompt(secondsLeft: Int): String {
        val rest = if (secondsLeft == 1) "Queda 1 segundo." else "Quedan $secondsLeft segundos."
        return "Alerta de emergencia. Si estás bien, pulsa el botón verde. " +
            "$rest y avisaré a tu familia y llamaré al 112."
    }

    /** Resumen hablado de lo que se ha hecho, para que el mayor no se quede a oscuras. */
    fun spokenOutcome(targetNames: List<String>, call: EmergencyCallRoute): String = buildString {
        append(
            when {
                targetNames.isEmpty() -> "No he podido avisar a tu familia por mensaje. "
                targetNames.size == 1 -> "He avisado a ${targetNames.first()} por mensaje. "
                else -> "He avisado a ${targetNames.size} familiares por mensaje. "
            }
        )
        append(
            when (call) {
                EmergencyCallRoute.DIRECT_CALL -> "Ahora llamo al 112."
                EmergencyCallRoute.OPEN_DIALER ->
                    "Abro el teléfono para que pulses llamar al 112."
                EmergencyCallRoute.NONE ->
                    "Este móvil no puede llamar al 112. Pide ayuda en voz alta."
            }
        )
    }
}
