package es.guardianos.senior.ui.screens

import es.guardianos.senior.core.weather.WeatherSymbols
import es.guardianos.senior.data.WeatherSnapshot
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** "Hoy", "Mañana" o el día de la semana, para las tarjetas y para la voz. */
internal fun dayLabel(isoDate: String): String {
    val date = runCatching { LocalDate.parse(isoDate) }.getOrNull() ?: return ""
    val today = LocalDate.now()
    return when (date) {
        today -> "HOY"
        today.plusDays(1) -> "MAÑANA"
        else -> DateTimeFormatter.ofPattern("EEEE", Locale("es", "ES"))
            .format(date)
            .replaceFirstChar { it.uppercase(Locale("es", "ES")) }
    }
}

/**
 * Frase corta para el oido: el mayor no puede releer, así que se dice lo importante primero (ahora)
 * y luego lo de mañana.
 */
internal fun WeatherSnapshot.speech(): String {
    val now = "En $place hay ${temperature.roundToInt()} grados y ${WeatherSymbols.describe(symbolCode).lowercase()}."
    val tomorrow = days.getOrNull(1) ?: return now
    val min = tomorrow.minTemperature.roundToInt()
    val max = tomorrow.maxTemperature.roundToInt()
    val when_ = if (min == max) "$max grados" else "entre $min y $max grados"
    return "$now Mañana, $when_, ${WeatherSymbols.describe(tomorrow.symbolCode).lowercase()}."
}
