package es.guardianos.senior.core.quiet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Modo tranquilo: ventanas de silencio, medianoche, dias sueltos y siguiente cambio. */
class QuietScheduleTest {

    private val misa = QuietWindow(label = "Misa", startMinute = 11 * 60, endMinute = 12 * 60 + 30, days = "0000001")
    private val noche = QuietWindow(label = "Noche", startMinute = 23 * 60, endMinute = 8 * 60, days = "1111111")

    @Test
    fun `la ventana silencia desde el inicio y deja de sonar al terminar`() {
        assertFalse(QuietSchedule.isQuiet(misa, dayIndex = 6, minuteOfDay = 10 * 60 + 59))
        assertTrue(QuietSchedule.isQuiet(misa, dayIndex = 6, minuteOfDay = 11 * 60))
        assertTrue(QuietSchedule.isQuiet(misa, dayIndex = 6, minuteOfDay = 12 * 60 + 29))
        assertFalse(QuietSchedule.isQuiet(misa, dayIndex = 6, minuteOfDay = 12 * 60 + 30))
    }

    @Test
    fun `una ventana de un solo dia no afecta al resto de la semana`() {
        assertFalse(QuietSchedule.isQuiet(misa, dayIndex = 0, minuteOfDay = 11 * 60 + 30))
        assertTrue(QuietSchedule.isQuiet(misa, dayIndex = 6, minuteOfDay = 11 * 60 + 30))
    }

    @Test
    fun `la ventana que cruza la medianoche sigue activa de madrugada`() {
        // Empezo el lunes a las 23:00 y el martes a las 07:00 todavia dura.
        assertTrue(QuietSchedule.isQuiet(noche, dayIndex = 0, minuteOfDay = 23 * 60 + 30))
        assertTrue(QuietSchedule.isQuiet(noche, dayIndex = 1, minuteOfDay = 7 * 60))
        assertFalse(QuietSchedule.isQuiet(noche, dayIndex = 1, minuteOfDay = 9 * 60))
    }

    @Test
    fun `la cola de la medianoche no se aplica si ayer no empezaba la ventana`() {
        val soloDomingo = noche.copy(days = "0000001")
        // Lunes a las 07:00 la ventana del domingo todavia dura (empezo el domingo a las 23:00).
        assertTrue(QuietSchedule.isQuiet(soloDomingo, dayIndex = 0, minuteOfDay = 7 * 60))
        // Martes a las 07:00 ya no: ayer lunes no empezaba ninguna ventana.
        assertFalse(QuietSchedule.isQuiet(soloDomingo, dayIndex = 1, minuteOfDay = 7 * 60))
    }

    @Test
    fun `el proximo cambio dice cuando empieza y cuando termina el silencio`() {
        val start = QuietSchedule.nextChange(listOf(misa), dayIndex = 6, minuteOfDay = 10 * 60)
        assertEquals(QuietChange(minutesFromNow = 60, becomesQuiet = true, window = misa), start)

        val end = QuietSchedule.nextChange(listOf(misa), dayIndex = 6, minuteOfDay = 12 * 60)
        assertEquals(30, end?.minutesFromNow)
        assertFalse(end?.becomesQuiet ?: true)
    }

    @Test
    fun `sin ventanas activas no hay proximo cambio`() {
        assertNull(QuietSchedule.nextChange(emptyList(), 0, 600))
        assertNull(QuietSchedule.nextChange(listOf(QuietWindow("Todo", 0, 0)), 0, 600))
    }

    @Test
    fun `minutos hasta el final dentro y fuera de la ventana`() {
        assertEquals(30, QuietSchedule.minutesUntilEnd(misa, dayIndex = 6, minuteOfDay = 12 * 60))
        // De 23:00 a 08:00 quedan 9 horas = 540 minutos.
        assertEquals(540, QuietSchedule.minutesUntilEnd(noche, dayIndex = 0, minuteOfDay = 23 * 60))
        // A las 07:00 del martes quedan 60 minutos para las 08:00.
        assertEquals(60, QuietSchedule.minutesUntilEnd(noche, dayIndex = 1, minuteOfDay = 7 * 60))
        assertNull(QuietSchedule.minutesUntilEnd(misa, dayIndex = 0, minuteOfDay = 11 * 60))
    }

    @Test
    fun `las ventanas se guardan y se leen igual`() {
        val raw = QuietSchedule.encodeAll(listOf(misa, noche))
        assertEquals(listOf(misa, noche), QuietSchedule.decodeAll(raw))
        assertEquals(emptyList<QuietWindow>(), QuietSchedule.decodeAll(null))
        assertNull(QuietSchedule.decode("Misa|660|750"))
        assertNull(QuietSchedule.decode("Misa|660|660|1111111"))
        assertEquals(emptyList<QuietWindow>(), QuietSchedule.decodeAll("basura;Misa|1|2"))
    }

    @Test
    fun `una ventana sin nombre o sin dias no vale`() {
        assertTrue(QuietSchedule.isValid(misa))
        assertEquals("Ponle un nombre (por ejemplo, Misa).", QuietSchedule.problem(misa.copy(label = "  ")))
        assertEquals("Elige al menos un día.", QuietSchedule.problem(misa.copy(days = "0000000")))
        assertEquals(
            "La hora de inicio y la de fin no pueden ser iguales.",
            QuietSchedule.problem(misa.copy(startMinute = 600, endMinute = 600)),
        )
        assertEquals("El nombre no puede llevar | ni ;", QuietSchedule.problem(misa.copy(label = "Misa;tarde")))
    }

    @Test
    fun `las descripciones hablan como la familia`() {
        assertEquals("todos los días", QuietSchedule.describeDays("1111111"))
        assertEquals("de lunes a viernes", QuietSchedule.describeDays("1111100"))
        assertEquals("sábados y domingos", QuietSchedule.describeDays("0000011"))
        assertEquals("lunes y miércoles", QuietSchedule.describeDays("1010000"))
        assertEquals("Misa: los domingos de 11:00 a 12:30", QuietSchedule.describe(misa))
        assertEquals("Noche: todos los días de 23:00 a 08:00", QuietSchedule.describe(noche))
        assertEquals("08:05", QuietSchedule.clock(8 * 60 + 5))
        assertEquals("00:00", QuietSchedule.clock(24 * 60))
    }
}
