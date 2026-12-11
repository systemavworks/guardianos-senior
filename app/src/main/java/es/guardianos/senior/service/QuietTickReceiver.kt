package es.guardianos.senior.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Despierta al modo tranquilo cuando empieza o acaba una ventana.
 *
 * Se entera por tres caminos: la alarma exacta que deja programada [QuietHoursManager], un cambio de
 * hora del movil y un cambio de zona horaria. En los tres casos hace lo mismo: recalcular el estado y
 * dejar la siguiente alarma puesta.
 */
class QuietTickReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                QuietHoursManager.sync(appContext)
            } catch (e: Exception) {
                Log.w("QuietTickReceiver", "No se pudo aplicar el modo tranquilo", e)
            } finally {
                pending.finish()
            }
        }
    }
}
