package es.guardianos.senior.data

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import es.guardianos.senior.service.MemoryReminderWorker
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID

class CaregiverViewModel(application: Application) : AndroidViewModel(application) {
    private val db = SeniorDatabase.getInstance(application)
    private val reminderDao = db.reminderDao()
    private val caregiverDao = db.caregiverDao()
    private val shoppingDao = db.shoppingDao()

    val reminders: StateFlow<List<ReminderEntity>> = reminderDao.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val caregivers: StateFlow<List<CaregiverEntity>> = caregiverDao.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val shoppingItems: StateFlow<List<ShoppingItemEntity>> = shoppingDao.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun addReminder(
        content: String,
        type: ReminderType,
        hour: Int,
        minute: Int,
        daysOfWeek: String,
        requiresConfirmation: Boolean,
        onDate: String? = null,
    ) {
        if (content.isBlank()) return
        viewModelScope.launch {
            val date = parseDate(onDate)
            val reminder = ReminderEntity(
                id = UUID.randomUUID().toString(),
                type = type,
                content = content.trim(),
                hour = hour.coerceIn(0, 23),
                minute = minute.coerceIn(0, 59),
                // Una cita de un solo dia se guarda con el dia de la semana de esa fecha: asi la
                // consulta de avisos vencidos la encuentra sin tocar el resto de la logica.
                daysOfWeek = date?.let { maskForDate(it) } ?: daysOfWeek,
                recurring = date == null,
                requiresConfirmation = requiresConfirmation,
                onDate = date?.toString(),
            )
            reminderDao.insert(reminder)
            // Sin esto el aviso solo salia en el chequeo de cada 15 minutos.
            MemoryReminderWorker.scheduleExact(getApplication<Application>(), reminder)
        }
    }

    fun deleteReminder(id: String) {
        viewModelScope.launch {
            val existing = reminderDao.getById(id)
            reminderDao.deleteById(id)
            existing?.let { MemoryReminderWorker.cancel(getApplication<Application>(), it) }
        }
    }

    fun updateReminder(
        id: String,
        content: String,
        type: ReminderType,
        hour: Int,
        minute: Int,
        daysOfWeek: String,
        requiresConfirmation: Boolean,
        previousMissedCount: Int = 0,
        onDate: String? = null,
    ) {
        if (id.isBlank() || content.isBlank()) return
        viewModelScope.launch {
            val date = parseDate(onDate)
            val reminder = ReminderEntity(
                id = id,
                type = type,
                content = content.trim(),
                hour = hour.coerceIn(0, 23),
                minute = minute.coerceIn(0, 59),
                daysOfWeek = date?.let { maskForDate(it) } ?: daysOfWeek,
                recurring = date == null,
                requiresConfirmation = requiresConfirmation,
                missedCount = previousMissedCount,
                onDate = date?.toString(),
            )
            reminderDao.insert(reminder)
            MemoryReminderWorker.scheduleExact(getApplication<Application>(), reminder)
        }
    }

    /** Fecha escrita por la familia ("2026-03-12"); null si esta vacia o no vale. */
    private fun parseDate(raw: String?): LocalDate? {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return null
        return runCatching { LocalDate.parse(clean) }.getOrNull()
    }

    /** Mascara lunes..domingo con el dia de la semana de [date]. */
    private fun maskForDate(date: LocalDate): String {
        val days = CharArray(7) { '0' }
        days[date.dayOfWeek.value - 1] = '1'
        return String(days)
    }

    fun addCaregiver(name: String, phone: String, relation: String, isPrimary: Boolean) {
        if (name.isBlank() || phone.isBlank()) return
        viewModelScope.launch {
            if (isPrimary) {
                caregivers.value.forEach { caregiver ->
                    if (caregiver.isPrimary) {
                        caregiverDao.upsert(caregiver.copy(isPrimary = false))
                    }
                }
            }

            caregiverDao.upsert(
                CaregiverEntity(
                    id = UUID.randomUUID().toString(),
                    name = name.trim(),
                    phone = phone.trim(),
                    relation = relation.trim(),
                    isPrimary = isPrimary
                )
            )
        }
    }

    fun deleteCaregiver(id: String) {
        if (id.isBlank()) return
        viewModelScope.launch { caregiverDao.deleteById(id) }
    }

    /**
     * La familia decide a quien se avisa en una emergencia. Se lee la lista de la base y no la del
     * `StateFlow` porque el panel puede pulsar la casilla antes de que llegue la primera emision.
     */
    fun setCaregiverNotifyFall(id: String, notify: Boolean) {
        if (id.isBlank()) return
        viewModelScope.launch {
            val caregiver = caregiverDao.getAllOnce().firstOrNull { it.id == id } ?: return@launch
            caregiverDao.upsert(caregiver.copy(notifyFallDetection = notify))
        }
    }

    fun addShoppingItem(name: String, quantity: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            shoppingDao.upsert(
                ShoppingItemEntity(
                    id = UUID.randomUUID().toString(),
                    name = name.trim(),
                    quantity = quantity.trim().ifBlank { null }
                )
            )
        }
    }

    fun setBought(id: String, bought: Boolean) {
        viewModelScope.launch {
            shoppingDao.setBought(id, bought)
        }
    }

    fun removeShoppingItem(id: String) {
        viewModelScope.launch {
            shoppingDao.deleteById(id)
        }
    }
}
