package es.guardianos.senior.ui.screens

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import es.guardianos.senior.R
import es.guardianos.senior.service.Flashlight
import es.guardianos.senior.ui.CameraActivity
import es.guardianos.senior.ui.NewsActivity
import es.guardianos.senior.ui.RadioActivity
import es.guardianos.senior.ui.WeatherActivity
import es.guardianos.senior.ui.WhereAmIActivity
import es.guardianos.senior.ui.components.SeniorScreenScaffold
import es.guardianos.senior.ui.components.SeniorTile
import es.guardianos.senior.ui.theme.SeniorPalette

/**
 * MÁS COSAS: el resto de la vida diaria sin salir del launcher. Nada de ajustes ni de tiendas de
 * apps: el tiempo, los titulares, la radio, dónde está y la linterna. Todo abre y vuelve aquí.
 */
@Composable
fun MoreScreen(context: Context, onClose: () -> Unit) {
    var torchOn by remember { mutableStateOf(Flashlight.isOn()) }
    val hasTorch = remember { Flashlight.isAvailable(context) }
    val hasCamera = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }

    SeniorScreenScaffold(
        title = "MÁS COSAS",
        subtitle = "sin miedo",
        onBack = onClose,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SeniorTile(
                iconRes = R.drawable.ic_weather,
                label = "EL TIEMPO",
                caption = "hoy y mañana",
                topColor = SeniorPalette.PhotoBlue,
                bottomColor = SeniorPalette.PhotoBlueDeep,
                modifier = Modifier
                    .weight(1f)
                    .height(116.dp),
                onClick = { context.startActivity(Intent(context, WeatherActivity::class.java)) },
            )
            SeniorTile(
                iconRes = R.drawable.ic_news,
                label = "NOTICIAS",
                caption = "en voz alta",
                topColor = SeniorPalette.MessageTeal,
                bottomColor = SeniorPalette.MessageTealDeep,
                modifier = Modifier
                    .weight(1f)
                    .height(116.dp),
                onClick = { context.startActivity(Intent(context, NewsActivity::class.java)) },
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SeniorTile(
                iconRes = R.drawable.ic_radio,
                label = "RADIO",
                caption = "música y noticias",
                topColor = SeniorPalette.HelperViolet,
                bottomColor = SeniorPalette.HelperVioletDeep,
                modifier = Modifier
                    .weight(1f)
                    .height(116.dp),
                onClick = { context.startActivity(Intent(context, RadioActivity::class.java)) },
            )
            SeniorTile(
                iconRes = R.drawable.ic_place,
                label = "DÓNDE",
                caption = "estoy y avisar",
                topColor = SeniorPalette.CallGreen,
                bottomColor = SeniorPalette.CallGreenDeep,
                modifier = Modifier
                    .weight(1f)
                    .height(116.dp),
                onClick = { context.startActivity(Intent(context, WhereAmIActivity::class.java)) },
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (hasCamera) {
                SeniorTile(
                    iconRes = R.drawable.ic_camera,
                    label = "CÁMARA",
                    caption = "para ver de cerca",
                    topColor = SeniorPalette.PhotoBlue,
                    bottomColor = SeniorPalette.PhotoBlueDeep,
                    modifier = Modifier
                        .weight(1f)
                        .height(116.dp),
                    onClick = { context.startActivity(Intent(context, CameraActivity::class.java)) },
                )
            }
            if (hasTorch) {
                SeniorTile(
                    iconRes = R.drawable.ic_flashlight,
                    label = "LINTERNA",
                    caption = if (torchOn) "toca para apagar" else "toca para encender",
                    topColor = if (torchOn) SeniorPalette.Warning else SeniorPalette.TextSecondary,
                    bottomColor = if (torchOn) SeniorPalette.Warning else SeniorPalette.TextPrimary,
                    modifier = Modifier
                        .weight(1f)
                        .height(116.dp),
                    onClick = {
                        val newState = !torchOn
                        if (Flashlight.set(context, newState)) torchOn = newState
                    },
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Para volver a lo de siempre, pulsa VOLVER.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
