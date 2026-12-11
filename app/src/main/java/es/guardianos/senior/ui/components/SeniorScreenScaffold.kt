package es.guardianos.senior.ui.components

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import es.guardianos.senior.data.PreferencesManager
import es.guardianos.senior.service.CompanionSpeaker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Cabecera comun de las pantallas nuevas: VOLVER siempre a la vista, titulo grande y, si hace falta,
 * un boton a la derecha. Usa safeDrawing (no solo las barras) para no meterse bajo la camara en los
 * moviles con pantalla recortada.
 */
@Composable
fun SeniorScreenScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SeniorBackButton(onClick = onBack)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                    )
                }
            }
            action?.invoke()
        }
        content()
    }
}

/**
 * Lee algo en voz alta porque el mayor acaba de pulsar OÍR o REPETIR: en ese momento quiere oír,
 * aunque tuviera la voz apagada, así que se enciende y se recuerda.
 */
fun speakToSenior(scope: CoroutineScope, context: Context, text: String) {
    if (text.isBlank()) return
    CompanionSpeaker.setMuted(false)
    CompanionSpeaker.speak(text, flush = true)
    scope.launch { PreferencesManager.setVoiceEnabled(context, true) }
}
