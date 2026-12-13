package es.guardianos.senior.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.SmsManager
import android.util.Log
import androidx.core.content.ContextCompat
import es.guardianos.senior.data.SeniorDatabase

/**
 * Los SMS que la app manda en nombre de la familia: el aviso de una pastilla que no se ha confirmado
 * y el de una emergencia.
 *
 * Todo pasa por [sendSms] para que un movil sin permiso de SMS falle en un solo sitio conocido y
 * quien llama pueda decirlo en pantalla, en vez de dejar al mayor creyendo que su hija ya lo sabe.
 */
object CaregiverNotifier {
    private const val TAG = "CaregiverNotifier"

    /** True si la familia ha concedido el permiso de SMS en el panel. */
    fun canSendSms(context: Context): Boolean = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.SEND_SMS
    ) == PackageManager.PERMISSION_GRANTED

    /**
     * Manda [body] a [phone]. Devuelve false si no hay permiso, el telefono esta vacio o el movil no
     * tiene telefonia: en los tres casos el mensaje no ha salido.
     */
    fun sendSms(context: Context, phone: String, body: String): Boolean {
        val target = phone.trim()
        if (target.isEmpty() || body.isBlank()) return false
        // La comprobacion va aqui dentro, no en un helper: es la que el analisis de permisos
        // entiende, y ademas el permiso puede retirarse entre la comprobacion y el envio.
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "Sin permiso de SMS: no se puede avisar a la familia")
            return false
        }
        return try {
            val sms = SmsManager.getDefault()
            // divideMessage no parte palabras; sendMultipartTextMessage las recompone al llegar.
            val parts = sms.divideMessage(body)
            if (parts.size > 1) {
                sms.sendMultipartTextMessage(target, null, parts, null, null)
            } else {
                sms.sendTextMessage(target, null, body, null, null)
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo enviar el SMS a la familia", e)
            false
        }
    }

    suspend fun notifyMissedReminder(context: Context, reminderText: String, missedCount: Int) {
        val caregiver = SeniorDatabase.getInstance(context).caregiverDao().getPrimary() ?: return
        if (!caregiver.notifyMissedReminders || !caregiver.prefersSms) return

        val body = "GuardianOS Senior: ${caregiver.name}, aviso importante. " +
            "No se ha confirmado: '$reminderText' (intentos perdidos: $missedCount)."
        sendSms(context, caregiver.phone, body)
    }
}
