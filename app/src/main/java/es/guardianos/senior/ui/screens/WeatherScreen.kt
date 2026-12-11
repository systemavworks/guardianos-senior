package es.guardianos.senior.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import es.guardianos.senior.R
import es.guardianos.senior.core.weather.WeatherSymbols
import es.guardianos.senior.data.WeatherClient
import es.guardianos.senior.data.WeatherSnapshot
import es.guardianos.senior.ui.CaregiverSettingsActivity
import es.guardianos.senior.ui.components.SeniorScreenScaffold
import es.guardianos.senior.ui.components.SeniorTile
import es.guardianos.senior.ui.components.speakToSenior
import es.guardianos.senior.ui.theme.SeniorPalette
import es.guardianos.senior.ui.theme.SeniorShape
import kotlin.math.roundToInt

/**
 * EL TIEMPO: un numero enorme, qué es (sol, lluvia…) y tres días. Si no hay internet se dice claro y
 * se ofrece reintentar, en vez de enseñar una pantalla vacía.
 */
@Composable
fun WeatherScreen(context: Context, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var snapshot by remember { mutableStateOf<WeatherSnapshot?>(null) }
    var loading by remember { mutableStateOf(true) }
    var loadKey by remember { mutableIntStateOf(0) }
    var firstResume by remember { mutableStateOf(true) }

    // Al volver del panel (donde la familia cambia la ciudad) se mira el tiempo otra vez.
    LifecycleResumeEffect(Unit) {
        if (firstResume) firstResume = false else loadKey += 1
        onPauseOrDispose { }
    }

    LaunchedEffect(loadKey) {
        loading = true
        snapshot = WeatherClient.load(context)
        loading = false
    }

    SeniorScreenScaffold(
        title = "EL TIEMPO",
        subtitle = snapshot?.let { "en ${it.place}" } ?: "mirando el cielo…",
        onBack = onClose,
    ) {
        when {
            loading -> LoadingCard("Mirando el tiempo…")

            snapshot == null -> Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = SeniorShape.Card,
                color = SeniorPalette.Surface,
                shadowElevation = 1.dp,
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "No se ha podido mirar el tiempo",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Hace falta internet. Si tienes datos o wifi, vuelve a intentarlo.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            else -> WeatherNowCard(snapshot!!)
        }

        snapshot?.let { if (!loading) WeatherDaysCard(it) }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SeniorTile(
                iconRes = R.drawable.ic_radio,
                label = "OÍR",
                caption = "el tiempo en voz alta",
                topColor = SeniorPalette.HelperViolet,
                bottomColor = SeniorPalette.HelperVioletDeep,
                modifier = Modifier
                    .weight(1f)
                    .height(96.dp),
                onClick = {
                    val text = snapshot?.speech() ?: "Todavía no tengo el tiempo."
                    speakToSenior(scope, context, text)
                },
            )
            SeniorTile(
                iconRes = R.drawable.ic_weather,
                label = "OTRA VEZ",
                caption = "volver a mirar",
                topColor = SeniorPalette.PhotoBlue,
                bottomColor = SeniorPalette.PhotoBlueDeep,
                modifier = Modifier
                    .weight(1f)
                    .height(96.dp),
                onClick = { loadKey += 1 },
            )
        }

        // La ciudad la fija la familia en el panel: aqui solo se avisa y se lleva hasta alli.
        SeniorTile(
            iconRes = R.drawable.ic_place,
            label = "CAMBIAR CIUDAD",
            caption = snapshot?.place?.let { "ahora: $it" } ?: "la elige la familia",
            topColor = SeniorPalette.MessageTeal,
            bottomColor = SeniorPalette.MessageTealDeep,
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp),
            onClick = {
                context.startActivity(
                    Intent(context, CaregiverSettingsActivity::class.java)
                        .putExtra(CaregiverSettingsActivity.EXTRA_TAB, 1)
                )
            },
        )
    }
}

@Composable
internal fun LoadingCard(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = SeniorShape.Card,
        color = SeniorPalette.Surface,
        shadowElevation = 1.dp,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
        )
    }
}

@Composable
private fun WeatherNowCard(snapshot: WeatherSnapshot) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = SeniorShape.Card,
        color = SeniorPalette.PhotoBlue,
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "AHORA",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.9f),
                    letterSpacing = 1.4.sp,
                )
                Text(
                    text = "${snapshot.temperature.roundToInt()}°",
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 64.sp),
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Text(
                    text = WeatherSymbols.describe(snapshot.symbolCode),
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                )
            }
            Icon(
                painter = painterResource(id = R.drawable.ic_weather),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(64.dp),
            )
        }
    }
}

@Composable
private fun WeatherDaysCard(snapshot: WeatherSnapshot) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = SeniorShape.Card,
        color = SeniorPalette.Surface,
        shadowElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            snapshot.days.forEach { day ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = dayLabel(day.isoDate),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = SeniorPalette.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${day.maxTemperature.roundToInt()}° / ${day.minTemperature.roundToInt()}°",
                        style = MaterialTheme.typography.titleLarge,
                        color = SeniorPalette.TextPrimary,
                    )
                    Spacer(modifier = Modifier.size(10.dp))
                    Text(
                        text = WeatherSymbols.describe(day.symbolCode).lowercase(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1.2f),
                    )
                }
            }
        }
    }
}
