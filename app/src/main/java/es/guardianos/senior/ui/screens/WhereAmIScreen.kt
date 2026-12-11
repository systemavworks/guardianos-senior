package es.guardianos.senior.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import es.guardianos.senior.R
import es.guardianos.senior.data.CaregiverViewModel
import es.guardianos.senior.service.PlaceInfo
import es.guardianos.senior.service.PlaceLocator
import es.guardianos.senior.ui.components.SeniorScreenScaffold
import es.guardianos.senior.ui.components.SeniorTile
import es.guardianos.senior.ui.components.speakToSenior
import es.guardianos.senior.ui.theme.SeniorPalette
import es.guardianos.senior.ui.theme.SeniorShape
import kotlin.math.roundToInt

/**
 * ¿DÓNDE ESTOY? Da la direccion en letra enorme y, con un boton, manda la posicion al familiar por
 * SMS. Nunca manda nada solo: el mayor ve el mensaje antes de enviarlo.
 */
@Composable
fun WhereAmIScreen(
    context: Context,
    onClose: () -> Unit,
    viewModel: CaregiverViewModel = viewModel(),
) {
    val caregivers by viewModel.caregivers.collectAsStateWithLifecycle()
    val primary = caregivers.firstOrNull { it.isPrimary } ?: caregivers.firstOrNull()
    val scope = rememberCoroutineScope()

    var place by remember { mutableStateOf<PlaceInfo?>(null) }
    var loading by remember { mutableStateOf(true) }
    var permissionDenied by remember { mutableStateOf(false) }
    var gpsEnabled by remember { mutableStateOf(true) }
    var attempt by remember { mutableStateOf(0) }

    val askPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) attempt += 1 else permissionDenied = true
    }

    LaunchedEffect(attempt) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
        permissionDenied = !granted
        if (!granted) {
            loading = false
            return@LaunchedEffect
        }
        gpsEnabled = PlaceLocator.isLocationEnabled(context)
        loading = true
        // Posicion de ahora: se espera al GPS hasta 12 s y, si no llega, se usa la ultima conocida.
        place = PlaceLocator.current(context, fresh = true)
        loading = false
    }

    SeniorScreenScaffold(
        title = "AQUÍ ESTOY",
        subtitle = "tu dirección",
        onBack = onClose,
    ) {
        when {
            loading -> LoadingCard("Buscando dónde estás…")

            permissionDenied -> InfoCard(
                title = "Necesito permiso para saber dónde estás",
                body = "No se manda a nadie. Solo se usa para decirte la calle y, si tú pulsas, avisar a tu familia.",
            )

            place == null -> InfoCard(
                title = "Todavía no sé dónde estás",
                body = "Sal a la calle un momento y vuelve a intentarlo.",
            )

            else -> Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = SeniorShape.Card,
                color = SeniorPalette.PhotoBlue,
                shadowElevation = 2.dp,
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "ESTÁS EN",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.9f),
                    )
                    Text(
                        text = place?.address ?: "Tu posición en el mapa",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(
                        text = when {
                            place?.fresh == true -> place?.accuracyMeters?.let { meters ->
                                "Posición de ahora (margen ±${meters.roundToInt()} m)"
                            } ?: "Posición de ahora"
                            else -> "Última posición conocida: puede no ser de ahora"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.92f),
                    )
                }
            }
        }

        if (!loading && !permissionDenied && !gpsEnabled) {
            InfoCard(
                title = "El GPS está apagado",
                body = "Enciéndelo para que la posición sea de ahora. Después pulsa OTRA VEZ.",
            )
        }

        val current = place
        if (current != null) {
            val phone = primary?.phone
            if (!phone.isNullOrBlank()) {
                SeniorTile(
                    iconRes = R.drawable.ic_messages,
                    label = "MANDAR A ${primary?.name?.uppercase() ?: "MI FAMILIA"}",
                    caption = "por SMS, con el mapa",
                    topColor = SeniorPalette.CallGreen,
                    bottomColor = SeniorPalette.CallGreenDeep,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp),
                    onClick = { sendPlaceBySms(context, phone, current) },
                )
            } else {
                Text(
                    text = "Aún no hay un familiar guardado. La familia puede añadirse en los ajustes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SeniorTile(
                iconRes = R.drawable.ic_radio,
                label = "OÍR",
                caption = "dónde estás",
                topColor = SeniorPalette.HelperViolet,
                bottomColor = SeniorPalette.HelperVioletDeep,
                modifier = Modifier
                    .weight(1f)
                    .height(96.dp),
                onClick = {
                    val text = place?.address?.let { address ->
                        if (place?.fresh == true) "Ahora mismo estás en $address." else "La última posición que sé es $address."
                    } ?: "Todavía no sé dónde estás. Sal a la calle un momento y vuelve a intentarlo."
                    speakToSenior(scope, context, text)
                },
            )
            if (permissionDenied) {
                SeniorTile(
                    iconRes = R.drawable.ic_place,
                    label = "PERMITIR",
                    caption = "usar la ubicación",
                    topColor = SeniorPalette.PhotoBlue,
                    bottomColor = SeniorPalette.PhotoBlueDeep,
                    modifier = Modifier
                        .weight(1f)
                        .height(96.dp),
                    onClick = { askPermission.launch(Manifest.permission.ACCESS_FINE_LOCATION) },
                )
            } else if (!gpsEnabled) {
                SeniorTile(
                    iconRes = R.drawable.ic_place,
                    label = "ACTIVAR GPS",
                    caption = "en los ajustes",
                    topColor = SeniorPalette.Warning,
                    bottomColor = SeniorPalette.Warning,
                    modifier = Modifier
                        .weight(1f)
                        .height(96.dp),
                    onClick = {
                        val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        runCatching { context.startActivity(intent) }
                    },
                )
            } else {
                SeniorTile(
                    iconRes = R.drawable.ic_place,
                    label = "OTRA VEZ",
                    caption = "volver a mirar",
                    topColor = SeniorPalette.PhotoBlue,
                    bottomColor = SeniorPalette.PhotoBlueDeep,
                    modifier = Modifier
                        .weight(1f)
                        .height(96.dp),
                    onClick = { attempt += 1 },
                )
            }
        }

        Text(
            text = "Nada se envía sin que tú lo mandes.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Tarjeta de aviso con lo que pasa y lo que puede hacer el mayor. */
@Composable
internal fun InfoCard(title: String, body: String) {
    Surface(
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
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Abre el mensajes del móvil con el texto ya escrito y el número del familiar puesto. */
private fun sendPlaceBySms(context: Context, phone: String, place: PlaceInfo) {
    val text = buildString {
        append("Estoy en ")
        append(place.address ?: "esta ubicación")
        append(". Mira el mapa: ")
        append(place.mapsUrl)
    }
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phone")).apply {
        putExtra("sms_body", text)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching { context.startActivity(intent) }
}
