package es.guardianos.senior.service

import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import es.guardianos.senior.core.calls.CallGuard
import es.guardianos.senior.data.PreferencesManager
import kotlinx.coroutines.runBlocking

/**
 * Servicio que el sistema consulta antes de hacer sonar el movil.
 *
 * No se rechaza la llamada: se "silencia" (`silenceCall`), asi quien llama oye tono y cuelga solo,
 * el mayor no se entera y la llamada queda en el registro para que la familia pueda revisarla. Si el
 * filtro esta apagado, o si el numero es de casa, la llamada pasa sin tocar nada.
 */
class CallGuardService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        val rawNumber = callDetails.handle
            ?.takeIf { it.scheme == "tel" }
            ?.schemeSpecificPart

        // El servicio tiene que contestar al sistema en pocos milisegundos: DataStore y Room
        // responden de sobra en ese plazo y, si algo falla, CallGuardCenter deja pasar la llamada.
        val decision = runBlocking {
            CallGuardCenter.decide(applicationContext, rawNumber)
        }

        val response = CallResponse.Builder()
            .setDisallowCall(decision.block)
            .setRejectCall(false)
            .setSkipCallLog(false)
            .setSkipNotification(decision.block)
            .apply {
                // SilenceCall llega en Android 10, que es tambien la primera version con rol de
                // filtrado de llamadas: en Android 8 y 9 este servicio no llega a usarse nunca, pero
                // llamar al metodo sin comprobarlo reventaba con NoSuchMethodError.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    setSilenceCall(decision.block)
                }
            }
            .build()
        respondToCall(callDetails, response)

        if (decision.block) {
            val label = CallGuard.prettyNumber(rawNumber)
            runBlocking {
                PreferencesManager.recordBlockedCall(applicationContext, label)
            }
        }
    }
}
