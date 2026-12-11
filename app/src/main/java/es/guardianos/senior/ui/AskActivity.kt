package es.guardianos.senior.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import es.guardianos.senior.service.CompanionSpeaker
import es.guardianos.senior.ui.screens.AskScreen
import es.guardianos.senior.ui.theme.GuardianOSSeniorTheme

/**
 * PREGUNTAR por voz. Es el boton mas grande de la pantalla de inicio porque es el que sustituye a
 * "no sé usar esto": se habla y la app contesta.
 */
class AskActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CompanionSpeaker.initialize(this)
        setContent {
            GuardianOSSeniorTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    AskScreen(context = this, onClose = { finish() })
                }
            }
        }
    }

    override fun onStop() {
        CompanionSpeaker.stop()
        super.onStop()
    }
}
