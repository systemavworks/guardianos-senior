package es.guardianos.senior.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import es.guardianos.senior.data.RadioStation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Estado de la radio, para que la pantalla pueda decir "conectando" o "no se puede poner". */
sealed interface RadioState {
    /** Nadie ha pedido radio todavía (distinto de "parada": el servicio no debe apagarse solo). */
    data object Idle : RadioState
    data object Stopped : RadioState
    data class Connecting(val station: RadioStation) : RadioState
    data class Playing(val station: RadioStation) : RadioState
    data class Failed(val station: RadioStation) : RadioState
}

/**
 * Reproductor único de radio.
 *
 * Vive fuera de la pantalla para que la radio siga sonando cuando el mayor se va a otra cosa, y
 * pide foco de audio para no pisar una llamada. Cualquier error se cuenta en [state]; nunca se
 * queda en silencio sin explicar.
 */
object RadioPlayer {

    private val _state = MutableStateFlow<RadioState>(RadioState.Idle)
    val state: StateFlow<RadioState> = _state.asStateFlow()

    private var player: MediaPlayer? = null
    private var focusRequest: AudioFocusRequest? = null
    private var audioManager: AudioManager? = null

    fun play(context: Context, station: RadioStation) {
        // Sin emitir "parada": si no, el servicio en primer plano se apagaría justo al empezar.
        releaseOnly()
        _state.value = RadioState.Connecting(station)

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        this.audioManager = audioManager
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener { change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS) stop()
            }
            .build()
        audioManager?.requestAudioFocus(request)
        focusRequest = request

        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(attributes)
                setDataSource(station.streamUrl)
                setOnPreparedListener {
                    it.start()
                    _state.value = RadioState.Playing(station)
                }
                setOnErrorListener { _, _, _ ->
                    _state.value = RadioState.Failed(station)
                    true
                }
                prepareAsync()
            }
        }.getOrElse {
            _state.value = RadioState.Failed(station)
            null
        }
    }

    /** Suelta reproductor y foco sin tocar el estado visible. */
    fun releaseOnly() {
        player?.let { mediaPlayer ->
            runCatching { mediaPlayer.stop() }
            runCatching { mediaPlayer.release() }
        }
        player = null
        focusRequest?.let { request -> audioManager?.abandonAudioFocusRequest(request) }
        focusRequest = null
    }

    fun stop() {
        releaseOnly()
        _state.value = RadioState.Stopped
    }

    fun playingStationId(): String? = (_state.value as? RadioState.Playing)?.station?.id
}
