package es.guardianos.senior.ui

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import es.guardianos.senior.R
import es.guardianos.senior.core.emergency.EmergencyCallRoute
import es.guardianos.senior.core.emergency.EmergencyEscalation
import es.guardianos.senior.core.emergency.EmergencyPlan
import es.guardianos.senior.service.CompanionSpeaker
import es.guardianos.senior.service.EmergencyDispatcher
import es.guardianos.senior.service.EmergencyKind
import es.guardianos.senior.service.EmergencyReport
import es.guardianos.senior.ui.components.SeniorTapSurface
import es.guardianos.senior.ui.theme.GuardianOSSeniorTheme
import es.guardianos.senior.ui.theme.SeniorPalette
import es.guardianos.senior.ui.theme.seniorGradient
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Lo que se esta viendo en la pantalla de emergencia. Vive fuera de la actividad para que la parte
 * visual se pueda previsualizar y probar sin arrancar el servicio de caidas.
 */
internal sealed interface Phase {
    data class Countdown(val secondsLeft: Int) : Phase
    data object Dispatching : Phase
    data class Done(val report: EmergencyReport, val callStarted: Boolean) : Phase
}

/**
 * La pantalla que de verdad pide ayuda.
 *
 * Existe por un motivo tecnico y otro humano:
 *
 * - Tecnico: desde Android 10 un servicio no puede abrir una actividad. El aviso de caidas intentaba
 *   `startActivity(tel:112)` y el sistema lo descartaba en silencio: el 112 nunca llegaba a marcarse.
 *   Abrir la llamada desde aqui si funciona.
 * - Humano: el mayor tiene que poder arrepentirse. Primero corre una cuenta atras con un boton verde
 *   enorme ("ESTOY BIEN"); si nadie lo para, se avisa a la familia por SMS y se abre el 112.
 *
 * Se abre desde el boton rojo (cuenta atras completa) y desde una caida detectada, que llega con la
 * cuenta ya hecha por el servicio.
 */
class EmergencyActivity : ComponentActivity() {

    private var kind = EmergencyKind.PERSONAL
    private var phase by mutableStateOf<Phase>(Phase.Countdown(CANCEL_SECONDS))
    private var countdownJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableOverlayMode()
        // La pantalla no se apaga mientras se pide ayuda: el mayor puede tardar en contestar.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        kind = EmergencyDispatcher.kindOf(intent)
        val skipCountdown = EmergencyDispatcher.skipsCountdown(intent)
        CompanionSpeaker.initialize(this)

        // Atras no deja el aviso a medias: o se cancela del todo o no se toca.
        onBackPressedDispatcher.addCallback(this) { cancelEmergency() }

        setContent {
            GuardianOSSeniorTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    EmergencyContent(
                        kind = kind,
                        phase = phase,
                        onCancel = { cancelEmergency() },
                        onClose = { finish() },
                    )
                }
            }
        }

        if (skipCountdown) {
            performEmergency()
        } else {
            startCountdown()
        }
    }

    /** Cuenta atras con voz: en voz alta al empezar y otra vez cuando quedan cinco segundos. */
    private fun startCountdown() {
        countdownJob?.cancel()
        countdownJob = lifecycleScope.launch {
            var left = CANCEL_SECONDS
            phase = Phase.Countdown(left)
            CompanionSpeaker.speak(EmergencyEscalation.spokenPrompt(left), flush = true)
            while (left > 0) {
                delay(1_000)
                left -= 1
                phase = Phase.Countdown(left)
                if (left == 5) {
                    CompanionSpeaker.speak(EmergencyEscalation.spokenPrompt(left), flush = true)
                }
            }
            performEmergency()
        }
    }

    /** Avisa a la familia y abre el 112. Solo desde aqui: es una actividad. */
    private fun performEmergency() {
        if (phase is Phase.Dispatching || phase is Phase.Done) return
        phase = Phase.Dispatching
        lifecycleScope.launch {
            // Avisar a la familia no puede impedir abrir la llamada: si el SMS falla, se sigue.
            val report = runCatching { EmergencyDispatcher.notifyFamily(applicationContext, kind) }
                .getOrElse {
                    EmergencyReport(
                        kind = kind,
                        plan = EmergencyPlan(call = EmergencyDispatcher.callRoute(applicationContext)),
                    )
                }
            val callStarted = EmergencyDispatcher.openCall(this@EmergencyActivity, report.plan)
            val finished = report.copy(callStarted = callStarted)
            EmergencyDispatcher.record(applicationContext, finished)
            CompanionSpeaker.speak(
                EmergencyEscalation.spokenOutcome(finished.sentTo, finished.plan.call),
                flush = true,
            )
            phase = Phase.Done(finished, callStarted)
        }
    }

    /** El mayor esta bien: se para todo y se apunta que era un susto. */
    private fun cancelEmergency() {
        if (phase is Phase.Done) {
            finish()
            return
        }
        if (phase is Phase.Dispatching) return
        countdownJob?.cancel()
        CompanionSpeaker.speak("De acuerdo. No aviso a nadie.", flush = true)
        lifecycleScope.launch { EmergencyDispatcher.recordCancelled(applicationContext, kind) }
        finish()
    }

    private fun enableOverlayMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }

    companion object {
        /** Clave con la que se dice de donde viene el aviso (boton rojo o caida). */
        const val EXTRA_KIND = "extra_emergency_kind"

        /** True cuando la cuenta atras ya la hizo el servicio de caidas. */
        const val EXTRA_SKIP_COUNTDOWN = "extra_emergency_skip_countdown"

        /** Segundos para arrepentirse cuando el aviso lo pide el mayor. */
        const val CANCEL_SECONDS = 15
    }
}

/** La pantalla, separada de la actividad para poder probarla con Compose en un emulador. */
@Composable
internal fun EmergencyContent(
    kind: EmergencyKind,
    phase: Phase,
    onCancel: () -> Unit,
    onClose: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_sos),
            contentDescription = null,
            tint = SeniorPalette.DangerRed,
            modifier = Modifier.size(64.dp),
        )
        Text(
            text = when (phase) {
                is Phase.Countdown -> "EMERGENCIA"
                Phase.Dispatching -> "PIDIENDO AYUDA"
                is Phase.Done -> "AYUDA PEDIDA"
            },
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            color = SeniorPalette.DangerRed,
        )
        Text(
            text = when (phase) {
                Phase.Dispatching -> "Avisando a tu familia y abriendo el 112."
                is Phase.Done -> "Esto es lo que ha pasado."
                is Phase.Countdown -> "Aviso a tu familia y llamo al 112. " +
                    "Si estás bien, pulsa el botón verde."
            },
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            color = SeniorPalette.TextSecondary,
        )

        when (phase) {
            is Phase.Countdown -> CountdownBody(phase.secondsLeft, onCancel)
            Phase.Dispatching -> DispatchingBody()
            is Phase.Done -> DoneBody(
                report = phase.report,
                callStarted = phase.callStarted,
                onClose = onClose,
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (kind == EmergencyKind.FALL) "Lo he notado por un golpe." else "Lo has pedido tú.",
            style = MaterialTheme.typography.labelLarge,
            color = SeniorPalette.TextSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun DispatchingBody() {
    Text(
        text = "Un momento…",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = SeniorPalette.TextPrimary,
        textAlign = TextAlign.Center,
    )
    Text(
        text = "No cierres esta pantalla.",
        style = MaterialTheme.typography.titleMedium,
        color = SeniorPalette.TextSecondary,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun DoneBody(
    report: EmergencyReport,
    callStarted: Boolean,
    onClose: () -> Unit,
) {
    val familyOk = report.sentTo.isNotEmpty() || report.alreadyNotified
    val familyLine = when {
        report.alreadyNotified -> "La familia ya está avisada por mensaje."
        familyOk -> "Avisados por mensaje: ${report.sentTo.joinToString(", ")}."
        report.plan.smsPermissionMissing ->
            "No he podido avisar por mensaje: falta el permiso de SMS."
        report.plan.smsTargets.isEmpty() ->
            "No hay familia configurada para avisar por mensaje."
        else -> "No he podido avisar por mensaje."
    }
    val callOk = callStarted && report.plan.call != EmergencyCallRoute.NONE
    val callLine = when {
        callStarted && report.plan.call == EmergencyCallRoute.DIRECT_CALL -> "Llamando al 112."
        callStarted -> "He abierto el teléfono: pulsa LLAMAR para el 112."
        report.plan.call == EmergencyCallRoute.NONE ->
            "Este móvil no puede llamar al 112. Pide ayuda en voz alta."
        else -> "No he podido abrir la llamada. Marca el 112 tú mismo."
    }

    OutcomeLine(text = familyLine, ok = familyOk)
    if (report.failedTo.isNotEmpty()) {
        OutcomeLine(text = "No salió el mensaje a: ${report.failedTo.joinToString(", ")}.", ok = false)
    }
    OutcomeLine(text = callLine, ok = callOk)
    if (report.mapsUrl != null) {
        OutcomeLine(text = "También he enviado tu ubicación.", ok = true)
    }

    Spacer(modifier = Modifier.height(6.dp))
    SeniorTapSurface(
        contentDescription = "Cerrar la pantalla de emergencia",
        color = SeniorPalette.SurfaceWarm,
        borderColor = SeniorPalette.Border,
        modifier = Modifier
            .fillMaxWidth()
            .height(84.dp),
        onClick = onClose,
    ) {
        Text(
            text = "CERRAR",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = SeniorPalette.TextPrimary,
            textAlign = TextAlign.Center,
        )
    }
}

/** Una linea del parte: verde si salio, roja si hay que hacer algo a mano. */
@Composable
private fun OutcomeLine(text: String, ok: Boolean) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        color = if (ok) SeniorPalette.Success else SeniorPalette.DangerRed,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun CountdownBody(secondsLeft: Int, onCancel: () -> Unit) {
    Text(
        text = "$secondsLeft",
        style = MaterialTheme.typography.displayLarge,
        fontWeight = FontWeight.Bold,
        color = if (secondsLeft <= 5) SeniorPalette.DangerRed else SeniorPalette.TextPrimary,
    )
    Text(
        text = if (secondsLeft == 1) "segundo" else "segundos",
        style = MaterialTheme.typography.titleLarge,
        color = SeniorPalette.TextSecondary,
    )
    Spacer(modifier = Modifier.height(4.dp))
    SeniorTapSurface(
        contentDescription = "Estoy bien, parar la emergencia",
        color = SeniorPalette.CallGreen,
        brush = seniorGradient(SeniorPalette.CallGreen, SeniorPalette.CallGreenDeep),
        elevation = 5.dp,
        borderColor = Color.White.copy(alpha = 0.22f),
        modifier = Modifier
            .fillMaxWidth()
            .height(132.dp),
        onClick = onCancel,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "ESTOY BIEN",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "PARAR",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White.copy(alpha = 0.92f),
                textAlign = TextAlign.Center,
            )
        }
    }
}
