package es.guardianos.senior.ui

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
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
import es.guardianos.senior.service.CompanionSpeaker
import es.guardianos.senior.service.QuietHoursManager
import es.guardianos.senior.service.ReminderCoordinator
import es.guardianos.senior.ui.components.SeniorTapSurface
import es.guardianos.senior.ui.theme.GuardianOSSeniorTheme
import es.guardianos.senior.ui.theme.SeniorPalette
import es.guardianos.senior.ui.theme.seniorGradient
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class ReminderPromptActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableOverlayMode()

        val reminderId = intent.getStringExtra("extra_reminder_id").orEmpty()
        val title = intent.getStringExtra("extra_reminder_title").orEmpty().ifBlank { "RECORDATORIO" }
        val message = intent.getStringExtra("extra_reminder_message").orEmpty().ifBlank { "Tienes una tarea pendiente" }

        CompanionSpeaker.initialize(this)
        // Si el movil esta en una ventana de silencio, el aviso se ve pero no se habla.
        lifecycleScope.launch {
            if (!QuietHoursManager.isQuietNow(applicationContext)) {
                CompanionSpeaker.speak(message, flush = true)
            }
        }

        setContent {
            GuardianOSSeniorTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    ReminderPromptContent(
                        title = title,
                        message = message,
                        onRepeat = { CompanionSpeaker.speak(message, flush = true) },
                        onConfirm = {
                            lifecycleScope.launch {
                                ReminderCoordinator.confirmReminder(applicationContext, reminderId)
                                finish()
                            }
                        },
                        onSnooze = {
                            lifecycleScope.launch {
                                ReminderCoordinator.snoozeReminder(applicationContext, reminderId, 15)
                                finish()
                            }
                        },
                        onTimeout = {
                            lifecycleScope.launch {
                                ReminderCoordinator.markMissedAndEscalate(applicationContext, reminderId)
                                finish()
                            }
                        }
                    )
                }
            }
        }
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
}

@Composable
private fun ReminderPromptContent(
    title: String,
    message: String,
    onRepeat: () -> Unit,
    onConfirm: () -> Unit,
    onSnooze: () -> Unit,
    onTimeout: () -> Unit,
) {
    var countdownSec by remember { mutableIntStateOf(180) }

    LaunchedEffect(Unit) {
        while (countdownSec > 0) {
            delay(1000)
            countdownSec -= 1
        }
        onTimeout()
    }

    val mins = countdownSec / 60
    val secs = countdownSec % 60
    val timeLeft = "$mins:${secs.toString().padStart(2, '0')}"
    val runningOut = countdownSec <= 30

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_helper),
            contentDescription = null,
            tint = SeniorPalette.HelperViolet,
            modifier = Modifier.size(56.dp),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            color = SeniorPalette.TextSecondary,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "Quedan $timeLeft",
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            color = if (runningOut) SeniorPalette.DangerRed else SeniorPalette.TextSecondary,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(22.dp))

        SeniorTapSurface(
            contentDescription = "Sí, ya lo he hecho",
            color = SeniorPalette.CallGreen,
            brush = seniorGradient(SeniorPalette.CallGreen, SeniorPalette.CallGreenDeep),
            elevation = 4.dp,
            borderColor = Color.White.copy(alpha = 0.22f),
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp),
            onClick = onConfirm,
        ) {
            Text(
                text = "SÍ, YA LO HE HECHO",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        SeniorTapSurface(
            contentDescription = "Recordármelo en 15 minutos",
            color = SeniorPalette.SurfaceWarm,
            borderColor = SeniorPalette.Border,
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp),
            onClick = onSnooze,
        ) {
            Text(
                text = "RECORDARME EN 15 MINUTOS",
                style = MaterialTheme.typography.titleMedium,
                color = SeniorPalette.TextPrimary,
                textAlign = TextAlign.Center,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        SeniorTapSurface(
            contentDescription = "Repetir el aviso en voz alta",
            color = SeniorPalette.HelperViolet,
            brush = seniorGradient(SeniorPalette.HelperViolet, SeniorPalette.HelperVioletDeep),
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp),
            onClick = onRepeat,
        ) {
            Text(
                text = "REPETIR EN VOZ ALTA",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
        }
    }
}
