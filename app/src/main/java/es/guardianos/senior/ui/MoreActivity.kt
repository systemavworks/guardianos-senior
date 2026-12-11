package es.guardianos.senior.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import es.guardianos.senior.ui.screens.MoreScreen
import es.guardianos.senior.ui.theme.GuardianOSSeniorTheme

/** "Más cosas": tiempo, noticias, radio, dónde estoy y linterna. */
class MoreActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            GuardianOSSeniorTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    MoreScreen(context = this, onClose = { finish() })
                }
            }
        }
    }
}
