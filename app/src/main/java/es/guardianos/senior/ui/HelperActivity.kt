package es.guardianos.senior.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import es.guardianos.senior.service.CompanionSpeaker
import es.guardianos.senior.ui.screens.HelperScreen
import es.guardianos.senior.ui.theme.GuardianOSSeniorTheme

/**
 * Pantalla del ayudante. Se abre desde el boton AYUDANTE de la pantalla de inicio y es el unico
 * sitio donde el mayor puede pedir que le repitan la voz o confirmar lo que le toca hoy.
 */
class HelperActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CompanionSpeaker.initialize(this)
        setContent {
            GuardianOSSeniorTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    HelperScreen(
                        context = this,
                        onClose = { finish() },
                    )
                }
            }
        }
    }

    override fun onStop() {
        // Al salir del ayudante se corta la voz; si no, seguiria hablando en la pantalla de inicio.
        CompanionSpeaker.stop()
        super.onStop()
    }
}
