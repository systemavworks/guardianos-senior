package es.guardianos.senior.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import es.guardianos.senior.service.CompanionSpeaker
import es.guardianos.senior.ui.screens.NewsScreen
import es.guardianos.senior.ui.theme.GuardianOSSeniorTheme

/** Titulares en pantalla grande, con opcion de escucharlos. */
class NewsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CompanionSpeaker.initialize(this)
        setContent {
            GuardianOSSeniorTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    NewsScreen(context = this, onClose = { finish() })
                }
            }
        }
    }

    override fun onStop() {
        CompanionSpeaker.stop()
        super.onStop()
    }
}
