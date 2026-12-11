package es.guardianos.senior.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Abre el marcador con el numero del familiar. Nunca llama directamente: el mayor siempre ve el
 * numero y confirma la llamada, y si el movil no tiene app de telefono no se cae nada.
 */
fun dialPhone(context: Context, phone: String?) {
    val data = phone?.takeIf { it.isNotBlank() }
    val intent = if (data != null) {
        Intent(Intent.ACTION_DIAL, Uri.parse("tel:$data"))
    } else {
        Intent(Intent.ACTION_DIAL)
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // Movil sin app de telefono: no hay nada que abrir.
    }
}
