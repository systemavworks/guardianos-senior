package es.guardianos.senior.data

import android.content.Context
import android.location.Geocoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Convierte el nombre de una ciudad que escribe la familia ("Cuenca", "A Coruña") en coordenadas
 * para el tiempo y las noticias locales. Usa el Geocoder del propio movil, que necesita internet.
 */
object PlaceSearch {

    suspend fun find(context: Context, query: String): PreferencesManager.WeatherPlace? =
        withContext(Dispatchers.IO) {
            val clean = query.trim()
            if (clean.length < 2 || !Geocoder.isPresent()) return@withContext null
            val geocoder = Geocoder(context, Locale("es", "ES"))
            val address = runCatching { geocoder.getFromLocationName(clean, 1) }.getOrNull()
                ?.firstOrNull()
                ?: return@withContext null

            // Se prefiere el municipio: "Cuenca" mejor que "Castilla-La Mancha".
            val name = address.locality ?: address.subAdminArea ?: address.adminArea ?: clean
            PreferencesManager.WeatherPlace(
                name = name,
                latitude = address.latitude,
                longitude = address.longitude,
            )
        }
}
