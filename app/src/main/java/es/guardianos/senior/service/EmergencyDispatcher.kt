package es.guardianos.senior.service

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import es.guardianos.senior.core.emergency.CallCapability
import es.guardianos.senior.core.emergency.EmergencyCallRoute
import es.guardianos.senior.core.emergency.EmergencyContact
import es.guardianos.senior.core.emergency.EmergencyEscalation
import es.guardianos.senior.core.emergency.EmergencyPlace
import es.guardianos.senior.core.emergency.EmergencyPlan
import es.guardianos.senior.data.AuditLogEntity
import es.guardianos.senior.data.SeniorDatabase
import es.guardianos.senior.ui.EmergencyActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

/** De donde viene el aviso: lo pide el mayor (boton rojo) o lo detecta el movil (caida). */
enum class EmergencyKind(val label: String) {
    PERSONAL("El mayor ha pedido ayuda"),
    FALL("Caida detectada"),
}

/**
 * Lo que se ha podido hacer de verdad.
 *
 * Se enseña en la pantalla de emergencia y se guarda en el registro de auditoria: si el SMS no ha
 * salido porque falta un permiso, la familia lo ve en el panel en vez de enterarse tarde.
 */
data class EmergencyReport(
    val kind: EmergencyKind,
    val plan: EmergencyPlan,
    val sentTo: List<String> = emptyList(),
    val failedTo: List<String> = emptyList(),
    val mapsUrl: String? = null,
    val callStarted: Boolean = false,
    /**
     * True cuando los SMS ya los mando el servicio (una caida avisa primero y luego abre esta
     * pantalla). Sin esto la pantalla diria "no hay familia configurada", que es mentira.
     */
    val alreadyNotified: Boolean = false,
)

/**
 * El unico sitio que avisa a la familia y pide el 112.
 *
 * Los dos caminos de la app (el boton rojo y la deteccion de caidas) acaban aqui. El 112 se abre con
 * `startActivity` **desde una actividad**: desde un servicio Android 10+ descarta esa apertura en
 * silencio, que era el fallo por el que el 112 no llegaba a marcarse nunca.
 */
object EmergencyDispatcher {

    /** Tipo con el que se apunta la emergencia en `audit_logs`. */
    const val AUDIT_TYPE = "EMERGENCIA"

    private const val TAG = "EmergencyDispatcher"

    /**
     * Dos avisos del mismo tipo dentro de este margen son el mismo susto: el servicio avisa a la
     * familia y abre la pantalla; la pantalla no vuelve a mandar los SMS. Cada destinatario recibe un
     * mensaje, no dos.
     */
    private const val DEDUPE_MS = 60_000L

    @Volatile private var lastSmsAt = 0L
    @Volatile private var lastSmsKind: EmergencyKind? = null

    /**
     * Abre la pantalla de emergencia. Desde el servicio se usa como notificacion a pantalla completa
     * ([LoudNotificationHelper.sendLoudAlert]): un servicio no puede abrir una actividad por su
     * cuenta, pero si puede pedirle al sistema que la abra.
     */
    fun activityIntent(context: Context, kind: EmergencyKind, skipCountdown: Boolean): Intent =
        Intent(context, EmergencyActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EmergencyActivity.EXTRA_KIND, kind.name)
            putExtra(EmergencyActivity.EXTRA_SKIP_COUNTDOWN, skipCountdown)
        }

    fun kindOf(intent: Intent?): EmergencyKind {
        val name = intent?.getStringExtra(EmergencyActivity.EXTRA_KIND).orEmpty()
        return EmergencyKind.entries.firstOrNull { it.name == name } ?: EmergencyKind.PERSONAL
    }

    /** True si la pantalla de emergencia se ha abierto despues de una caida (cuenta ya hecha). */
    fun skipsCountdown(intent: Intent?): Boolean =
        intent?.getBooleanExtra(EmergencyActivity.EXTRA_SKIP_COUNTDOWN, false) == true

    /**
     * Que se puede hacer ahora mismo: a quien se avisa (pestana Familia, con su casilla) y como se
     * llega al 112 (llamada directa, marcador o nada).
     */
    suspend fun plan(context: Context): EmergencyPlan = withContext(Dispatchers.IO) {
        val contacts = runCatching {
            SeniorDatabase.getInstance(context).caregiverDao().getAllOnce().map { caregiver ->
                EmergencyContact(
                    name = caregiver.name,
                    phone = caregiver.phone,
                    notifyInEmergency = caregiver.notifyFallDetection,
                )
            }
        }.getOrDefault(emptyList())

        EmergencyEscalation.plan(
            contacts = contacts,
            canSendSms = CaregiverNotifier.canSendSms(context),
            call = callCapability(context),
        )
    }

    /**
     * Como se puede llamar al 112 en este movil. Se mira primero la telefonia: tener CALL_PHONE no
     * sirve de nada en una tablet, y prometer una llamada que no va a existir es peor que no hacerla.
     */
    fun callCapability(context: Context): CallCapability {
        val hasTelephony = context.packageManager
            .hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
        if (!hasTelephony) return CallCapability.NO_TELEPHONY

        val canCall = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED
        return if (canCall) CallCapability.DIRECT_CALL else CallCapability.DIALER_ONLY
    }

    /**
     * Ruta al 112 sin tocar la base de datos. Se usa como red de seguridad: si el aviso a la familia
     * falla, la llamada tiene que abrirse igual.
     */
    fun callRoute(context: Context): EmergencyCallRoute = when (callCapability(context)) {
        CallCapability.DIRECT_CALL -> EmergencyCallRoute.DIRECT_CALL
        CallCapability.DIALER_ONLY -> EmergencyCallRoute.OPEN_DIALER
        CallCapability.NO_TELEPHONY -> EmergencyCallRoute.NONE
    }

    /**
     * Manda el SMS a la familia. Se llama antes de abrir la llamada para que, si el 112 tarda o el
     * mayor no puede hablar, la familia ya sepa que pasa algo.
     *
     * La ubicacion se coge sin geocodificar (solo coordenadas y enlace al mapa): pedirle la direccion
     * al movil puede tardar segundos y aqui cada segundo cuenta. El enlace lleva al punto exacto.
     */
    suspend fun notifyFamily(context: Context, kind: EmergencyKind): EmergencyReport =
        withContext(Dispatchers.IO) {
            val plan = plan(context)
            val place = runCatching { PlaceLocator.current(context, fresh = false, geocode = false) }
                .getOrNull()
            val mapsUrl = place?.mapsUrl
            val now = System.currentTimeMillis()
            val alreadyNotified = kind == lastSmsKind && now - lastSmsAt < DEDUPE_MS

            if (alreadyNotified || !plan.anyoneToNotify) {
                return@withContext EmergencyReport(
                    kind = kind,
                    plan = plan,
                    mapsUrl = mapsUrl,
                    alreadyNotified = alreadyNotified,
                )
            }

            val body = EmergencyEscalation.smsBody(
                at = Instant.now(),
                zone = ZoneId.systemDefault(),
                place = EmergencyPlace(label = null, mapsUrl = mapsUrl),
                plan = plan,
            )
            val sent = mutableListOf<String>()
            val failed = mutableListOf<String>()
            plan.smsTargets.forEach { target ->
                if (CaregiverNotifier.sendSms(context, target.phone, body)) {
                    sent.add(target.name)
                } else {
                    failed.add(target.name)
                }
            }
            if (sent.isNotEmpty()) {
                lastSmsAt = now
                lastSmsKind = kind
            }
            EmergencyReport(
                kind = kind,
                plan = plan,
                sentTo = sent,
                failedTo = failed,
                mapsUrl = mapsUrl,
            )
        }

    /**
     * Abre la llamada al 112. **Tiene que llamarse desde una actividad**: es el unico sitio desde el
     * que Android deja abrir el marcador; desde un servicio el intent se descarta sin avisar.
     */
    fun openCall(context: Context, plan: EmergencyPlan): Boolean {
        val uri = Uri.parse("tel:${EmergencyEscalation.EMERGENCY_NUMBER}")
        if (plan.call == EmergencyCallRoute.NONE) return false
        val dialIntent = Intent(Intent.ACTION_DIAL, uri)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        // El plan se calculo hace un instante, pero el permiso puede haberse retirado entre medias:
        // se vuelve a mirar aqui, junto a la llamada, para no fiarse de una foto vieja.
        if (plan.call == EmergencyCallRoute.DIRECT_CALL) {
            val canCall = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CALL_PHONE
            ) == PackageManager.PERMISSION_GRANTED
            if (canCall) {
                return try {
                    context.startActivity(
                        Intent(Intent.ACTION_CALL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                    true
                } catch (e: SecurityException) {
                    Log.w(TAG, "Sin permiso para llamar; se abre el marcador", e)
                    openDialer(context, dialIntent)
                } catch (e: ActivityNotFoundException) {
                    Log.w(TAG, "Este movil no tiene marcador", e)
                    false
                }
            }
        }
        // Sin permiso de llamada, o permiso retirado: el marcador con el 112 ya escrito.
        return openDialer(context, dialIntent)
    }

    private fun openDialer(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "Este movil no tiene marcador", e)
        false
    }

    /**
     * Deja la emergencia en el registro que la familia puede exportar desde el panel. Es su unica
     * forma de saber que el movil aviso, a quien y si el 112 llego a marcarse.
     */
    suspend fun record(context: Context, report: EmergencyReport) = withContext(Dispatchers.IO) {
        val details = buildString {
            append(report.kind.label)
            append(". Avisados: ")
            append(report.sentTo.ifEmpty { listOf("nadie") }.joinToString(", "))
            if (report.failedTo.isNotEmpty()) {
                append(" (no salio a: ${report.failedTo.joinToString(", ")})")
            }
            append(". 112: ")
            append(
                when {
                    report.callStarted && report.plan.call == EmergencyCallRoute.DIRECT_CALL ->
                        "llamada iniciada"
                    report.callStarted -> "marcador abierto"
                    report.plan.call == EmergencyCallRoute.NONE -> "este movil no puede llamar"
                    else -> "no se pudo abrir la llamada"
                }
            )
            if (report.plan.smsPermissionMissing) append(". Sin permiso de SMS")
        }
        insertLog(context, details, report.mapsUrl)
    }

    /** El mayor ha parado el aviso: tambien se apunta (un susto repetido dice mucho). */
    suspend fun recordCancelled(context: Context, kind: EmergencyKind) =
        withContext(Dispatchers.IO) {
            insertLog(context, "${kind.label}. Aviso cancelado por el mayor.", location = null)
        }

    private suspend fun insertLog(context: Context, details: String, location: String?) {
        runCatching {
            SeniorDatabase.getInstance(context).auditDao().insert(
                AuditLogEntity(
                    type = AUDIT_TYPE,
                    details = details,
                    location = location,
                    confirmed = true,
                )
            )
        }.onFailure { Log.w(TAG, "No se pudo apuntar la emergencia en el registro", it) }
    }
}


