package es.guardianos.senior.ui.screens

import es.guardianos.senior.data.ReminderEntity
import es.guardianos.senior.data.ReminderType
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/**
 * El resumen del ayudante se escucha una sola vez, asi que conviene garantizar que dice el numero
 * de avisos y el siguiente sin frases largas.
 */
class HelperSummaryTest {

    private val now: Calendar = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 8)
        set(Calendar.MINUTE, 30)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    private fun reminder(id: String, hour: Int, content: String) = ReminderEntity(
        id = id,
        type = ReminderType.MEDICATION,
        content = content,
        hour = hour,
        minute = 0,
    )

    @Test
    fun `sin avisos transmite calma`() {
        val summary = helperSummary(now, emptyList())

        assertTrue(summary.contains("Buenos días"))
        assertTrue(summary.contains("No tienes avisos pendientes"))
    }

    @Test
    fun `con avisos dice cuantos y cual es el siguiente`() {
        val first = reminder("a", hour = 9, content = "Tomar la pastilla")
        val second = reminder("b", hour = 12, content = "Comer")

        val summary = helperSummary(now, listOf(first, second))

        assertTrue(summary.contains("Tienes 2 avisos para hoy"))
        assertTrue(summary.contains("A las 09:00"))
        assertTrue(summary.contains("Tomar la pastilla"))
        assertTrue(summary.contains("un aviso más"))
    }

    @Test
    fun `un unico aviso no dice mas avisos`() {
        val only = reminder("a", hour = 9, content = "Tomar la pastilla")

        val summary = helperSummary(now, listOf(only))

        assertTrue(summary.contains("Tienes 1 aviso para hoy"))
        assertTrue(!summary.contains("más"))
    }
}
