package es.guardianos.senior.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import es.guardianos.senior.core.weather.DailyForecast
import es.guardianos.senior.core.weather.DayPoint
import es.guardianos.senior.core.weather.HourPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/** Lo mínimo que necesita la pantalla del tiempo y la respuesta hablada de PREGUNTAR. */
data class WeatherSnapshot(
    val place: String,
    val temperature: Double,
    val symbolCode: String,
    val days: List<DayPoint>,
)

/**
 * Tiempo de MET Norway (api.met.no): gratis, sin clave y sin cuentas. Solo se manda la posicion
 * aproximada, igual que hace AbueloOS, y se pide con un User-Agent propio porque la API lo exige.
 *
 * Si la familia ha fijado una ciudad en el panel, se usa esa y no se toca el GPS: asi el tiempo no
 * cambia porque el movil se haya quedado sin cobertura o el mayor este de visita.
 */
object WeatherClient {

    private const val ENDPOINT = "https://api.met.no/weatherapi/locationforecast/2.0/compact"
    private const val USER_AGENT = "GuardianOSSenior/1.0 (app movil para personas mayores)"

    // Sin ciudad configurada ni permiso de ubicacion se usa Madrid: mejor un dato que nada.
    private const val FALLBACK_LAT = 40.4168
    private const val FALLBACK_LON = -3.7038

    suspend fun load(context: Context): WeatherSnapshot? = withContext(Dispatchers.IO) {
        val configured = PreferencesManager.weatherPlace(context).first()
        val location = if (configured == null) lastKnownLocation(context) else null
        val lat = configured?.latitude ?: location?.latitude ?: FALLBACK_LAT
        val lon = configured?.longitude ?: location?.longitude ?: FALLBACK_LON

        val body = httpGet("$ENDPOINT?lat=$lat&lon=$lon") ?: return@withContext null
        val points = parsePoints(body)
        if (points.isEmpty()) return@withContext null

        val place = configured?.name ?: placeName(context, lat, lon) ?: "tu zona"
        WeatherSnapshot(
            place = place,
            temperature = points.first().temperature,
            symbolCode = points.first().symbolCode,
            // 3 dias son los que caben sin scroll en letra grande.
            days = DailyForecast.summarize(points.take(60)).take(3),
        )
    }

    private fun parsePoints(body: String): List<HourPoint> {
        val series = JSONObject(body)
            .optJSONObject("properties")
            ?.optJSONArray("timeseries")
            ?: return emptyList()
        val points = mutableListOf<HourPoint>()
        for (index in 0 until series.length()) {
            val entry = series.optJSONObject(index) ?: continue
            val time = entry.optString("time")
            val data = entry.optJSONObject("data") ?: continue
            val details = data.optJSONObject("instant")?.optJSONObject("details") ?: continue
            val temperature = details.optDouble("air_temperature", Double.NaN)
            if (time.isBlank() || temperature.isNaN()) continue
            val symbol = data.optJSONObject("next_1_hours")
                ?.optJSONObject("summary")?.optString("symbol_code")
                ?.takeIf { it.isNotBlank() }
                ?: data.optJSONObject("next_6_hours")
                    ?.optJSONObject("summary")?.optString("symbol_code")
                    .orEmpty()
            points += HourPoint(isoTime = time, temperature = temperature, symbolCode = symbol)
        }
        return points
    }

    /** Ultima posicion conocida del movil; null si no hay permiso o el GPS aun no tiene nada. */
    private fun lastKnownLocation(context: Context): Location? {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) return null
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        return listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
        ).mapNotNull { provider ->
            runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
        }.maxByOrNull { it.time }
    }

    private fun placeName(context: Context, lat: Double, lon: Double): String? {
        val geocoder = Geocoder(context, Locale("es", "ES"))
        if (!Geocoder.isPresent()) return null
        val address = runCatching { geocoder.getFromLocation(lat, lon, 1) }.getOrNull()
            ?.firstOrNull() ?: return null
        return address.locality ?: address.subAdminArea ?: address.adminArea
    }

    private fun httpGet(url: String): String? = runCatching {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 10_000
            requestMethod = "GET"
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json")
        }
        try {
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }.getOrNull()
}
