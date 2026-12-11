package es.guardianos.senior.core.quiet

import java.time.LocalDate

/**
 * Una ventana del "modo tranquilo": el rato en que el movil no debe sonar (la misa, la consulta del
 * medico, la siesta). Los dias se refieren al dia en que **empieza** la ventana, asi que una ventana
 * de 23:00 a 08:00 del lunes empieza el lunes y termina el martes de madrugada.
 */
data class QuietWindow(
    val label: String,
    val startMinute: Int,
    val endMinute: Int,
    /** Mascara lunes..domingo con '1' en los dias en que empieza la ventana. */
    val days: String = QuietSchedule.DEFAULT_DAYS,
)

/**
 * Siguiente cambio de estado del modo tranquilo: dentro de [minutesFromNow] minutos el movil entra
 * o sale del silencio. [window] es la ventana que lo provoca.
 */
data class QuietChange(
    val minutesFromNow: Int,
    val becomesQuiet: Boolean,
    val window: QuietWindow?,
)

/**
 * Reglas puras del modo tranquilo.
 *
 * La familia elige las ventanas en el panel; el movil solo las aplica. Aqui no hay Android ni
 * alarmas: solo cuentas de minutos y dias, para poder probar en la JVM los casos que de verdad
 * importan (la ventana que cruza la medianoche, el domingo de misa, el cambio de hora).
 */
object QuietSchedule {

    const val DEFAULT_DAYS = "1111111"
    const val MINUTES_PER_DAY = 24 * 60
    const val MAX_LABEL_LENGTH = 24

    private const val DAYS_PER_WEEK = 7
    private const val WEEK_MINUTES = DAYS_PER_WEEK * MINUTES_PER_DAY

    /** Nombres completos, en el orden de la mascara (lunes primero). */
    val WEEKDAY_NAMES: List<String> = listOf(
        "lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo",
    )

    /** Etiquetas cortas para los botones del panel. */
    val SHORT_DAY_NAMES: List<String> = listOf("L", "M", "X", "J", "V", "S", "D")

    /** "9:5" no existe: se guarda en minutos y se enseña siempre como HH:MM. */
    fun clock(minuteOfDay: Int): String {
        val minute = normalizeMinute(minuteOfDay)
        return "%02d:%02d".format(minute / 60, minute % 60)
    }

    /** Indice lunes = 0 ... domingo = 6 del dia de hoy en el movil. */
    fun dayIndexToday(): Int = LocalDate.now().dayOfWeek.value - 1

    /** Indice lunes = 0 de un dia concreto (para pruebas y para el panel). */
    fun dayIndexOf(date: LocalDate): Int = date.dayOfWeek.value - 1

    fun dayName(index: Int): String = WEEKDAY_NAMES[normalizeDay(index)]

    /** Fuerza la mascara a siete caracteres: lo que falte o no sea '1' cuenta como apagado. */
    fun daysMask(days: String?): String {
        val raw = days.orEmpty()
        return String(CharArray(DAYS_PER_WEEK) { index -> if (index < raw.length && raw[index] == '1') '1' else '0' })
    }

    /** "todos los días", "de lunes a viernes", "sábados y domingos" o "los domingos". */
    fun describeDays(days: String?): String {
        val mask = daysMask(days)
        if (mask.all { it == '1' }) return "todos los días"
        if (mask == "1111100") return "de lunes a viernes"
        if (mask == "0000011") return "sábados y domingos"
        val names = mask.mapIndexedNotNull { index, flag -> if (flag == '1') WEEKDAY_NAMES[index] else null }
        return when (names.size) {
            0 -> "ningún día"
            1 -> "los ${names.first().let { if (it.endsWith("s")) it else it + "s" }}"
            else -> names.dropLast(1).joinToString(", ") + " y " + names.last()
        }
    }

    /** Frase para el panel: "Misa: los domingos de 11:00 a 12:30". */
    fun describe(window: QuietWindow): String {
        val label = window.label.trim().ifEmpty { "Silencio" }
        return "$label: ${describeDays(window.days)} de ${clock(window.startMinute)} a ${clock(window.endMinute)}"
    }

    /** Motivo por el que una ventana no vale; null si esta bien. */
    fun problem(window: QuietWindow): String? {
        val label = window.label.trim()
        return when {
            label.isEmpty() -> "Ponle un nombre (por ejemplo, Misa)."
            label.length > MAX_LABEL_LENGTH -> "El nombre es demasiado largo."
            label.contains('|') || label.contains(';') -> "El nombre no puede llevar | ni ;"
            window.startMinute !in 0 until MINUTES_PER_DAY -> "La hora de inicio tiene que estar entre 00:00 y 23:59."
            window.endMinute !in 0 until MINUTES_PER_DAY -> "La hora de fin tiene que estar entre 00:00 y 23:59."
            window.startMinute == window.endMinute -> "La hora de inicio y la de fin no pueden ser iguales."
            daysMask(window.days).none { it == '1' } -> "Elige al menos un día."
            else -> null
        }
    }

    fun isValid(window: QuietWindow): Boolean = problem(window) == null

    /** True si [window] silencia el movil en ese dia (lunes = 0) y minuto del dia. */
    fun isQuiet(window: QuietWindow, dayIndex: Int, minuteOfDay: Int): Boolean {
        val day = normalizeDay(dayIndex)
        val minute = normalizeMinute(minuteOfDay)
        val startsToday = daysMask(window.days)[day] == '1'
        if (startsToday && insideSameDay(window, minute)) return true
        // Cola de una ventana que empezo ayer y pasa de medianoche (23:00 a 08:00).
        val startedYesterday = daysMask(window.days)[(day + DAYS_PER_WEEK - 1) % DAYS_PER_WEEK] == '1'
        return window.startMinute > window.endMinute && startedYesterday && minute < window.endMinute
    }

    fun isQuiet(windows: List<QuietWindow>, dayIndex: Int, minuteOfDay: Int): Boolean =
        windows.any { isQuiet(it, dayIndex, minuteOfDay) }

    /** Ventana que esta silenciando ahora mismo, si hay alguna. */
    fun activeWindow(windows: List<QuietWindow>, dayIndex: Int, minuteOfDay: Int): QuietWindow? =
        windows.firstOrNull { isQuiet(it, dayIndex, minuteOfDay) }

    /** Minutos que le quedan a la ventana activa; null si esa ventana no esta activa. */
    fun minutesUntilEnd(window: QuietWindow, dayIndex: Int, minuteOfDay: Int): Int? {
        if (!isQuiet(window, dayIndex, minuteOfDay)) return null
        val day = normalizeDay(dayIndex)
        val minute = normalizeMinute(minuteOfDay)
        val startedYesterday = daysMask(window.days)[(day + DAYS_PER_WEEK - 1) % DAYS_PER_WEEK] == '1'
        return when {
            window.startMinute > window.endMinute && minute < window.endMinute && startedYesterday ->
                window.endMinute - minute
            window.startMinute < window.endMinute -> window.endMinute - minute
            else -> MINUTES_PER_DAY - minute + window.endMinute
        }
    }

    /**
     * Proximo cambio del modo tranquilo a partir de ahora mismo. Se busca minuto a minuto durante una
     * semana entera: son 10.080 comprobaciones sin memoria ni estado y asi no hay forma de saltarse
     * una ventana rara (varios dias seguidos, medianoche, un solo dia a la semana).
     */
    fun nextChange(windows: List<QuietWindow>, dayIndex: Int, minuteOfDay: Int): QuietChange? {
        if (windows.isEmpty()) return null
        val startDay = normalizeDay(dayIndex)
        val startMinute = normalizeMinute(minuteOfDay)
        val quietNow = isQuiet(windows, startDay, startMinute)
        for (offset in 1..WEEK_MINUTES) {
            val total = startMinute + offset
            val day = (startDay + total / MINUTES_PER_DAY) % DAYS_PER_WEEK
            val minute = total % MINUTES_PER_DAY
            val quiet = isQuiet(windows, day, minute)
            if (quiet != quietNow) {
                val window = if (quiet) {
                    activeWindow(windows, day, minute)
                } else {
                    activeWindow(windows, startDay, startMinute)
                }
                return QuietChange(minutesFromNow = offset, becomesQuiet = quiet, window = window)
            }
        }
        return null
    }

    /** Texto guardado en DataStore: "Misa|660|750|0000001". */
    fun encode(window: QuietWindow): String = listOf(
        window.label.trim(),
        window.startMinute.toString(),
        window.endMinute.toString(),
        daysMask(window.days),
    ).joinToString("|")

    fun decode(line: String?): QuietWindow? {
        val parts = line?.split('|') ?: return null
        if (parts.size != 4) return null
        val start = parts[1].toIntOrNull() ?: return null
        val end = parts[2].toIntOrNull() ?: return null
        val window = QuietWindow(label = parts[0], startMinute = start, endMinute = end, days = parts[3])
        return window.takeIf { isValid(it) }
    }

    fun encodeAll(windows: List<QuietWindow>): String =
        windows.filter { isValid(it) }.joinToString(";") { encode(it) }

    fun decodeAll(raw: String?): List<QuietWindow> =
        raw.orEmpty().split(';').mapNotNull { decode(it) }

    private fun insideSameDay(window: QuietWindow, minute: Int): Boolean =
        if (window.startMinute < window.endMinute) {
            minute >= window.startMinute && minute < window.endMinute
        } else {
            minute >= window.startMinute
        }

    private fun normalizeDay(dayIndex: Int): Int = ((dayIndex % DAYS_PER_WEEK) + DAYS_PER_WEEK) % DAYS_PER_WEEK

    private fun normalizeMinute(minuteOfDay: Int): Int =
        ((minuteOfDay % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY
}
