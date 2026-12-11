package es.guardianos.senior.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import es.guardianos.senior.R
import es.guardianos.senior.core.contacts.ContactDirectory
import es.guardianos.senior.core.contacts.DirectoryContact
import es.guardianos.senior.core.voice.VoiceCommand
import es.guardianos.senior.core.voice.VoiceCommands
import es.guardianos.senior.core.voice.VoiceIntent
import es.guardianos.senior.data.CaregiverEntity
import es.guardianos.senior.data.CaregiverViewModel
import es.guardianos.senior.data.NewsClient
import es.guardianos.senior.data.PreferencesManager
import es.guardianos.senior.data.RadioStations
import es.guardianos.senior.data.SeniorDatabase
import es.guardianos.senior.data.WeatherClient
import es.guardianos.senior.service.CompanionSpeaker
import es.guardianos.senior.service.PlaceLocator
import es.guardianos.senior.service.RadioService
import es.guardianos.senior.ui.components.SeniorScreenScaffold
import es.guardianos.senior.ui.components.SeniorTile
import es.guardianos.senior.ui.components.dialPhone
import es.guardianos.senior.ui.components.speakToSenior
import es.guardianos.senior.ui.scenes.formatDate
import es.guardianos.senior.ui.scenes.formatTime
import es.guardianos.senior.ui.scenes.pendingToday
import es.guardianos.senior.ui.theme.SeniorPalette
import es.guardianos.senior.ui.theme.SeniorShape
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * PREGUNTAR: un solo boton para hablar. Entiende la hora, la fecha, el tiempo, las noticias, los
 * avisos, dónde está y "llama a X"; si no entiende, lo dice en vez de inventarse una respuesta.
 */
@Composable
fun AskScreen(
    context: Context,
    onClose: () -> Unit,
    viewModel: CaregiverViewModel = viewModel(),
) {
    val scope = rememberCoroutineScope()
    val caregivers by viewModel.caregivers.collectAsStateWithLifecycle()

    var heard by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("Pulsa el botón grande y dime qué necesitas.") }
    var listening by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    var callTarget by remember { mutableStateOf<CaregiverEntity?>(null) }

    val recognizer = remember(context) {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else {
            null
        }
    }

    val respondTo: (String) -> Unit = { phrase ->
        heard = phrase
        problem = null
        val directory = caregivers.map { caregiver ->
            DirectoryContact(
                id = caregiver.id,
                name = caregiver.name,
                phone = caregiver.phone,
                relation = caregiver.relation,
                isPrimary = caregiver.isPrimary,
            )
        }
        val command = VoiceCommands.parse(
            phrase,
            directory.map { it.name },
            ContactDirectory.relationSpeakers(directory),
        )
        scope.launch {
            val (text, target) = answerFor(context, command, caregivers)
            answer = text
            callTarget = target
            speakToSenior(scope, context, text)
        }
    }
    val latestRespond = rememberUpdatedState(respondTo)

    val listener = remember(recognizer) {
        object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                listening = true
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                listening = false
            }

            override fun onError(error: Int) {
                listening = false
                problem = "No te he oído bien. Pulsa otra vez y habla despacio."
            }

            override fun onResults(results: Bundle?) {
                listening = false
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (text.isBlank()) {
                    problem = "No te he entendido. Prueba otra vez."
                } else {
                    latestRespond.value(text)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.let { heard = it }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        }
    }

    val startListening: () -> Unit = {
        if (recognizer == null) {
            problem = "Este móvil no tiene reconocimiento de voz."
        } else {
            problem = null
            answer = "Te escucho…"
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            runCatching { recognizer.startListening(intent) }
        }
    }

    val askMicPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) startListening() else problem = "Sin micrófono no puedo oírte."
    }

    DisposableEffect(recognizer) {
        recognizer?.setRecognitionListener(listener)
        onDispose {
            CompanionSpeaker.stop()
            runCatching { recognizer?.destroy() }
        }
    }

    SeniorScreenScaffold(
        title = "PREGUNTAR",
        subtitle = "te escucho",
        onBack = onClose,
    ) {
        SeniorTile(
            iconRes = R.drawable.ic_mic,
            label = if (listening) "TE ESCUCHO…" else "TOCA Y HABLA",
            caption = if (listening) "habla ahora, sin prisa" else "y dime qué necesitas",
            topColor = if (listening) SeniorPalette.Warning else SeniorPalette.HelperViolet,
            bottomColor = if (listening) SeniorPalette.Warning else SeniorPalette.HelperVioletDeep,
            modifier = Modifier
                .fillMaxWidth()
                .height(168.dp),
            onClick = {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) startListening() else askMicPermission.launch(Manifest.permission.RECORD_AUDIO)
            },
        )

        if (heard.isNotBlank()) {
            Text(
                text = "Has dicho: «$heard»",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            )
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = SeniorShape.Card,
            color = SeniorPalette.Surface,
            shadowElevation = 1.dp,
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "TE CONTESTO",
                    style = MaterialTheme.typography.labelMedium,
                    color = SeniorPalette.HelperViolet,
                )
                Text(
                    text = answer,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = SeniorPalette.TextPrimary,
                )
            }
        }

        problem?.let { message ->
            InfoCard(title = "Prueba otra vez", body = message)
        }

        callTarget?.let { target ->
            SeniorTile(
                iconRes = R.drawable.ic_call,
                label = "LLAMAR A ${target.name.uppercase()}",
                caption = "se abre el marcador",
                topColor = SeniorPalette.CallGreen,
                bottomColor = SeniorPalette.CallGreenDeep,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp),
                onClick = { dialPhone(context, target.phone) },
            )
        }

        SeniorTile(
            iconRes = R.drawable.ic_radio,
            label = "REPETIR",
            caption = "la respuesta en voz alta",
            topColor = SeniorPalette.PhotoBlue,
            bottomColor = SeniorPalette.PhotoBlueDeep,
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp),
            onClick = { speakToSenior(scope, context, answer) },
        )

        Text(
            text = "Puedes decir: «¿Qué hora es?», «El tiempo», «Las noticias», «¿Dónde estoy?», " +
                "«Llama a Pilar» o «Llama a mi hija».",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
        )
    }
}

/**
 * Respuesta a cada frase. Se devuelve tambien el familiar cuando toca llamar, para poder enseñar un
 * boton verde grande: llamar de golpe por una frase mal oída seria peor que pedir un toque mas.
 */
private suspend fun answerFor(
    context: Context,
    command: VoiceCommand,
    caregivers: List<CaregiverEntity>,
): Pair<String, CaregiverEntity?> {
    val now = Calendar.getInstance()
    return when (command.intent) {
        VoiceIntent.TIME -> "Son las ${formatTime(now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE))}." to null
        VoiceIntent.DATE -> "Hoy es ${formatDate(now)}." to null

        VoiceIntent.WEATHER -> {
            val snapshot = WeatherClient.load(context)
            (snapshot?.speech() ?: "No he podido mirar el tiempo. Hace falta internet.") to null
        }

        VoiceIntent.NEWS -> {
            // Primero lo de tu zona (si la familia fijo una ciudad) y despues lo nacional.
            val localPlace = PreferencesManager.weatherPlace(context).first()?.name
            val headlines = NewsClient.load(perFeed = 2, localPlace = localPlace)
            newsSpeech(headlines) to null
        }

        VoiceIntent.REMINDERS -> {
            val reminders = SeniorDatabase.getInstance(context).reminderDao().getAllOnce()
            val pending = pendingToday(reminders, now)
            val text = when {
                pending.isEmpty() -> "No tienes avisos pendientes para hoy."
                pending.size == 1 -> {
                    val first = pending.first()
                    "Te queda un aviso: a las ${formatTime(first.hour, first.minute)}, ${first.content}."
                }
                else -> {
                    val first = pending.first()
                    "Te quedan ${pending.size} avisos. El siguiente: a las " +
                        "${formatTime(first.hour, first.minute)}, ${first.content}."
                }
            }
            text to null
        }

        VoiceIntent.WHERE_AM_I -> {
            val place = PlaceLocator.current(context, fresh = true)
            val address = place?.address
            val text = if (address != null) {
                if (place?.fresh == true) {
                    "Ahora mismo estás en $address."
                } else {
                    "La última posición que sé es $address."
                }
            } else {
                "No he podido saber dónde estás. Sal a la calle un momento y prueba otra vez."
            }
            text to null
        }

        VoiceIntent.CALL -> {
            val name = command.contactName
            val target = name?.let { spoken ->
                caregivers.firstOrNull { it.name.equals(spoken, ignoreCase = true) }
                    ?: caregivers.firstOrNull { it.name.contains(spoken, ignoreCase = true) }
            }
            if (target != null) {
                "¿Llamo a ${target.name}? Pulsa el botón verde." to target
            } else {
                "No sé a quién llamar. Dime el nombre de la persona." to null
            }
        }

        VoiceIntent.RADIO -> {
            val station = RadioStations.ALL.first()
            RadioService.play(context, station.id)
            "Poniendo ${station.name}." to null
        }

        VoiceIntent.UNKNOWN -> "No te he entendido. Puedes decir: ¿qué hora es?, el tiempo, " +
            "las noticias, dónde estoy o llama a mi hija." to null
    }
}
