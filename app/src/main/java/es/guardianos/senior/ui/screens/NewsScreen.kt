package es.guardianos.senior.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import es.guardianos.senior.R
import es.guardianos.senior.data.NewsClient
import es.guardianos.senior.data.NewsHeadline
import es.guardianos.senior.data.PreferencesManager
import es.guardianos.senior.ui.CaregiverSettingsActivity
import es.guardianos.senior.ui.components.SeniorScreenScaffold
import es.guardianos.senior.ui.components.SeniorTabPill
import es.guardianos.senior.ui.components.SeniorTile
import es.guardianos.senior.ui.components.speakToSenior
import es.guardianos.senior.ui.theme.SeniorPalette
import es.guardianos.senior.ui.theme.SeniorShape
import kotlinx.coroutines.flow.first

/**
 * NOTICIAS: solo titulares, en letra grande y con la opcion de oirlos. Nada de enlaces ni de
 * scroll infinito: si un periodico no responde, se muestran los otros.
 */
@Composable
fun NewsScreen(context: Context, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var headlines by remember { mutableStateOf<List<NewsHeadline>?>(null) }
    var loading by remember { mutableStateOf(true) }
    var attempt by remember { mutableIntStateOf(0) }
    var localMode by remember { mutableStateOf(true) }
    var firstResume by remember { mutableStateOf(true) }

    val configured by PreferencesManager.weatherPlace(context)
        .collectAsStateWithLifecycle(initialValue = null)

    // Al volver del panel (donde se cambia la ciudad) se buscan otra vez las noticias.
    LifecycleResumeEffect(Unit) {
        if (firstResume) firstResume = false else attempt += 1
        onPauseOrDispose { }
    }

    LaunchedEffect(attempt, localMode) {
        loading = true
        val place = if (localMode) PreferencesManager.weatherPlace(context).first()?.name else null
        headlines = NewsClient.load(perFeed = 3, localPlace = place)
        loading = false
    }

    SeniorScreenScaffold(
        title = "NOTICIAS",
        subtitle = if (localMode) "tu zona y España" else "los titulares de hoy",
        onBack = onClose,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SeniorTabPill(
                label = "MI ZONA",
                selected = localMode,
                onClick = { localMode = true },
            )
            SeniorTabPill(
                label = "SOLO ESPAÑA",
                selected = !localMode,
                onClick = { localMode = false },
            )
        }

        if (localMode && configured == null) {
            InfoCard(
                title = "Aún no hay ciudad",
                body = "La familia puede fijarla en el panel para ver primero las noticias de tu " +
                    "zona. Mientras tanto se ven las de España.",
            )
            SeniorTile(
                iconRes = R.drawable.ic_place,
                label = "PONER MI CIUDAD",
                caption = "en el panel de la familia",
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

        when {
            loading -> LoadingCard("Buscando las noticias…")

            headlines.isNullOrEmpty() -> Surface(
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
                        text = "No se han podido leer las noticias",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Hace falta internet. Prueba a actualizar en un momento.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            else -> LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 4.dp),
            ) {
                items(headlines.orEmpty(), key = { it.source + it.title }) { headline ->
                    NewsCard(headline)
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SeniorTile(
                iconRes = R.drawable.ic_radio,
                label = "OÍR",
                caption = "los titulares",
                topColor = SeniorPalette.HelperViolet,
                bottomColor = SeniorPalette.HelperVioletDeep,
                modifier = Modifier
                    .weight(1f)
                    .height(96.dp),
                onClick = {
                    val text = headlines?.let { newsSpeech(it) } ?: "Todavía no tengo noticias."
                    speakToSenior(scope, context, text)
                },
            )
            SeniorTile(
                iconRes = R.drawable.ic_news,
                label = "OTRA VEZ",
                caption = "buscar otras",
                topColor = SeniorPalette.MessageTeal,
                bottomColor = SeniorPalette.MessageTealDeep,
                modifier = Modifier
                    .weight(1f)
                    .height(96.dp),
                onClick = { attempt += 1 },
            )
        }
    }
}

@Composable
private fun NewsCard(headline: NewsHeadline) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = SeniorShape.Card,
        color = SeniorPalette.Surface,
        shadowElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = headline.source.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = SeniorPalette.MessageTeal,
            )
            Text(
                text = headline.title,
                style = MaterialTheme.typography.titleLarge,
                color = SeniorPalette.TextPrimary,
            )
        }
    }
}
