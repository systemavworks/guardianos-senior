package es.guardianos.senior.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import es.guardianos.senior.service.CompanionSpeaker
import es.guardianos.senior.ui.screens.WhereAmIScreen
import es.guardianos.senior.ui.theme.GuardianOSSeniorTheme

/** "¿Dónde estoy?": dirección grande y aviso a la familia por SMS. */
class WhereAmIActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CompanionSpeaker.initialize(this)
        setContent {
            GuardianOSSeniorTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    WhereAmIScreen(context = this, onClose = { finish() })
                }
            }
        }
    }

    override fun onStop() {
        CompanionSpeaker.stop()
        super.onStop()
    }
}
