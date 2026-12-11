package es.guardianos.senior.ui.scenes

import es.guardianos.senior.data.ReminderEntity
import es.guardianos.senior.data.ReminderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/**
 * Reglas de "que toca hoy" que comparten la Home y el ayudante. Se prueban en JVM porque no tocan
 * Android: solo dias de la semana, horas y la marca de confirmacion.
 */
class HomeContextTest {

    private val now: Calendar = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 8)
        set(Calendar.MINUTE, 30)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    private fun todayMask(): String {
        val days = CharArray(7) { '0' }
        days[todayIndex(now)] = '1'
        return String(days)
    }

    private fun reminder(
        id: String,
        hour: Int,
        confirmedAt: Long? = null,
        daysOfWeek: String = todayMask(),
        onDate: String? = null,
    ) = ReminderEntity(
        id = id,
        type = ReminderType.MEDICATION,
        content = "Aviso $id",
        hour = hour,
        minute = 0,
        daysOfWeek = daysOfWeek,
        requiresConfirmation = true,
        confirmedAt = confirmedAt,
        onDate = onDate,
    )

    @Test
    fun `remindersToday descarta los dias que no tocan`() {
        val today = reminder("hoy", hour = 9)
        val anotherDay = reminder("otro", hour = 10, daysOfWeek = "0000000")

        val result = remindersToday(listOf(today, anotherDay), now)

        assertEquals(listOf("hoy"), result.map { it.id })
    }

    @Test
    fun `isConfirmedToday distingue hoy de ayer`() {
        val confirmedNow = reminder("ahora", hour = 9, confirmedAt = now.timeInMillis)
        val confirmedYesterday = reminder(
            "ayer",
            hour = 9,
            confirmedAt = now.timeInMillis - 24 * 60 * 60 * 1000L,
        )

        assertTrue(isConfirmedToday(confirmedNow, now))
        assertFalse(isConfirmedToday(confirmedYesterday, now))
        assertFalse(isConfirmedToday(reminder("sin", hour = 9), now))
    }

    @Test
    fun `pendingToday deja fuera lo ya confirmado`() {
        val pending = reminder("pendiente", hour = 9)
        val done = reminder("hecho", hour = 10, confirmedAt = now.timeInMillis)

        val result = pendingToday(listOf(done, pending), now)

        assertEquals(listOf("pendiente"), result.map { it.id })
    }

    @Test
    fun `nextReminderToday elige el mas cercano que aun no ha pasado`() {
        val past = reminder("pasado", hour = 7)
        val next = reminder("siguiente", hour = 9)
        val later = reminder("tarde", hour = 12)

        val result = nextReminderToday(listOf(later, past, next), now)

        assertEquals("siguiente", result?.id)
    }

    @Test
    fun `nextReminderToday devuelve null si todo esta hecho`() {
        val done = reminder("hecho", hour = 9, confirmedAt = now.timeInMillis)

        assertNull(nextReminderToday(listOf(done), now))
    }

    @Test
    fun `una cita de un solo dia solo cuenta ese dia`() {
        val citaHoy = reminder("cita-hoy", hour = 11, daysOfWeek = "0000000", onDate = isoDate(now))
        val citaOtroDia = reminder("cita-otro", hour = 11, onDate = "2000-01-01")
        val semanal = reminder("semanal", hour = 8)

        val result = remindersToday(listOf(citaOtroDia, citaHoy, semanal), now)

        assertEquals(listOf("semanal", "cita-hoy"), result.map { it.id })
    }

    @Test
    fun `isoDate usa el formato que guarda la base de datos`() {
        assertTrue(isoDate(now).matches(Regex("\\d{4}-\\d{2}-\\d{2}")))
    }
}
