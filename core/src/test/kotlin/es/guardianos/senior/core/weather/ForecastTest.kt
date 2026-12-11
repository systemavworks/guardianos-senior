package es.guardianos.senior.core.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForecastTest {

    @Test
    fun `agrupa por dia y calcula minima y maxima`() {
        val points = listOf(
            HourPoint("2026-12-11T09:00:00Z", 8.0, "cloudy"),
            HourPoint("2026-12-11T12:00:00Z", 15.0, "partlycloudy"),
            HourPoint("2026-12-11T18:00:00Z", 11.0, "rain"),
            HourPoint("2026-12-12T12:00:00Z", 9.0, "clearsky"),
        )

        val days = DailyForecast.summarize(points)

        assertEquals(2, days.size)
        assertEquals("2026-12-11", days[0].isoDate)
        assertEquals(8.0, days[0].minTemperature, 0.001)
        assertEquals(15.0, days[0].maxTemperature, 0.001)
        assertEquals("partlycloudy", days[0].symbolCode)
        assertEquals("clearsky", days[1].symbolCode)
    }

    @Test
    fun `sin hora doce usa la mas cercana al mediodia`() {
        val points = listOf(
            HourPoint("2026-12-11T09:00:00Z", 8.0, "rain"),
            HourPoint("2026-12-11T15:00:00Z", 12.0, "cloudy"),
        )

        assertEquals("cloudy", DailyForecast.summarize(points).single().symbolCode)
    }

    @Test
    fun `traduce los simbolos mas habituales`() {
        assertEquals("Despejado", WeatherSymbols.describe("clearsky_day"))
        assertEquals("Nubes y claros", WeatherSymbols.describe("partlycloudy_night"))
        assertEquals("Lluvia fuerte", WeatherSymbols.describe("heavyrain"))
        assertEquals("Lluvia débil", WeatherSymbols.describe("lightrain"))
        assertEquals("Tormenta fuerte con lluvia", WeatherSymbols.describe("heavyrainandthunder"))
        assertEquals("Sin datos", WeatherSymbols.describe(""))
    }

    @Test
    fun `sabe que simbolos mojan`() {
        assertTrue(WeatherSymbols.isRainy("lightrainshowers"))
        assertTrue(WeatherSymbols.isRainy("snow"))
        assertFalse(WeatherSymbols.isRainy("clearsky_day"))
        assertFalse(WeatherSymbols.isRainy("cloudy"))
    }
}
