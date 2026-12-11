package es.guardianos.senior.ui.scenes

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import es.guardianos.senior.R
import es.guardianos.senior.data.CaregiverViewModel
import es.guardianos.senior.data.ReminderEntity
import es.guardianos.senior.service.FallDetectionService
import es.guardianos.senior.ui.AskActivity
import es.guardianos.senior.ui.CaregiverSettingsActivity
import es.guardianos.senior.ui.HelperActivity
import es.guardianos.senior.ui.MoreActivity
import es.guardianos.senior.ui.PhotoGalleryActivity
import es.guardianos.senior.ui.SafeInboxActivity
import es.guardianos.senior.ui.components.SENIOR_MIN_PRESS_MS
import es.guardianos.senior.ui.components.SeniorPillButton
import es.guardianos.senior.ui.components.SeniorTapSurface
import es.guardianos.senior.ui.components.SeniorTile
import es.guardianos.senior.ui.components.dialPhone
import es.guardianos.senior.ui.theme.SeniorPalette
import es.guardianos.senior.ui.theme.seniorGradient
import java.util.Calendar
import java.util.Locale


/**
 * Pantalla de inicio del mayor.
 *
 * Orden pensado para la vista cansada: primero el contexto (saludo, hora y proximo aviso), luego los
 * cuatro accesos de siempre con nombre y dibujo, y al final el boton de emergencia, que es el mas
 * grande de la pantalla. Los textos se mantienen ("LLAMAR", "FOTOS", "WHATSAPP", "AYUDANTE",
 * "EMERGENCIA") porque son la referencia de las pruebas end-to-end.
 */
@Composable
fun HomeScreen(
    context: Context,
    viewModel: CaregiverViewModel = viewModel(),
) {
    val caregivers by viewModel.caregivers.collectAsStateWithLifecycle()
    val reminders by viewModel.reminders.collectAsStateWithLifecycle()

    val primaryCaregiver = caregivers.firstOrNull { it.isPrimary } ?: caregivers.firstOrNull()
    val now by rememberNow()
    // Depende del reloj: un aviso confirmado o que ya ha pasado deja de anunciarse.
    val nextReminder = remember(reminders, now) { nextReminderToday(reminders, now) }

    var isPanicActive by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HomeHeader(
            now = now,
            nextReminder = nextReminder,
            onOpenCaregiver = {
                // Acceso oculto para configuracion de mantenimiento.
                context.startActivity(Intent(context, CaregiverSettingsActivity::class.java))
            },
        )

        // PREGUNTAR es la función estrella de AbueloOS: hablar y que el móvil conteste. Va arriba,
        // a lo ancho, pero compacta, para que EMERGENCIA siga viéndose sin hacer scroll.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SeniorPillButton(
                label = "PREGUNTAR",
                topColor = SeniorPalette.HelperViolet,
                bottomColor = SeniorPalette.HelperVioletDeep,
                modifier = Modifier
                    .weight(1.15f)
                    .height(68.dp),
                onClick = { context.startActivity(Intent(context, AskActivity::class.java)) },
            )
            SeniorPillButton(
                label = "MÁS COSAS",
                topColor = SeniorPalette.MessageTeal,
                bottomColor = SeniorPalette.MessageTealDeep,
                modifier = Modifier
                    .weight(1f)
                    .height(68.dp),
                onClick = { context.startActivity(Intent(context, MoreActivity::class.java)) },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SeniorTile(
                iconRes = R.drawable.ic_call,
                label = "LLAMAR",
                caption = primaryCaregiver?.let { "a ${it.name}" } ?: "a mi familia",
                topColor = SeniorPalette.CallGreen,
                bottomColor = SeniorPalette.CallGreenDeep,
                modifier = Modifier.weight(1f).height(112.dp),
                onClick = { dialPhone(context, primaryCaregiver?.phone) },
            )
            SeniorTile(
                iconRes = R.drawable.ic_photos,
                label = "FOTOS",
                caption = "de la familia",
                topColor = SeniorPalette.PhotoBlue,
                bottomColor = SeniorPalette.PhotoBlueDeep,
                modifier = Modifier.weight(1f).height(112.dp),
                onClick = { context.startActivity(Intent(context, PhotoGalleryActivity::class.java)) },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SeniorTile(
                iconRes = R.drawable.ic_messages,
                label = "WHATSAPP",
                caption = "mensajes seguros",
                topColor = SeniorPalette.MessageTeal,
                bottomColor = SeniorPalette.MessageTealDeep,
                modifier = Modifier.weight(1f).height(112.dp),
                onClick = { context.startActivity(Intent(context, SafeInboxActivity::class.java)) },
            )
            SeniorTile(
                iconRes = R.drawable.ic_helper,
                label = "AYUDANTE",
                caption = "voz y rutina",
                topColor = SeniorPalette.HelperViolet,
                bottomColor = SeniorPalette.HelperVioletDeep,
                modifier = Modifier.weight(1f).height(112.dp),
                onClick = { context.startActivity(Intent(context, HelperActivity::class.java)) },
            )
        }

        EmergencyButton(
            active = isPanicActive,
            onClick = {
                if (!isPanicActive) {
                    context.startForegroundService(Intent(context, FallDetectionService::class.java))
                    isPanicActive = true
                } else {
                    // Segundo toque = arrepentirse: se apaga la vigilancia sin reiniciar el movil.
                    context.stopService(Intent(context, FallDetectionService::class.java))
                    isPanicActive = false
                }
            },
        )

        Spacer(modifier = Modifier.weight(1f, fill = false))
    }
}

@Composable
private fun HomeHeader(
    now: Calendar,
    nextReminder: ReminderEntity?,
    onOpenCaregiver: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "GUARDIANOS SENIOR",
                style = MaterialTheme.typography.labelMedium,
                letterSpacing = 1.6.sp,
                color = SeniorPalette.TextSecondary,
                modifier = Modifier
                    .pointerInput(Unit) {
                        detectTapGestures(onLongPress = { onOpenCaregiver() })
                    }
                    .padding(vertical = 8.dp, horizontal = 2.dp),
            )
            Text(
                text = greetingFor(now),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = formatDate(now),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            )
        }
        ClockBadge(now)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = SeniorPalette.Surface,
        shadowElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_shield),
                contentDescription = null,
                tint = SeniorPalette.Success,
                modifier = Modifier.size(26.dp),
            )
            Spacer(modifier = Modifier.size(10.dp))
            Text(
                text = nextReminder?.let {
                    "Próximo aviso: ${it.content} a las ${formatTime(it.hour, it.minute)}"
                } ?: "Protección activa. Sin avisos pendientes hoy.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun ClockBadge(now: Calendar) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = SeniorPalette.Surface,
        shadowElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = String.format(
                    Locale.getDefault(),
                    "%02d:%02d",
                    now.get(Calendar.HOUR_OF_DAY),
                    now.get(Calendar.MINUTE),
                ),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "hoy",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EmergencyButton(active: Boolean, onClick: () -> Unit) {
    val label = if (active) "VIGILANCIA ACTIVA" else "EMERGENCIA"
    val caption = if (active) "Toca para parar" else "Mantén pulsado para activar"
    SeniorTapSurface(
        contentDescription = if (active) {
            "Vigilancia de caídas activa. Toca para parar"
        } else {
            "EMERGENCIA: mantén pulsado para activar la vigilancia"
        },
        color = SeniorPalette.DangerRed,
        brush = if (active) {
            seniorGradient(SeniorPalette.CallGreen, SeniorPalette.CallGreenDeep)
        } else {
            seniorGradient(SeniorPalette.DangerRed, SeniorPalette.DangerRedDeep)
        },
        elevation = 6.dp,
        borderColor = Color.White.copy(alpha = 0.22f),
        // Algo mas de espera que el resto: aqui no vale un roce. La barra blanca inferior indica
        // cuando va a contar la pulsacion, para que el mayor no suelte antes de tiempo. Una vez
        // activa, basta un toque normal para pararla.
        minPressMs = if (active) SENIOR_MIN_PRESS_MS else 500L,
        showHoldProgress = !active,
        modifier = Modifier
            .fillMaxWidth()
            .height(132.dp),
        onClick = onClick,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                painter = painterResource(id = R.drawable.ic_sos),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(36.dp),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.92f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

// El reloj y las reglas de "que toca hoy" viven en HomeContext.kt para compartirlos con el ayudante.
