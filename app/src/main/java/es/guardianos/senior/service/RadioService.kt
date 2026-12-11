package es.guardianos.senior.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import es.guardianos.senior.R
import es.guardianos.senior.data.RadioStation
import es.guardianos.senior.data.RadioStations
import es.guardianos.senior.ui.RadioActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Mantiene la radio sonando en segundo plano, con una notificacion que permite pararla sin buscar
 * la pantalla. Es un servicio en primer plano de tipo mediaPlayback (obligatorio desde Android 14).
 */
class RadioService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateJob: Job? = null
    private var currentStation: RadioStation? = null

    override fun onCreate() {
        super.onCreate()
        stateJob = scope.launch {
            RadioPlayer.state.collectLatest { state ->
                when (state) {
                    // Idle = nadie ha pulsado radio todavía. No hay que apagar nada.
                    RadioState.Idle -> Unit

                    is RadioState.Playing -> {
                        currentStation = state.station
                        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                            .notify(NOTIFICATION_ID, notification(state.station, playing = true))
                    }

                    is RadioState.Connecting -> currentStation = state.station

                    // Solo se apaga el servicio cuando ya había una radio puesta y se ha parado o
                    // ha fallado. Si se apagara al arrancar, Android mataría la app por no haber
                    // llegado a llamar a startForeground (pasaba antes).
                    RadioState.Stopped, is RadioState.Failed -> {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY -> {
                val station = RadioStations.byId(intent.getStringExtra(EXTRA_STATION)) ?: run {
                    stopSelf()
                    return START_NOT_STICKY
                }
                currentStation = station
                startForeground(NOTIFICATION_ID, notification(station, playing = false))
                RadioPlayer.play(this, station)
            }

            ACTION_STOP -> {
                RadioPlayer.stop()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        // Si el sistema mata el servicio, es mejor que la radio pare a que quede a medias.
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stateJob?.cancel()
        RadioPlayer.stop()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    @Suppress("unused")
    private fun notification(station: RadioStation, playing: Boolean): Notification {
        createChannel()
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, RadioActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, RadioService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_radio)
            .setContentTitle(if (playing) "Radio: ${station.name}" else "Conectando ${station.name}…")
            .setContentText("Toca para parar la radio")
            .setContentIntent(openApp)
            .addAction(R.drawable.ic_radio, "PARAR", stop)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Radio", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Muestra qué emisora suena y deja pararla"
                setSound(null, null)
            },
        )
    }

    companion object {
        private const val CHANNEL_ID = "radio_playback"
        private const val NOTIFICATION_ID = 4321
        const val ACTION_PLAY = "es.guardianos.senior.action.RADIO_PLAY"
        const val ACTION_STOP = "es.guardianos.senior.action.RADIO_STOP"
        private const val EXTRA_STATION = "station"

        fun play(context: Context, stationId: String) {
            val intent = Intent(context, RadioService::class.java)
                .setAction(ACTION_PLAY)
                .putExtra(EXTRA_STATION, stationId)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, RadioService::class.java).setAction(ACTION_STOP))
        }
    }
}
