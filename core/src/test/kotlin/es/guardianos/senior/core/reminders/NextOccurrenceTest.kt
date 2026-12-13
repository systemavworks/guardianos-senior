package es.guardianos.senior.core.reminders

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * El 1 de marzo de 2026 es domingo: el 8 tambien, el 10 es martes, el 11 miercoles y el 16 lunes.
 * Todas las fechas de estas pruebas salen de ahi.
 */
class NextOccurrenceTest {

    private fun at(day: Int, hour: Int, minute: Int, second: Int = 0): LocalDateTime =
        LocalDateTime.of(2026, 3, day, hour, minute, second)

    private fun daily(hour: Int, minute: Int = 0, days: String = NextOccurrence.EVERY_DAY) =
        ReminderSpec(hour = hour, minute = minute, daysOfWeek = days)

    @Test
    fun `un aviso diario que aun no ha llegado se queda para hoy`() {
        assertEquals(at(10, 9, 0), NextOccurrence.next(daily(9), at(10, 8, 30)))
    }

    @Test
    fun `un aviso diario que ya ha pasado se va a manana`() {
        assertEquals(at(11, 9, 0), NextOccurrence.next(daily(9), at(10, 9, 0, second = 1)))
    }

    @Test
    fun `justo en el minuto del aviso no se programa dos veces el mismo dia`() {
        // Es el caso real: la alarma suena a las 9:00:00 y hay que dejarla puesta para manana.
        assertEquals(at(11, 9, 0), NextOccurrence.next(daily(9), at(10, 9, 0)))
    }

    @Test
    fun `la mascara de dias se lee por posicion y salta los dias apagados`() {
        // Lunes, miercoles y viernes a las 10:00. Del martes 10 se salta al miercoles 11.
        assertEquals(at(11, 10, 0), NextOccurrence.next(daily(10, days = "1010100"), at(10, 11, 0)))
    }

    @Test
    fun `solo los lunes salta seis dias`() {
        assertEquals(at(16, 9, 0), NextOccurrence.next(daily(9, days = "1000000"), at(10, 8, 0)))
    }

    @Test
    fun `un aviso de los domingos sigue siendo el domingo siguiente`() {
        assertEquals(at(15, 12, 0), NextOccurrence.next(daily(12, days = "0000001"), at(8, 12, 30)))
    }

    @Test
    fun `una cita de un solo dia se programa para esa fecha`() {
        val spec = ReminderSpec(hour = 18, minute = 0, onDate = LocalDate.of(2026, 3, 12))
        assertEquals(at(12, 18, 0), NextOccurrence.next(spec, at(10, 8, 0)))
    }

    @Test
    fun `una cita de hoy que aun no ha llegado se mantiene`() {
        val spec = ReminderSpec(hour = 18, minute = 0, onDate = LocalDate.of(2026, 3, 10))
        assertEquals(at(10, 18, 0), NextOccurrence.next(spec, at(10, 8, 0)))
    }

    @Test
    fun `una cita que ya paso no se repite nunca`() {
        val spec = ReminderSpec(hour = 18, minute = 0, onDate = LocalDate.of(2026, 3, 9))
        assertNull(NextOccurrence.next(spec, at(10, 8, 0)))
    }

    @Test
    fun `sin ningun dia activo el aviso no se programa`() {
        assertNull(NextOccurrence.next(daily(9, days = "0000000"), at(10, 8, 0)))
    }

    @Test
    fun `una hora imposible no se programa en vez de inventarse una`() {
        assertNull(NextOccurrence.next(ReminderSpec(hour = 24, minute = 0), at(10, 8, 0)))
        assertNull(NextOccurrence.next(ReminderSpec(hour = 9, minute = 60), at(10, 8, 0)))
    }

    @Test
    fun `una mascara corta se completa con dias apagados`() {
        // '1' suelto es lunes y nada mas: no vale como "todos los dias".
        assertEquals(at(16, 9, 0), NextOccurrence.next(daily(9, days = "1"), at(10, 8, 0)))
    }
}
