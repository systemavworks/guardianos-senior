package es.guardianos.senior.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/** Posicion del mayor y una direccion legible para decírsela en voz alta. */
data class PlaceInfo(
    val latitude: Double,
    val longitude: Double,
    val address: String?,
    /** True si la posicion se acaba de pedir al GPS (no es la ultima que habia guardada). */
    val fresh: Boolean = false,
    /** Margen en metros que da el GPS; null si el movil no lo dice. */
    val accuracyMeters: Float? = null,
) {
    /** Enlace para que la familia vea el punto exacto en el mapa. */
    val mapsUrl: String get() = "https://maps.google.com/?q=$latitude,$longitude"
}

/**
 * "¿Dónde estoy?" con la posicion de verdad.
 *
 * Primero se pide una posicion nueva al GPS (o al WiFi si el GPS esta apagado) con un limite de
 * [FRESH_TIMEOUT_MS]; si no llega a tiempo, o no hay permiso, se usa la ultima posicion conocida y
 * se marca [PlaceInfo.fresh] = false para que la pantalla lo diga en vez de mentir.
 */
object PlaceLocator {

    /** Lo maximo que se espera al GPS: mas de eso el mayor ya se ha cansado. */
    private const val FRESH_TIMEOUT_MS = 12_000L

    private val PROVIDERS = listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
        LocationManager.PASSIVE_PROVIDER,
    )

    suspend fun current(
        context: Context,
        fresh: Boolean = false,
        geocode: Boolean = true,
    ): PlaceInfo? =
        withContext(Dispatchers.IO) {
            val freshFix = if (fresh) freshLocation(context) else null
            val location = freshFix ?: lastKnownLocation(context) ?: return@withContext null
            PlaceInfo(
                latitude = location.latitude,
                longitude = location.longitude,
                // En una emergencia se pide sin geocodificar: el enlace al mapa basta y la
                // direccion puede tardar segundos en llegar.
                address = if (geocode) addressOf(context, location.latitude, location.longitude) else null,
                fresh = freshFix != null,
                accuracyMeters = location.accuracy.takeIf { freshFix != null && it > 0f },
            )
        }

    /** True si el movil tiene el GPS o la ubicacion por red encendidos. */
    fun isLocationEnabled(context: Context): Boolean {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return PROVIDERS.any { provider ->
            runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
        }
    }

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * Pide una posicion nueva y espera como mucho [FRESH_TIMEOUT_MS]. Si el movil no tiene ningun
     * proveedor encendido devuelve null sin esperar, para no dejar la pantalla en "buscando".
     */
    private suspend fun freshLocation(context: Context): Location? {
        if (!hasPermission(context)) return null
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = PROVIDERS.filter { provider ->
            runCatching { manager.isProviderEnabled(provider) }.getOrDefault(false)
        }
        if (providers.isEmpty()) return null

        return withTimeoutOrNull(FRESH_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {
                        manager.removeUpdates(this)
                        if (continuation.isActive) continuation.resume(location)
                    }

                    override fun onProviderEnabled(provider: String) = Unit

                    override fun onProviderDisabled(provider: String) = Unit

                    @Deprecated("Deprecated in Java")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
                }
                continuation.invokeOnCancellation { manager.removeUpdates(listener) }
                providers.forEach { provider ->
                    // Se captura SecurityException de forma explicita: hasPermission() ya se ha
                    // mirado, pero el permiso puede retirarse entre la comprobacion y la llamada
                    // (la familia lo quita desde los ajustes con la app en marcha).
                    try {
                        manager.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
                    } catch (e: SecurityException) {
                        // Sin permiso no hay posicion nueva: queda la ultima conocida.
                    } catch (e: IllegalArgumentException) {
                        // Algun movil no tiene ese proveedor aunque diga que si.
                    }
                }
            }
        }
    }

    private fun lastKnownLocation(context: Context): Location? {
        if (!hasPermission(context)) return null
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        return PROVIDERS.mapNotNull { provider ->
            try {
                manager.getLastKnownLocation(provider)
            } catch (e: SecurityException) {
                null
            } catch (e: IllegalArgumentException) {
                null
            }
        }.maxByOrNull { it.time }
    }

    private fun addressOf(context: Context, latitude: Double, longitude: Double): String? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale("es", "ES"))
        val address = runCatching { geocoder.getFromLocation(latitude, longitude, 1) }.getOrNull()
            ?.firstOrNull() ?: return null

        val street = listOfNotNull(
            address.thoroughfare,
            address.subThoroughfare,
        ).joinToString(" ").trim().takeIf { it.isNotBlank() }
        val city = address.locality ?: address.subAdminArea
        val postal = address.postalCode

        return listOfNotNull(street, listOfNotNull(postal, city).joinToString(" ").ifBlank { null })
            .joinToString(", ")
            .ifBlank { null }
    }
}
