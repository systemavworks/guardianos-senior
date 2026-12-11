package es.guardianos.senior.core.weather

/** Un punto de la previsión tal y como lo devuelve MET Norway, ya sin JSON. */
data class HourPoint(
    val isoTime: String,
    val temperature: Double,
    val symbolCode: String,
)

/** Resumen de un día: lo que se le dice al mayor ("mañana, 14 grados y lluvia"). */
data class DayPoint(
    val isoDate: String,
    val minTemperature: Double,
    val maxTemperature: Double,
    val symbolCode: String,
)

/**
 * Agrupa las horas por día y se queda con la mínima, la máxima y el dibujo del mediodía. Es lógica
 * pura para poder probarla sin red ni Android.
 */
object DailyForecast {

    fun summarize(points: List<HourPoint>): List<DayPoint> {
        return points
            .filter { it.isoTime.length >= 10 }
            .groupBy { it.isoTime.substring(0, 10) }
            .toSortedMap()
            .map { (date, dayPoints) ->
                val symbol = symbolAtNoon(dayPoints)
                DayPoint(
                    isoDate = date,
                    minTemperature = dayPoints.minOf { it.temperature },
                    maxTemperature = dayPoints.maxOf { it.temperature },
                    symbolCode = symbol,
                )
            }
    }

    /** El simbolo de las 12:00; si no existe, el de la hora mas cercana al mediodía. */
    private fun symbolAtNoon(points: List<HourPoint>): String {
        fun hourOf(point: HourPoint): Int =
            point.isoTime.substringAfter('T', "").take(2).toIntOrNull() ?: 12

        // A igual distancia se queda con la hora de la tarde: el dibujo del dia se ve mejor.
        return points.minWithOrNull(
            compareBy({ kotlin.math.abs(hourOf(it) - 12) }, { -hourOf(it) }),
        )?.symbolCode.orEmpty()
    }
}

/** Traduce los códigos de MET Norway a algo que se pueda leer en voz alta. */
object WeatherSymbols {

    private val NAMES = listOf(
        "heavyrainandthunder" to "Tormenta fuerte con lluvia",
        "heavyrainshowersandthunder" to "Chubascos fuertes con tormenta",
        "lightrainandthunder" to "Lluvia débil con tormenta",
        "rainandthunder" to "Lluvia con tormenta",
        "heavyrain" to "Lluvia fuerte",
        "lightrain" to "Lluvia débil",
        "rainshowers" to "Chubascos",
        "rain" to "Lluvia",
        "drizzle" to "Llovizna",
        "heavysnow" to "Nieve fuerte",
        "lightsnow" to "Nieve débil",
        "snowshowers" to "Chubascos de nieve",
        "sleet" to "Aguanieve",
        "snow" to "Nieve",
        "fog" to "Niebla",
        "partlycloudy" to "Nubes y claros",
        "cloudy" to "Nublado",
        "fair" to "Poco nuboso",
        "clearsky" to "Despejado",
    )

    fun describe(code: String): String {
        if (code.isBlank()) return "Sin datos"
        val plain = code.lowercase()
        NAMES.firstOrNull { plain.contains(it.first) }?.let { return it.second }
        return "Sin datos"
    }

    fun isRainy(code: String): Boolean {
        val plain = code.lowercase()
        return plain.contains("rain") || plain.contains("sleet") || plain.contains("snow") ||
            plain.contains("drizzle")
    }
}
