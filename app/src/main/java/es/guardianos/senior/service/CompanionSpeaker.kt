package es.guardianos.senior.service

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Voz local del ayudante.
 *
 * La pantalla del ayudante puede silenciarla (y recuerda la eleccion), pero los avisos siguen
 * sonando por notificacion: la voz es una ayuda, no la unica red de seguridad.
 */
object CompanionSpeaker {
    private const val UTTERANCE_ID = "guardianos_senior_tts"
    private const val SPEECH_RATE = 0.85f

    private var tts: TextToSpeech? = null

    @Volatile
    private var ready = false

    @Volatile
    private var muted = false

    /** Frase que se dijo antes de que el motor estuviera listo; se pronuncia al arrancar. */
    private var pendingText: String? = null

    /** True cuando el motor de voz ya esta preparado en este movil. */
    val isReady: Boolean get() = ready

    /** True si el mayor ha apagado la voz desde el ayudante. */
    val isMuted: Boolean get() = muted

    /** Hay voz disponible y no esta silenciada. */
    fun canSpeak(): Boolean = ready && !muted

    fun initialize(context: Context) {
        if (tts != null) return
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("es", "ES")
                tts?.setSpeechRate(SPEECH_RATE)
                ready = true
                // El primer saludo suele pedirse antes de que el motor termine de cargar.
                pendingText?.let { text ->
                    pendingText = null
                    speak(text, flush = true)
                }
            }
        }
    }

    /**
     * Silencia o recupera la voz. Al silenciar se corta lo que este sonando para que el mayor no
     * tenga que esperar a que termine la frase.
     */
    fun setMuted(value: Boolean) {
        muted = value
        if (value) {
            pendingText = null
            stop()
        }
    }

    /**
     * Lee [text] en voz alta. Con [flush] se corta lo anterior (util al abrir el ayudante o al
     * repetir un aviso). Devuelve false si no hay voz o esta silenciada.
     */
    fun speak(text: String, flush: Boolean = false): Boolean {
        if (text.isBlank() || muted) return false
        if (!ready) {
            // Motor todavia cargando: se guarda la frase y se dice en cuanto este listo.
            pendingText = text
            return false
        }
        val queueMode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
        return tts?.speak(text, queueMode, null, UTTERANCE_ID) == TextToSpeech.SUCCESS
    }

    /** Corta la locucion actual sin apagar el motor. */
    fun stop() {
        tts?.stop()
    }

    fun shutdown() {
        tts?.shutdown()
        tts = null
        ready = false
    }
}
