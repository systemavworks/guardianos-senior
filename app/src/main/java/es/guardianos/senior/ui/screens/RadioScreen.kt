package es.guardianos.senior.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import es.guardianos.senior.R
import es.guardianos.senior.data.RadioStation
import es.guardianos.senior.data.RadioStations
import es.guardianos.senior.service.RadioPlayer
import es.guardianos.senior.service.RadioService
import es.guardianos.senior.service.RadioState
import es.guardianos.senior.ui.components.SeniorScreenScaffold
import es.guardianos.senior.ui.components.SeniorTile
import es.guardianos.senior.ui.theme.SeniorPalette
import es.guardianos.senior.ui.theme.SeniorShape

/**
 * RADIO: una emisora por boton, sin diales ni sintonizador. Suena en segundo plano con una
 * notificacion que la puede parar, y si el enlace falla se dice en castellano.
 */
@Composable
fun RadioScreen(context: Context, onClose: () -> Unit) {
    val state by RadioPlayer.state.collectAsStateWithLifecycle()
    val playing = (state as? RadioState.Playing)?.station
    val connecting = (state as? RadioState.Connecting)?.station
    val failed = (state as? RadioState.Failed)?.station

    SeniorScreenScaffold(
        title = "RADIO",
        subtitle = when {
            playing != null -> "sonando: ${playing.name}"
            connecting != null -> "conectando con ${connecting.name}…"
            else -> "elige una emisora"
        },
        onBack = onClose,
    ) {
        if (playing != null || connecting != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = SeniorShape.Card,
                color = SeniorPalette.HelperViolet,
                shadowElevation = 2.dp,
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = if (playing != null) "ESTÁ SONANDO" else "CONECTANDO…",
                        style = MaterialTheme.typography.labelMedium,
                        color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.9f),
                    )
                    Text(
                        text = (playing ?: connecting)?.name.orEmpty(),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = androidx.compose.ui.graphics.Color.White,
                    )
                }
            }
            SeniorTile(
                iconRes = R.drawable.ic_radio,
                label = "PARAR LA RADIO",
                caption = "dejar de oír",
                topColor = SeniorPalette.DangerRed,
                bottomColor = SeniorPalette.DangerRedDeep,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp),
                onClick = { RadioService.stop(context) },
            )
        }

        if (failed != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = SeniorShape.Card,
                color = SeniorPalette.Surface,
                shadowElevation = 1.dp,
            ) {
                Text(
                    text = "No se ha podido poner ${failed.name}. Prueba con otra emisora.",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            RadioStations.ALL.forEach { station ->
                StationButton(station = station, onPlay = { RadioService.play(context, station.id) })
            }
        }

        Text(
            text = "La radio sigue sonando si sales de esta pantalla. Para pararla, pulsa PARAR LA RADIO.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun StationButton(station: RadioStation, onPlay: () -> Unit) {
    SeniorTile(
        iconRes = R.drawable.ic_radio,
        label = station.name.uppercase(),
        caption = station.caption,
        topColor = SeniorPalette.HelperViolet,
        bottomColor = SeniorPalette.HelperVioletDeep,
        modifier = Modifier
            .fillMaxWidth()
            .height(116.dp),
        onClick = onPlay,
    )
}
