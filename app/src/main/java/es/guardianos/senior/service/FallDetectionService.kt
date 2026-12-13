package es.guardianos.senior.service
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import es.guardianos.senior.R
import es.guardianos.senior.data.PreferencesManager
import es.guardianos.senior.ui.MainActivity
import kotlinx.coroutines.*
import kotlin.math.sqrt

/**
 * Vigilancia de caidas y aviso de emergencia.
 *
 * El acelerometro detecta el golpe y el movil habla en voz alta para que el mayor pueda pararlo. Si
 * no lo para en [PANIC_SECONDS] segundos, se avisa a la familia por SMS y se abre la pantalla de
 * emergencia, que es quien marca el 112.
 *
 * El 112 no se marca desde aqui: un servicio no puede abrir una actividad desde Android 10, y el
 * `startActivity(tel:112)` que habia antes se descartaba en silencio. Ahora se pide una notificacion
 * a pantalla completa, que si abre la pantalla de emergencia aunque el movil este bloqueado.
 *
 * El servicio **no se apaga** despues de avisar: el mayor sigue vigilado (con un enfriamiento para no
 * repetir el aviso con cada bache del autobus).
 */
class FallDetectionService : Service(), SensorEventListener {
    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var countdownJob: Job? = null
    private var impactThreshold = 15.0f // valor por defecto; se sobreescribe al iniciar

    /** Ultimo texto de la notificacion permanente (cambia durante la cuenta atras). */
    @Volatile private var statusText = DEFAULT_STATUS

    /** Momento del ultimo golpe atendido: evita avisar dos veces del mismo susto. */
    @Volatile private var lastPanicAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            // "ESTOY BIEN" en la notificacion: se para el aviso pero se sigue vigilando.
            ACTION_STOP -> stopPanicCountdown()
            // "DEJAR DE VIGILAR": apaga la vigilancia hasta que se vuelva a encender.
            ACTION_DISABLE -> {
                scope.launch { PreferencesManager.setFallWatchEnabled(applicationContext, false) }
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_STICKY
    }

    /**
     * Android 14 exige declarar el tipo al pasar a primer plano. El servicio usa "specialUse"
     * (deteccion de caidas), asi que sin este tipo startForeground lanzaba una excepcion y el
     * servicio moria nada mas arrancar.
     */
    private fun startAsForeground() {
        val notification = buildServiceNotification(statusText)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, 0)
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        createNotificationChannel()
        startAsForeground()
        // La pantalla de inicio lee esta preferencia: asi no dice "VIGILANCIA ACTIVA" si el
        // servicio se ha caido, y la vigilancia vuelve sola tras reiniciar el movil.
        scope.launch { PreferencesManager.setFallWatchEnabled(applicationContext, true) }

        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
        sensorManager?.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI)

        // Leer la sensibilidad guardada por el usuario
        scope.launch {
            PreferencesManager.fallSensitivity(applicationContext).collect { value ->
                impactThreshold = value
            }
        }
    }

    override fun onDestroy() {
        isRunning = false
        sensorManager?.unregisterListener(this)
        scope.cancel()
        super.onDestroy()
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type != Sensor.TYPE_LINEAR_ACCELERATION) return
        val magnitude = sqrt(
            event.values[0] * event.values[0] +
            event.values[1] * event.values[1] +
            event.values[2] * event.values[2]
        )
        if (magnitude > impactThreshold) {
            Log.d(TAG, "Impacto detectado: $magnitude")
            triggerPanicCountdown()
        }
    }

    /**
     * Golpe detectado: se avisa en voz alta y corre la cuenta atras. El mismo golpe no vuelve a
     * disparar el aviso durante [PANIC_COOLDOWN_MS]: un autobus con baches no es una caida.
     */
    private fun triggerPanicCountdown() {
        val now = System.currentTimeMillis()
        if (now - lastPanicAt < PANIC_COOLDOWN_MS) return
        lastPanicAt = now

        countdownJob?.cancel()
        countdownJob = scope.launch {
            CompanionSpeaker.initialize(applicationContext)
            CompanionSpeaker.speak(
                "He notado un golpe. Si estás bien, pulsa ESTOY BIEN en la notificación. " +
                    "Si no, aviso a tu familia y llamo al 112.",
                flush = true,
            )
            for (left in PANIC_SECONDS downTo 1) {
                updateNotification(
                    "¿Estás bien? Aviso a tu familia en $left segundos. " +
                        "Pulsa ESTOY BIEN si estás bien."
                )
                delay(1_000)
            }
            if (isActive) {
                askForHelp()
                // La cuenta ya se ha usado: un ESTOY BIEN posterior no debe apuntar una cancelacion.
                countdownJob = null
            }
        }
    }

    /**
     * Avisa a la familia por SMS y abre la pantalla de emergencia (que es quien marca el 112).
     *
     * Se manda primero el SMS: si el mayor no puede hablar, la familia ya sabe que pasa algo. Si el
     * sistema no deja abrir la pantalla a pantalla completa (permiso retirado en Android 14), al
     * menos queda el mensaje y el registro de auditoria, y la notificacion se puede tocar.
     */
    private fun askForHelp() {
        val app = applicationContext
        updateNotification("Avisando a tu familia y abriendo el 112…")
        scope.launch {
            val report = EmergencyDispatcher.notifyFamily(app, EmergencyKind.FALL)
            val message = if (report.sentTo.isEmpty()) {
                "Caída detectada. Abriendo el teléfono para llamar al 112."
            } else {
                "Caída detectada. Avisada la familia. Abriendo el 112."
            }
            LoudNotificationHelper.sendLoudAlert(
                context = app,
                title = "EMERGENCIA",
                message = message,
                type = "fall_emergency",
                silent = false,
                fullScreenIntent = EmergencyDispatcher.activityIntent(
                    context = app,
                    kind = EmergencyKind.FALL,
                    skipCountdown = true,
                ),
            )
            if (!canOpenFullScreen()) {
                // Sin pantalla de emergencia no habra parte con la llamada: se guarda lo que si ha
                // pasado (el SMS) para que la familia lo vea en el panel.
                EmergencyDispatcher.record(app, report)
            }
            updateNotification(DEFAULT_STATUS)
        }
    }

    /** El mayor ha pulsado ESTOY BIEN: se para el aviso y se sigue vigilando. */
    private fun stopPanicCountdown() {
        val wasCounting = countdownJob != null
        countdownJob?.cancel()
        countdownJob = null
        if (!wasCounting) {
            // No habia ninguna cuenta atras en marcha: nada que apuntar ni que decir.
            updateNotification(DEFAULT_STATUS)
            return
        }
        CompanionSpeaker.speak("De acuerdo. No aviso a nadie.", flush = true)
        scope.launch { EmergencyDispatcher.recordCancelled(applicationContext, EmergencyKind.FALL) }
        updateNotification(DEFAULT_STATUS)
    }

    /** Recoloca la notificacion permanente con un texto nuevo. */
    private fun updateNotification(text: String) {
        statusText = text
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildServiceNotification(text))
    }

    /**
     * Android 14 deja retirar a mano el permiso de pantalla completa. Si no lo tiene, la notificacion
     * se queda arriba y hay que tocarla: se dice en el registro en vez de fingir que se aviso.
     */
    private fun canOpenFullScreen(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return manager.canUseFullScreenIntent()
    }

    private fun buildServiceNotification(text: String) = NotificationCompat.Builder(this, "fall_channel")
        .setContentTitle("🛡️ GuardianOS Senior")
        .setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
        .setSmallIcon(R.drawable.ic_emergency)
        .setContentIntent(
            PendingIntent.getActivity(
                this, 0,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        .addAction(
            0,
            "ESTOY BIEN",
            PendingIntent.getService(
                this,
                1,
                Intent(this, FallDetectionService::class.java).setAction(ACTION_STOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        .addAction(
            0,
            "DEJAR DE VIGILAR",
            PendingIntent.getService(
                this,
                2,
                Intent(this, FallDetectionService::class.java).setAction(ACTION_DISABLE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        .setCategory(NotificationCompat.CATEGORY_ALARM)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        // La cuenta atras reescribe el texto cada segundo: sin esto el movil pitaba sin parar.
        .setOnlyAlertOnce(true)
        .build()

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "fall_channel", "Emergencia", NotificationManager.IMPORTANCE_HIGH
            )
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(channel)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    companion object {
        const val TAG = "FallDetection"

        /** Identificador de la notificacion permanente del servicio. */
        const val NOTIFICATION_ID = 1

        /** Accion del boton ESTOY BIEN: para la cuenta atras sin apagar la vigilancia. */
        const val ACTION_STOP = "es.guardianos.senior.STOP_FALL_WATCH"

        /** Accion del boton DEJAR DE VIGILAR: apaga la vigilancia del todo. */
        const val ACTION_DISABLE = "es.guardianos.senior.DISABLE_FALL_WATCH"

        /** Segundos para contestar antes de avisar a la familia y abrir el 112. */
        private const val PANIC_SECONDS = 10

        /** Tras un aviso no se vuelve a avisar por otro golpe hasta pasado este rato. */
        private const val PANIC_COOLDOWN_MS = 60_000L

        /** Texto de la notificacion cuando no hay ninguna emergencia en curso. */
        const val DEFAULT_STATUS = "Vigilando caídas. Si has tenido un golpe, pulsa ESTOY BIEN."

        /** True mientras el servicio esta escuchando el acelerometro. */
        @Volatile var isRunning = false
    }
}
