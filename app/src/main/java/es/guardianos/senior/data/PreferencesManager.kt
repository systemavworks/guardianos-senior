package es.guardianos.senior.data
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import es.guardianos.senior.core.quiet.QuietSchedule
import es.guardianos.senior.core.quiet.QuietWindow
import es.guardianos.senior.core.security.PinGate
import es.guardianos.senior.core.security.PinPolicy
import es.guardianos.senior.core.security.SecretWordPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "senior_config")

object PreferencesManager {
    /** PIN del panel: el registro con sal (nunca el numero) y el estado del bloqueo. */
    data class CaregiverPinState(
        val record: String?,
        val gate: String?,
        /** Palabra secreta de la familia (registro con sal); null si no hay. */
        val secretWord: String? = null,
    )

    /**
     * Ciudad que la familia fija para el tiempo y las noticias locales. Si no hay nada guardado se
     * usa la ubicacion del movil (o Madrid como ultimo recurso).
     */
    data class WeatherPlace(
        val name: String,
        val latitude: Double,
        val longitude: Double,
    )

    /**
     * Modo tranquilo: rato en que el movil no debe sonar. Con la lista vacia no se silencia nada,
     * aunque el interruptor este encendido.
     */
    data class QuietConfig(
        val enabled: Boolean = false,
        val windows: List<QuietWindow> = emptyList(),
    )

    /**
     * Filtro de llamadas de desconocidos. [allowedNumbers] son los telefonos que la familia añade a
     * mano; los de la pestaña Familia se leen de Room y el 112 pasa siempre.
     */
    data class CallGuardConfig(
        val enabled: Boolean = false,
        val blockHidden: Boolean = true,
        val allowedNumbers: Set<String> = emptySet(),
    )

    /** Ultima llamada que el filtro no dejo sonar, para que la familia lo vea en el panel. */
    data class BlockedCall(val number: String, val at: Long)

    private object Keys {
        val AUTO_ANSWER = booleanPreferencesKey("auto_answer")
        val AUTO_ANSWER_RINGS = intPreferencesKey("auto_answer_rings")
        val EMERGENCY_CONTACTS = stringSetPreferencesKey("emergency_contacts")
        val FALL_SENSITIVITY = floatPreferencesKey("fall_sensitivity")
        val MODE_LEVEL = intPreferencesKey("mode_level") // 0-3
        val CAREGIVER_PIN_RECORD = stringPreferencesKey("caregiver_pin_record")
        val CAREGIVER_PIN_GATE = stringPreferencesKey("caregiver_pin_gate")
        val SECRET_WORD_RECORD = stringPreferencesKey("secret_word_record")
        /** Voz del ayudante encendida (por defecto si: es la ayuda que espera el mayor). */
        val VOICE_ENABLED = booleanPreferencesKey("voice_enabled")
        /** Ciudad elegida por la familia para el tiempo y las noticias de la zona. */
        val WEATHER_PLACE_NAME = stringPreferencesKey("weather_place_name")
        val WEATHER_PLACE_LAT = doublePreferencesKey("weather_place_lat")
        val WEATHER_PLACE_LON = doublePreferencesKey("weather_place_lon")
        /** Clave de la v1.0.0, que guardaba el PIN en claro: solo se lee para migrarla. */
        val LEGACY_CAREGIVER_PIN = stringPreferencesKey("caregiver_pin")

        /** Modo tranquilo: interruptor, ventanas y el modo de sonido que habia antes de silenciar. */
        val QUIET_ENABLED = booleanPreferencesKey("quiet_enabled")
        val QUIET_WINDOWS = stringPreferencesKey("quiet_windows")
        val QUIET_SAVED_RINGER = intPreferencesKey("quiet_saved_ringer")

        /** Filtro de llamadas de desconocidos. */
        val CALL_GUARD_ENABLED = booleanPreferencesKey("call_guard_enabled")
        val CALL_GUARD_BLOCK_HIDDEN = booleanPreferencesKey("call_guard_block_hidden")
        val CALL_GUARD_ALLOWED = stringSetPreferencesKey("call_guard_allowed")
        val CALL_GUARD_LAST_NUMBER = stringPreferencesKey("call_guard_last_number")
        val CALL_GUARD_LAST_AT = longPreferencesKey("call_guard_last_at")

        /**
         * Vigilancia de caidas encendida. Se guarda para que la pantalla de inicio no diga
         * "VIGILANCIA ACTIVA" cuando el servicio ya no esta (ni al reves) y para volver a encenderla
         * tras un reinicio del movil.
         */
        val FALL_WATCH_ENABLED = booleanPreferencesKey("fall_watch_enabled")
    }

    fun autoAnswer(context: Context): Flow<Boolean> =
        context.dataStore.data.map { it[Keys.AUTO_ANSWER] ?: false }

    fun emergencyContacts(context: Context): Flow<Set<String>> =
        context.dataStore.data.map { it[Keys.EMERGENCY_CONTACTS] ?: emptySet() }

    fun modeLevel(context: Context): Flow<Int> =
        context.dataStore.data.map { it[Keys.MODE_LEVEL] ?: 0 }

    fun fallSensitivity(context: Context): Flow<Float> =
        context.dataStore.data.map { it[Keys.FALL_SENSITIVITY] ?: 15.0f }

    /** Voz del ayudante: activada salvo que el mayor la haya apagado. */
    fun voiceEnabled(context: Context): Flow<Boolean> =
        context.dataStore.data.map { it[Keys.VOICE_ENABLED] ?: true }

    suspend fun setVoiceEnabled(context: Context, enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.VOICE_ENABLED] = enabled }
    }

    /** Ciudad elegida por la familia; null = usar la ubicacion del movil. */
    fun weatherPlace(context: Context): Flow<WeatherPlace?> =
        context.dataStore.data.map { prefs ->
            val name = prefs[Keys.WEATHER_PLACE_NAME]?.takeIf { it.isNotBlank() } ?: return@map null
            val lat = prefs[Keys.WEATHER_PLACE_LAT] ?: return@map null
            val lon = prefs[Keys.WEATHER_PLACE_LON] ?: return@map null
            WeatherPlace(name = name, latitude = lat, longitude = lon)
        }

    suspend fun setWeatherPlace(context: Context, place: WeatherPlace) {
        context.dataStore.edit { prefs ->
            prefs[Keys.WEATHER_PLACE_NAME] = place.name
            prefs[Keys.WEATHER_PLACE_LAT] = place.latitude
            prefs[Keys.WEATHER_PLACE_LON] = place.longitude
        }
    }

    /** Vuelve a usar el GPS del movil para el tiempo y las noticias locales. */
    suspend fun clearWeatherPlace(context: Context) {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.WEATHER_PLACE_NAME)
            prefs.remove(Keys.WEATHER_PLACE_LAT)
            prefs.remove(Keys.WEATHER_PLACE_LON)
        }
    }

    fun caregiverPinState(context: Context): Flow<CaregiverPinState> =
        context.dataStore.data.map { prefs ->
            CaregiverPinState(
                record = prefs[Keys.CAREGIVER_PIN_RECORD],
                gate = prefs[Keys.CAREGIVER_PIN_GATE],
                secretWord = prefs[Keys.SECRET_WORD_RECORD],
            )
        }

    /**
     * Guarda la palabra secreta como hash con sal. Devuelve false si la palabra no vale (ver
     * [SecretWordPolicy.problem]) y entonces no se toca lo que hubiera guardado.
     */
    suspend fun setSecretWord(context: Context, word: String): Boolean {
        val record = SecretWordPolicy.newRecord(word) ?: return false
        context.dataStore.edit { prefs -> prefs[Keys.SECRET_WORD_RECORD] = record }
        return true
    }

    suspend fun clearSecretWord(context: Context) {
        context.dataStore.edit { prefs -> prefs.remove(Keys.SECRET_WORD_RECORD) }
    }

    /** Guarda el PIN como hash con sal (PBKDF2) y deja el bloqueo limpio. */
    suspend fun setCaregiverPin(context: Context, pin: String) {
        val record = PinPolicy.newPinRecord(pin) ?: return
        context.dataStore.edit { prefs ->
            prefs[Keys.CAREGIVER_PIN_RECORD] = record
            prefs[Keys.CAREGIVER_PIN_GATE] = PinGate().encode()
            prefs.remove(Keys.LEGACY_CAREGIVER_PIN)
        }
    }

    suspend fun setCaregiverPinGate(context: Context, gate: PinGate) {
        context.dataStore.edit { prefs ->
            prefs[Keys.CAREGIVER_PIN_GATE] = gate.encode()
        }
    }

    /**
     * Migra el PIN en claro de la v1.0.0: si es aceptable se guarda su hash y en cualquier caso se
     * borra el texto plano. Un PIN debil (como el 1234 de fabrica) no se migra: la familia tiene
     * que crear uno nuevo.
     */
    suspend fun migrateCaregiverPin(context: Context) {
        context.dataStore.edit { prefs ->
            val legacy = prefs[Keys.LEGACY_CAREGIVER_PIN]
            if (legacy != null && prefs[Keys.CAREGIVER_PIN_RECORD] == null && PinPolicy.pinProblem(legacy) == null) {
                PinPolicy.newPinRecord(legacy)?.let { prefs[Keys.CAREGIVER_PIN_RECORD] = it }
            }
            prefs.remove(Keys.LEGACY_CAREGIVER_PIN)
        }
    }

    suspend fun update(context: Context, key: Preferences.Key<*>, value: Any) {
        context.dataStore.edit { prefs ->
            when (key) {
                Keys.AUTO_ANSWER -> prefs[Keys.AUTO_ANSWER] = value as Boolean
                Keys.AUTO_ANSWER_RINGS -> prefs[Keys.AUTO_ANSWER_RINGS] = value as Int
                Keys.EMERGENCY_CONTACTS -> prefs[Keys.EMERGENCY_CONTACTS] = value as Set<String>
                Keys.FALL_SENSITIVITY -> prefs[Keys.FALL_SENSITIVITY] = value as Float
                Keys.MODE_LEVEL -> prefs[Keys.MODE_LEVEL] = value as Int
                Keys.VOICE_ENABLED -> prefs[Keys.VOICE_ENABLED] = value as Boolean
                Keys.CAREGIVER_PIN_RECORD -> prefs[Keys.CAREGIVER_PIN_RECORD] = value as String
            }
        }
    }

    // --- Modo tranquilo -------------------------------------------------------------------------

    fun quietConfig(context: Context): Flow<QuietConfig> =
        context.dataStore.data.map { prefs -> prefs.toQuietConfig() }

    /** Lectura puntual para el servicio de silencio (una sola pasada por DataStore). */
    suspend fun quietConfigNow(context: Context): QuietConfig =
        context.dataStore.data.first().toQuietConfig()

    suspend fun setQuietEnabled(context: Context, enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.QUIET_ENABLED] = enabled }
    }

    suspend fun setQuietWindows(context: Context, windows: List<QuietWindow>) {
        context.dataStore.edit { prefs -> prefs[Keys.QUIET_WINDOWS] = QuietSchedule.encodeAll(windows) }
    }

    /** Modo de sonido que tenia el movil antes de silenciarlo; -1 si no habia nada guardado. */
    suspend fun savedRingerNow(context: Context): Int =
        context.dataStore.data.first()[Keys.QUIET_SAVED_RINGER] ?: -1

    suspend fun setSavedRinger(context: Context, mode: Int) {
        context.dataStore.edit { prefs -> prefs[Keys.QUIET_SAVED_RINGER] = mode }
    }

    private fun Preferences.toQuietConfig(): QuietConfig = QuietConfig(
        enabled = this[Keys.QUIET_ENABLED] ?: false,
        windows = QuietSchedule.decodeAll(this[Keys.QUIET_WINDOWS]),
    )

    // --- Llamadas de desconocidos --------------------------------------------------------------

    fun callGuardConfig(context: Context): Flow<CallGuardConfig> =
        context.dataStore.data.map { prefs -> prefs.toCallGuardConfig() }

    /** Lectura puntual desde el filtro de llamadas: tiene que responder en milisegundos. */
    suspend fun callGuardConfigNow(context: Context): CallGuardConfig =
        context.dataStore.data.first().toCallGuardConfig()

    suspend fun setCallGuardEnabled(context: Context, enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.CALL_GUARD_ENABLED] = enabled }
    }

    suspend fun setCallGuardBlockHidden(context: Context, blockHidden: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.CALL_GUARD_BLOCK_HIDDEN] = blockHidden }
    }

    /** Añade un telefono a la lista de permitidos; devuelve false si estaba vacio o repetido. */
    suspend fun addCallGuardNumber(context: Context, number: String): Boolean {
        val clean = number.trim()
        if (clean.isEmpty()) return false
        var added = false
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.CALL_GUARD_ALLOWED] ?: emptySet()
            if (clean !in current) {
                prefs[Keys.CALL_GUARD_ALLOWED] = current + clean
                added = true
            }
        }
        return added
    }

    suspend fun removeCallGuardNumber(context: Context, number: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.CALL_GUARD_ALLOWED] ?: emptySet()
            prefs[Keys.CALL_GUARD_ALLOWED] = current - number
        }
    }

    /** Ultima llamada bloqueada (null si no hay ninguna anotada). */
    fun lastBlockedCall(context: Context): Flow<BlockedCall?> =
        context.dataStore.data.map { prefs ->
            val number = prefs[Keys.CALL_GUARD_LAST_NUMBER] ?: return@map null
            BlockedCall(number = number, at = prefs[Keys.CALL_GUARD_LAST_AT] ?: 0L)
        }

    suspend fun recordBlockedCall(context: Context, number: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.CALL_GUARD_LAST_NUMBER] = number
            prefs[Keys.CALL_GUARD_LAST_AT] = System.currentTimeMillis()
        }
    }

    suspend fun clearBlockedCall(context: Context) {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.CALL_GUARD_LAST_NUMBER)
            prefs.remove(Keys.CALL_GUARD_LAST_AT)
        }
    }

    private fun Preferences.toCallGuardConfig(): CallGuardConfig = CallGuardConfig(
        enabled = this[Keys.CALL_GUARD_ENABLED] ?: false,
        blockHidden = this[Keys.CALL_GUARD_BLOCK_HIDDEN] ?: true,
        allowedNumbers = this[Keys.CALL_GUARD_ALLOWED] ?: emptySet(),
    )

    // --- Vigilancia de caidas -------------------------------------------------------------------

    /** True si el mayor tiene la vigilancia de caidas encendida (lo pinta la pantalla de inicio). */
    fun fallWatchEnabled(context: Context): Flow<Boolean> =
        context.dataStore.data.map { prefs -> prefs[Keys.FALL_WATCH_ENABLED] ?: false }

    /** Lectura puntual para el arranque: si toca volver a encender el servicio. */
    suspend fun fallWatchEnabledNow(context: Context): Boolean =
        context.dataStore.data.first()[Keys.FALL_WATCH_ENABLED] ?: false

    suspend fun setFallWatchEnabled(context: Context, enabled: Boolean) {
        context.dataStore.edit { prefs -> prefs[Keys.FALL_WATCH_ENABLED] = enabled }
    }
}

