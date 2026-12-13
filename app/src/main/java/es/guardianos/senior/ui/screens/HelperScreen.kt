package es.guardianos.senior.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import es.guardianos.senior.R
import es.guardianos.senior.core.quiet.QuietSchedule
import es.guardianos.senior.core.quiet.QuietWindow
import es.guardianos.senior.data.CaregiverViewModel
import es.guardianos.senior.data.PreferencesManager
import es.guardianos.senior.data.ReminderEntity
import es.guardianos.senior.service.CompanionSpeaker
import es.guardianos.senior.service.ReminderCoordinator
import es.guardianos.senior.ui.CallActivity
import es.guardianos.senior.ui.CaregiverSettingsActivity
import es.guardianos.senior.ui.components.SeniorBackButton
import es.guardianos.senior.ui.components.SeniorTabPill
import es.guardianos.senior.ui.components.SeniorTile
import es.guardianos.senior.ui.scenes.formatDate
import es.guardianos.senior.ui.scenes.formatTime
import es.guardianos.senior.ui.scenes.greetingFor
import es.guardianos.senior.ui.scenes.isConfirmedToday
import es.guardianos.senior.ui.scenes.rememberNow
import es.guardianos.senior.ui.scenes.remindersToday
import es.guardianos.senior.ui.theme.SeniorPalette
import es.guardianos.senior.ui.theme.SeniorShape
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Pantalla del ayudante.
 *
 * Antes el boton AYUDANTE abria un recordatorio inventado; ahora habla de los avisos reales de hoy,
 * deja confirmarlos con un boton grande y repite la voz cuando el mayor lo necesita. Todo con letra
 * grande, botones de 84 dp o mas y una sola idea por tarjeta.
 */
@Composable
fun HelperScreen(
    context: Context,
    onClose: () -> Unit,
    viewModel: CaregiverViewModel = viewModel(),
) {
    val reminders by viewModel.reminders.collectAsStateWithLifecycle()

    val now by rememberNow()
    // Modo tranquilo: si el movil esta en silencio, el mayor lo ve escrito (y sabe por que no suena).
    val quietConfig by PreferencesManager.quietConfig(context)
        .collectAsStateWithLifecycle(initialValue = PreferencesManager.QuietConfig())
    val quietWindow = remember(quietConfig, now) {
        if (!quietConfig.enabled) {
            null
        } else {
            val day = (now.get(Calendar.DAY_OF_WEEK) + 5) % 7
            val minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
            QuietSchedule.activeWindow(quietConfig.windows, day, minute)
        }
    }
    // El plan completo del dia, en orden de hora: lo hecho tambien se ve, para que el mayor sepa
    // que ya esta cumplido sin tener que recordarlo.
    val todayPlan = remember(reminders, now) { remindersToday(reminders, now) }
    val pending = remember(todayPlan, now) { todayPlan.filterNot { isConfirmedToday(it, now) } }
    val doneToday = todayPlan.size - pending.size

    val scope = rememberCoroutineScope()
    // null mientras DataStore responde: asi no se habla antes de saber si la voz esta apagada.
    val voicePref by PreferencesManager.voiceEnabled(context)
        .collectAsStateWithLifecycle<Boolean?>(initialValue = null)
    val voiceOn = voicePref ?: true

    LaunchedEffect(voicePref) {
        voicePref?.let { CompanionSpeaker.setMuted(!it) }
    }

    var spokeGreeting by remember { mutableStateOf(false) }
    LaunchedEffect(voicePref, pending.size) {
        if (voicePref != null && !spokeGreeting) {
            CompanionSpeaker.speak(helperSummary(now, pending), flush = true)
            spokeGreeting = true
        }
    }

    // Si el mayor pulsa OIR o REPETIR es que quiere escuchar: se enciende la voz si estaba apagada.
    val speakOutLoud: (String) -> Unit = { text ->
        if (!voiceOn) {
            scope.launch { PreferencesManager.setVoiceEnabled(context, true) }
            CompanionSpeaker.setMuted(false)
        }
        CompanionSpeaker.speak(text, flush = true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SeniorBackButton(onClick = onClose)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            ) {
                Text(
                    text = "AYUDANTE",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Estoy contigo",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                )
            }
            SeniorTabPill(
                label = if (voiceOn) "VOZ SÍ" else "VOZ NO",
                selected = voiceOn,
                onClick = {
                    scope.launch { PreferencesManager.setVoiceEnabled(context, !voiceOn) }
                },
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { HelperGreetingCard(now = now, pendingCount = pending.size, doneCount = doneToday) }

            quietWindow?.let { window ->
                item { HelperQuietCard(window = window) }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SeniorTile(
                        iconRes = R.drawable.ic_helper,
                        label = "REPETIR",
                        caption = "en voz alta",
                        topColor = SeniorPalette.HelperViolet,
                        bottomColor = SeniorPalette.HelperVioletDeep,
                        modifier = Modifier
                            .weight(1f)
                            .height(108.dp),
                        onClick = { speakOutLoud(helperSummary(now, pending)) },
                    )
                    SeniorTile(
                        iconRes = R.drawable.ic_shield,
                        label = "LA HORA",
                        caption = "fecha de hoy",
                        topColor = SeniorPalette.PhotoBlue,
                        bottomColor = SeniorPalette.PhotoBlueDeep,
                        modifier = Modifier
                            .weight(1f)
                            .height(108.dp),
                        onClick = {
                            val clock = formatTime(
                                now.get(Calendar.HOUR_OF_DAY),
                                now.get(Calendar.MINUTE),
                            )
                            speakOutLoud("Son las $clock. Hoy es ${formatDate(now)}.")
                        },
                    )
                }
            }
            if (todayPlan.isEmpty()) {
                item { HelperCalmCard(doneToday = 0) }
            } else {
                item { HelperPlanHeader(pendingCount = pending.size, total = todayPlan.size) }
                items(todayPlan, key = { it.id }) { reminder ->
                    HelperReminderCard(
                        reminder = reminder,
                        done = isConfirmedToday(reminder, now),
                        onSpeak = {
                            val clock = formatTime(reminder.hour, reminder.minute)
                            speakOutLoud("A las $clock, ${reminder.content}")
                        },
                        onDone = {
                            scope.launch {
                                ReminderCoordinator.confirmReminder(
                                    context.applicationContext,
                                    reminder.id,
                                )
                                CompanionSpeaker.speak(
                                    "Muy bien. ${reminder.content}. Ya está apuntado.",
                                    flush = true,
                                )
                            }
                        },
                    )
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SeniorTile(
                        iconRes = R.drawable.ic_helper,
                        label = "AÑADIR O CAMBIAR",
                        caption = "avisos, medicinas y citas",
                        topColor = SeniorPalette.HelperViolet,
                        bottomColor = SeniorPalette.HelperVioletDeep,
                        modifier = Modifier
                            .weight(1.2f)
                            .height(100.dp),
                        onClick = {
                            // La familia entra con el PIN: el mayor no borra sus propios avisos solo.
                            context.startActivity(
                                Intent(context, CaregiverSettingsActivity::class.java)
                                    .putExtra(CaregiverSettingsActivity.EXTRA_TAB, 2)
                            )
                        },
                    )
                    SeniorTile(
                        iconRes = R.drawable.ic_call,
                        label = "LLAMAR",
                        caption = "hija, médico, vecino…",
                        topColor = SeniorPalette.CallGreen,
                        bottomColor = SeniorPalette.CallGreenDeep,
                        modifier = Modifier
                            .weight(1f)
                            .height(100.dp),
                        onClick = { context.startActivity(Intent(context, CallActivity::class.java)) },
                    )
                }
            }

            item { HelperEmergencyCard() }

            item {
                Text(
                    text = "Si algo no queda claro, repite la voz o llama a tu familia.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun HelperGreetingCard(now: Calendar, pendingCount: Int, doneCount: Int) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = SeniorShape.Card,
        color = SeniorPalette.Surface,
        shadowElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = greetingFor(now),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = formatDate(now),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = when {
                        pendingCount == 1 -> "Te queda 1 aviso para hoy"
                        pendingCount > 1 -> "Te quedan $pendingCount avisos para hoy"
                        doneCount > 0 -> "Todo hecho por hoy. Muy bien"
                        else -> "Hoy no tienes avisos"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = SeniorPalette.TextPrimary,
                )
            }
            Icon(
                painter = painterResource(id = R.drawable.ic_helper),
                contentDescription = null,
                tint = SeniorPalette.HelperViolet,
                modifier = Modifier.size(52.dp),
            )
        }
    }
}

/**
 * Aviso de que el movil esta en silencio. El mayor necesita saber por que no suena el telefono
 * (esta en misa, en el medico) y que sus llamadas siguen funcionando igual.
 */
@Composable
private fun HelperQuietCard(window: QuietWindow) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = SeniorShape.Card,
        color = SeniorPalette.SurfaceWarm,
        shadowElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_shield),
                contentDescription = null,
                tint = SeniorPalette.PhotoBlue,
                modifier = Modifier.size(40.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Móvil en silencio hasta las ${QuietSchedule.clock(window.endMinute)}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = SeniorPalette.TextPrimary,
                )
                Text(
                    text = "${window.label.trim().ifEmpty { "Modo tranquilo" }}. " +
                        "Las llamadas que hagas tú funcionan igual.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SeniorPalette.TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun HelperCalmCard(doneToday: Int) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = SeniorShape.Card,
        color = MaterialTheme.colorScheme.primaryContainer,
        shadowElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_shield),
                contentDescription = null,
                tint = SeniorPalette.Success,
                modifier = Modifier.size(44.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Hoy no tienes avisos",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = if (doneToday > 0) {
                        "Ya has hecho $doneToday tarea${if (doneToday == 1) "" else "s"} hoy. Puedes descansar."
                    } else {
                        "Puedes descansar. Si necesitas algo, llama a tu familia."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

/** Cabecera del plan del dia: cuantos quedan y cuantos hay en total, en orden de hora. */
@Composable
private fun HelperPlanHeader(pendingCount: Int, total: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "HOY, POR HORAS",
            style = MaterialTheme.typography.labelLarge,
            color = SeniorPalette.TextSecondary,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = if (pendingCount == 0) {
                "todo hecho"
            } else {
                "$pendingCount de $total sin hacer"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
        )
    }
}

/**
 * Explicacion del boton rojo de la pantalla de inicio. El mayor (y sus hijos) preguntaban para que
 * servia: mejor decirlo aqui, en su pantalla, que en un manual que nadie lee.
 */
@Composable
private fun HelperEmergencyCard() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = SeniorShape.Card,
        color = SeniorPalette.Surface,
        shadowElevation = 1.dp,
    ) {
        Row(modifier = Modifier.padding(16.dp)) {
            Icon(
                painter = painterResource(id = R.drawable.ic_emergency),
                contentDescription = null,
                tint = SeniorPalette.DangerRed,
                modifier = Modifier.size(40.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "¿Para qué sirve EMERGENCIA?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Si mantienes pulsado el botón rojo, el móvil te pregunta si estás bien " +
                        "y avisa a tu familia y al 112. También vigila las caídas: si nota un golpe, " +
                        "te avisa en voz alta y, si no lo paras, avisa a tu familia y llama al 112. " +
                        "Para dejar de vigilar, pulsa DEJAR DE VIGILAR en el aviso de arriba.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun HelperReminderCard(
    reminder: ReminderEntity,
    done: Boolean,
    onSpeak: () -> Unit,
    onDone: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = SeniorShape.Card,
        color = if (done) MaterialTheme.colorScheme.primaryContainer else SeniorPalette.Surface,
        shadowElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = formatTime(reminder.hour, reminder.minute),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (done) SeniorPalette.Success else SeniorPalette.HelperViolet,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = reminder.type.label.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (done) {
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = "HECHO",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = SeniorPalette.Success,
                    )
                }
            }
            Text(
                text = reminder.content,
                style = MaterialTheme.typography.titleLarge,
                color = if (done) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!done) {
                    SeniorTile(
                        iconRes = R.drawable.ic_shield,
                        label = "YA LO HE HECHO",
                        topColor = SeniorPalette.CallGreen,
                        bottomColor = SeniorPalette.CallGreenDeep,
                        modifier = Modifier
                            .weight(1f)
                            .height(84.dp),
                        onClick = onDone,
                    )
                }
                SeniorTile(
                    iconRes = R.drawable.ic_helper,
                    label = "OÍR",
                    topColor = SeniorPalette.HelperViolet,
                    bottomColor = SeniorPalette.HelperVioletDeep,
                    modifier = if (done) {
                        Modifier
                            .fillMaxWidth()
                            .height(84.dp)
                    } else {
                        Modifier
                            .width(104.dp)
                            .height(84.dp)
                    },
                    onClick = onSpeak,
                )
            }
        }
    }
}

/**
 * Resumen hablado: saludo, cuantos avisos quedan y el siguiente. Frases cortas, porque se escucha
 * una sola vez y el mayor no puede volver atras a leer.
 */
internal fun helperSummary(now: Calendar, pending: List<ReminderEntity>): String {
    val greeting = greetingFor(now)
    if (pending.isEmpty()) {
        return "$greeting. No tienes avisos pendientes. Estoy aquí si necesitas algo."
    }
    val first = pending.first()
    val rest = pending.size - 1
    val restText = when (rest) {
        0 -> ""
        1 -> " y un aviso más"
        else -> " y $rest avisos más"
    }
    return "$greeting. Tienes ${pending.size} aviso${if (pending.size == 1) "" else "s"} para hoy. " +
        "A las ${formatTime(first.hour, first.minute)}, ${first.content}$restText."
}



