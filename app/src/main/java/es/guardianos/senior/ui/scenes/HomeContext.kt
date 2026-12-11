package es.guardianos.senior.ui.scenes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import es.guardianos.senior.data.CaregiverEntity
import es.guardianos.senior.data.ReminderEntity
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Utilidades de fecha y recordatorios compartidas por la pantalla de inicio y el ayudante.
 *
 * Viven aqui (y no dentro de HomeScreen) para que el ayudante hable exactamente de los mismos
 * avisos que ve el mayor en casa, sin duplicar reglas de dias ni de confirmacion.
 */

/** Reloj compartido: se refresca cada [refreshMs], suficiente para el minuto y barato en bateria. */
@Composable
internal fun rememberNow(refreshMs: Long = 15_000L): State<Calendar> {
    val state = remember { mutableStateOf(Calendar.getInstance()) }
    LaunchedEffect(refreshMs) {
        while (true) {
            state.value = Calendar.getInstance()
            delay(refreshMs)
        }
    }
    return state
}

internal fun greetingFor(now: Calendar): String = when (now.get(Calendar.HOUR_OF_DAY)) {
    in 6..11 -> "Buenos días"
    in 12..19 -> "Buenas tardes"
    else -> "Buenas noches"
}

internal fun formatDate(now: Calendar): String =
    SimpleDateFormat("EEEE d 'de' MMMM", Locale("es", "ES")).format(now.time)

internal fun formatTime(hour: Int, minute: Int): String =
    String.format(Locale.getDefault(), "%02d:%02d", hour, minute)

/** Indice de hoy en el formato de la base de datos: 0 = lunes ... 6 = domingo. */
internal fun todayIndex(now: Calendar): Int = (now.get(Calendar.DAY_OF_WEEK) + 5) % 7

/** Fecha de hoy en el mismo formato que guarda la base de datos (yyyy-MM-dd). */
internal fun isoDate(now: Calendar = Calendar.getInstance()): String = String.format(
    Locale.ROOT,
    "%04d-%02d-%02d",
    now.get(Calendar.YEAR),
    now.get(Calendar.MONTH) + 1,
    now.get(Calendar.DAY_OF_MONTH),
)

/**
 * Avisos que tocan hoy, en orden de hora.
 *
 * Un aviso normal depende del dia de la semana; una cita con [ReminderEntity.onDate] solo cuenta
 * ese dia concreto, aunque el dia de la semana coincida en otra semana.
 */
internal fun remindersToday(
    reminders: List<ReminderEntity>,
    now: Calendar = Calendar.getInstance(),
): List<ReminderEntity> {
    val index = todayIndex(now)
    val today = isoDate(now)
    return reminders
        .filter { reminder ->
            val oneOff = reminder.onDate?.takeIf { it.isNotBlank() }
            if (oneOff != null) {
                oneOff == today
            } else {
                reminder.daysOfWeek.getOrNull(index) == '1'
            }
        }
        .sortedBy { it.hour * 60 + it.minute }
}

/**
 * True si el aviso ya se confirmo hoy. La marca se guarda como instante, asi que hay que comparar
 * dia natural: si no, un aviso confirmado ayer seguiria apareciendo como hecho para siempre.
 */
internal fun isConfirmedToday(
    reminder: ReminderEntity,
    now: Calendar = Calendar.getInstance(),
): Boolean {
    val confirmedAt = reminder.confirmedAt ?: return false
    val then = Calendar.getInstance().apply { timeInMillis = confirmedAt }
    return then.get(Calendar.ERA) == now.get(Calendar.ERA) &&
        then.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
        then.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
}

/** Avisos de hoy que siguen sin confirmar (lo que de verdad queda por hacer). */
internal fun pendingToday(
    reminders: List<ReminderEntity>,
    now: Calendar = Calendar.getInstance(),
): List<ReminderEntity> = remindersToday(reminders, now).filterNot { isConfirmedToday(it, now) }

/**
 * Siguiente aviso de hoy que aun no ha pasado y sigue pendiente. Si no queda ninguno devuelve null
 * y la cabecera muestra el mensaje de calma.
 */
internal fun nextReminderToday(
    reminders: List<ReminderEntity>,
    now: Calendar = Calendar.getInstance(),
): ReminderEntity? {
    val minutesNow = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
    return pendingToday(reminders, now)
        .filter { it.hour * 60 + it.minute >= minutesNow }
        .minByOrNull { it.hour * 60 + it.minute }
}

/** Etiqueta de apoyo para el aviso ("Medicación a las 09:00 con María"). */
internal fun scheduleLabel(reminder: ReminderEntity, caregiver: CaregiverEntity?): String {
    val who = caregiver?.name?.let { " con $it" }.orEmpty()
    return "${reminder.content} a las ${formatTime(reminder.hour, reminder.minute)}$who"
}
