package es.guardianos.senior.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import es.guardianos.senior.service.CompanionSpeaker
import es.guardianos.senior.ui.screens.CallScreen
import es.guardianos.senior.ui.theme.GuardianOSSeniorTheme

/**
 * Pantalla LLAMAR: la agenda de casa con el papel de cada uno (hija, hijo, cuidador, médico,
 * vecino...) para no tener que buscar entre nombres.
 */
class CallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CompanionSpeaker.initialize(this)
        setContent {
            GuardianOSSeniorTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    CallScreen(context = this, onClose = { finish() })
                }
            }
        }
    }

    override fun onStop() {
        // Al abrir el marcador el mayor ya no necesita que le sigamos hablando.
        CompanionSpeaker.stop()
        super.onStop()
    }
}
