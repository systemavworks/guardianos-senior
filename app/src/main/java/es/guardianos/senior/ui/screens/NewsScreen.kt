package es.guardianos.senior.ui.screens

import android.content.Context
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import es.guardianos.senior.R
import es.guardianos.senior.data.NewsClient
import es.guardianos.senior.data.NewsHeadline
import es.guardianos.senior.ui.components.SeniorScreenScaffold
import es.guardianos.senior.ui.components.SeniorTile
import es.guardianos.senior.ui.components.speakToSenior
import es.guardianos.senior.ui.theme.SeniorPalette
import es.guardianos.senior.ui.theme.SeniorShape

/**
 * NOTICIAS: solo titulares, en letra grande y con la opcion de oirlos. Nada de enlaces ni de
 * scroll infinito: si un periodico no responde, se muestran los otros.
 */
@Composable
fun NewsScreen(context: Context, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var headlines by remember { mutableStateOf<List<NewsHeadline>?>(null) }
    var loading by remember { mutableStateOf(true) }
    var attempt by remember { mutableStateOf(0) }

    LaunchedEffect(attempt) {
        loading = true
        headlines = NewsClient.load(perFeed = 3)
        loading = false
    }

    SeniorScreenScaffold(
        title = "NOTICIAS",
        subtitle = "los titulares de hoy",
        onBack = onClose,
    ) {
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
