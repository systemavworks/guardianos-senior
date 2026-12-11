package es.guardianos.senior.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/** Posicion del mayor y una direccion legible para decírsela en voz alta. */
data class PlaceInfo(
    val latitude: Double,
    val longitude: Double,
    val address: String?,
) {
    /** Enlace para que la familia vea el punto exacto en el mapa. */
    val mapsUrl: String get() = "https://maps.google.com/?q=$latitude,$longitude"
}

/**
 * "¿Dónde estoy?" sin pedir la ubicacion en tiempo real: se usa la ultima posicion conocida del
 * movil (la deja el GPS o el WiFi) y se traduce a una direccion con el Geocoder del propio telefono.
 */
object PlaceLocator {

    suspend fun current(context: Context): PlaceInfo? = withContext(Dispatchers.IO) {
        val location = lastKnownLocation(context) ?: return@withContext null
        PlaceInfo(
            latitude = location.latitude,
            longitude = location.longitude,
            address = addressOf(context, location.latitude, location.longitude),
        )
    }

    private fun lastKnownLocation(context: Context): Location? {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) return null
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        return listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
        ).mapNotNull { provider ->
            runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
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
