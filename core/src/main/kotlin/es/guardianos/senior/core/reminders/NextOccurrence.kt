package es.guardianos.senior.core.reminders

import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Lo minimo que hace falta de un aviso para saber cuando toca la proxima vez: la hora, los dias en
 * que se repite y, si es una cita suelta, su fecha.
 *
 * [onDate] manda sobre los dias: un aviso con fecha no se repite nunca. [daysOfWeek] es la mascara
 * lunes..domingo con '1' en los dias activos (la misma que guarda el panel).
 */
data class ReminderSpec(
    val hour: Int,
    val minute: Int,
    val daysOfWeek: String = NextOccurrence.EVERY_DAY,
    val onDate: LocalDate? = null,
)

/**
 * Cuando toca el proximo aviso.
 *
 * Esta regla es la que decide si un aviso de las 9:00 vuelve a sonar manana, el lunes o dentro de una
 * semana. Antes no existia: la alarma exacta se programaba una sola vez y un aviso diario no se
 * volvia a oir hasta reiniciar el movil. Al vivir aqui, sin Android de por medio, se puede probar en
 * la JVM dia a dia, que es donde estan los casos raros (la mascara de dias, la cita que ya paso, el
 * aviso que se crea a las 8:00 para las 9:00 del mismo dia).
 */
object NextOccurrence {

    /** Todos los dias de la semana, en el orden de la mascara (lunes primero). */
    const val EVERY_DAY = "1111111"

    private const val DAYS_PER_WEEK = 7

    /**
     * Proximo momento en que el aviso debe sonar, o null si no va a sonar nunca mas (una cita que ya
     * paso, una mascara sin ningun dia, una hora imposible).
     *
     * Nunca devuelve [now] ni un instante anterior: si el aviso vence justo ahora, la proxima es la
     * siguiente.
     */
    fun next(spec: ReminderSpec, now: LocalDateTime): LocalDateTime? {
        if (spec.hour !in 0..23 || spec.minute !in 0..59) return null

        spec.onDate?.let { date ->
            val cita = date.atTime(spec.hour, spec.minute)
            return cita.takeIf { it.isAfter(now) }
        }

        val days = mask(spec.daysOfWeek)
        if (days.none { it == '1' }) return null
        // Ocho dias: con la mascara mas restrictiva (un solo dia a la semana) siempre hay una.
        for (offset in 0..DAYS_PER_WEEK) {
            val date = now.toLocalDate().plusDays(offset.toLong())
            if (days[date.dayOfWeek.value - 1] != '1') continue
            val candidate = date.atTime(spec.hour, spec.minute)
            if (candidate.isAfter(now)) return candidate
        }
        return null
    }

    /** Mascara de siete caracteres: lo que falte o no sea '1' cuenta como dia apagado. */
    private fun mask(days: String?): String {
        val raw = days.orEmpty()
        return String(CharArray(DAYS_PER_WEEK) { index -> if (index < raw.length && raw[index] == '1') '1' else '0' })
    }
}
