package es.guardianos.senior.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import es.guardianos.senior.data.PreferencesManager
import es.guardianos.senior.service.CompanionSpeaker
import es.guardianos.senior.service.FallDetectionService
import es.guardianos.senior.service.LoudNotificationHelper
import es.guardianos.senior.service.MemoryReminderWorker
import es.guardianos.senior.service.QuietHoursManager
import es.guardianos.senior.service.SeniorCareManager
import es.guardianos.senior.ui.theme.GuardianOSSeniorTheme
import es.guardianos.senior.ui.scenes.HomeScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LoudNotificationHelper.initChannel(this)
        CompanionSpeaker.initialize(this)
        MemoryReminderWorker.scheduleDaily(this)
        lifecycleScope.launch {
            SeniorCareManager.seedDefaultPlan(applicationContext)
            // Al abrir la app se revisa el modo tranquilo: puede haber cambiado la hora o faltar la
            // alarma desde el ultimo cambio.
            QuietHoursManager.sync(applicationContext)
            // Y se vuelven a poner las alarmas de los avisos. Cerrar la app a la fuerza borra todas
            // las alarmas del sistema: sin esto, la pastilla de las 9 no volveria a sonar.
            MemoryReminderWorker.rescheduleAll(applicationContext)
            // La vigilancia de caidas tambien se recupera sola si el sistema la habia parado.
            if (!FallDetectionService.isRunning &&
                PreferencesManager.fallWatchEnabledNow(applicationContext)
            ) {
                ContextCompat.startForegroundService(
                    applicationContext,
                    Intent(applicationContext, FallDetectionService::class.java),
                )
            }
        }

        setContent {
            GuardianOSSeniorTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    HomeScreen(context = this)
                }
            }
        }
    }
}
