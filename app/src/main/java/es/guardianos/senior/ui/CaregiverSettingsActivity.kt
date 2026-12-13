package es.guardianos.senior.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import es.guardianos.senior.core.calls.CallGuard
import es.guardianos.senior.core.contacts.ContactDirectory
import es.guardianos.senior.core.quiet.QuietSchedule
import es.guardianos.senior.core.quiet.QuietWindow
import es.guardianos.senior.data.CaregiverPinManager
import es.guardianos.senior.data.CaregiverViewModel
import es.guardianos.senior.data.PlaceSearch
import es.guardianos.senior.data.PreferencesManager
import es.guardianos.senior.data.ReminderType
import es.guardianos.senior.service.CallGuardCenter
import es.guardianos.senior.service.QuietHoursManager
import es.guardianos.senior.ui.components.SeniorTabPill
import es.guardianos.senior.ui.theme.GuardianOSSeniorTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.text.KeyboardOptions
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Date
import java.util.Locale

class CaregiverSettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialTab = intent.getIntExtra(EXTRA_TAB, 0)
        setContent {
            GuardianOSSeniorTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    CaregiverSettingsRoute(initialTab = initialTab)
                }
            }
        }
    }

    companion object {
        /** Pestana inicial: 1 = Ajustes (ciudad del tiempo), 2 = Avisos. 0 = Hoy. */
        const val EXTRA_TAB = "extra_tab"
    }
}

@Composable
private fun CaregiverSettingsRoute(
    initialTab: Int = 0,
    vm: CaregiverViewModel = viewModel(),
) {
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current

    var unlocked by remember { mutableStateOf(false) }
    var newPin by remember { mutableStateOf("") }
    var newPinMessage by remember { mutableStateOf<String?>(null) }
    var newPinSaved by remember { mutableStateOf(false) }

    if (!unlocked) {
        CaregiverPinGate(onUnlocked = { unlocked = true })
        return
    }

    val reminders by vm.reminders.collectAsStateWithLifecycle()
    val caregivers by vm.caregivers.collectAsStateWithLifecycle()
    val shopping by vm.shoppingItems.collectAsStateWithLifecycle()

    var reminderText by remember { mutableStateOf("") }
    var reminderHour by remember { mutableStateOf("9") }
    var reminderMinute by remember { mutableStateOf("0") }
    var reminderType by remember { mutableStateOf(ReminderType.MEDICATION) }
    var requiresConfirmation by remember { mutableStateOf(true) }
    val selectedDays = remember { mutableStateListOf(true, true, true, true, true, true, true) }
    var editingReminderId by remember { mutableStateOf<String?>(null) }
    var editingPreviousMissedCount by remember { mutableStateOf(0) }

    var caregiverName by remember { mutableStateOf("") }
    var caregiverPhone by remember { mutableStateOf("") }
    var caregiverPrimary by remember { mutableStateOf(false) }
    var caregiverRelation by remember { mutableStateOf(ContactDirectory.RELATIONS.first()) }

    // Cita de un solo dia: vacio = se repite todas las semanas.
    var reminderDate by remember { mutableStateOf("") }
    var reminderDateError by remember { mutableStateOf<String?>(null) }

    // Ciudad del tiempo y de las noticias locales.
    var cityQuery by remember { mutableStateOf("") }
    var cityMessage by remember { mutableStateOf<String?>(null) }
    val configuredPlace by PreferencesManager.weatherPlace(context)
        .collectAsStateWithLifecycle(initialValue = null)

    var shoppingName by remember { mutableStateOf("") }
    var shoppingQty by remember { mutableStateOf("") }
    var guidedMode by remember { mutableStateOf(true) }

    // Palabra secreta: alternativa al PIN para entrar en este panel.
    var secretWord by remember { mutableStateOf("") }
    var secretWordMessage by remember { mutableStateOf<String?>(null) }
    var secretWordSaved by remember { mutableStateOf(false) }
    var hasSecretWord by remember { mutableStateOf(false) }

    // Modo tranquilo: ratos de silencio que fija la familia en Ajustes.
    val quietConfig by PreferencesManager.quietConfig(context)
        .collectAsStateWithLifecycle(initialValue = PreferencesManager.QuietConfig())
    var soundPermission by remember { mutableStateOf(QuietHoursManager.canChangeSound(context)) }
    var quietLabel by remember { mutableStateOf("") }
    var quietStartHour by remember { mutableStateOf("11") }
    var quietStartMinute by remember { mutableStateOf("0") }
    var quietEndHour by remember { mutableStateOf("12") }
    var quietEndMinute by remember { mutableStateOf("30") }
    var quietMessage by remember { mutableStateOf<String?>(null) }
    var quietMessageIsError by remember { mutableStateOf(false) }
    val quietDays = remember { mutableStateListOf(true, true, true, true, true, true, true) }
    var clockTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            clockTick += 1
        }
    }
    val quietNowWindow = remember(quietConfig, clockTick) {
        if (!quietConfig.enabled) {
            null
        } else {
            val now = LocalDateTime.now()
            QuietSchedule.activeWindow(
                quietConfig.windows,
                QuietSchedule.dayIndexOf(now.toLocalDate()),
                now.hour * 60 + now.minute,
            )
        }
    }

    // Filtro de llamadas de desconocidos: agenda de casa + numeros permitidos + 112.
    val callGuardConfig by PreferencesManager.callGuardConfig(context)
        .collectAsStateWithLifecycle(initialValue = PreferencesManager.CallGuardConfig())
    val blockedCall by PreferencesManager.lastBlockedCall(context)
        .collectAsStateWithLifecycle(initialValue = null)
    var callRoleHeld by remember { mutableStateOf(CallGuardCenter.hasRole(context)) }
    var allowedNumberInput by remember { mutableStateOf("") }
    var callGuardMessage by remember { mutableStateOf<String?>(null) }

    val soundPolicyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        soundPermission = QuietHoursManager.canChangeSound(context)
        scope.launch { QuietHoursManager.sync(context) }
    }
    val callRoleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        callRoleHeld = CallGuardCenter.hasRole(context)
    }

    LaunchedEffect(Unit) {
        hasSecretWord = CaregiverPinManager.status(context).hasSecretWord
    }

    val requestSmsPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }
    val requestCallPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }
    val requestNotificationsPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { }

    val smsGranted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.SEND_SMS
    ) == PackageManager.PERMISSION_GRANTED

    // Sin permiso de llamada el movil solo puede abrir el marcador con el 112 escrito: en una
    // emergencia el mayor tendria que pulsar LLAMAR el mismo. Con el permiso, marca solo.
    val callGranted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.CALL_PHONE
    ) == PackageManager.PERMISSION_GRANTED

    val notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }

    val caregiverTabs = listOf("Hoy", "Ajustes", "Avisos", "Familia", "Compra")
    var selectedTab by remember { mutableIntStateOf(initialTab.coerceIn(0, caregiverTabs.lastIndex)) }

    val pendingShoppingCount = shopping.count { !it.bought }

    // Quien recibiria el SMS si el mayor pide ayuda ahora mismo. Sin nadie marcado, la app no
    // puede avisar a la familia aunque tenga el permiso: el panel tiene que decirlo.
    val emergencyContacts = caregivers.filter { it.notifyFallDetection && it.phone.isNotBlank() }
    val emergencyReady = emergencyContacts.isNotEmpty() && smsGranted
    val secureReadinessScore =
        listOf(smsGranted, notificationsGranted, callGranted, emergencyReady).count { it } / 4f

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Panel de cuidador", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Toca una pestana para ver cada bloque",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                    )
                }
                SeniorTabPill(
                    label = "Salir",
                    selected = false,
                    onClick = { (context as? Activity)?.finish() }
                )
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                caregiverTabs.forEachIndexed { index, title ->
                    SeniorTabPill(
                        label = title,
                        selected = selectedTab == index,
                        onClick = { selectedTab = index }
                    )
                }
            }
        }

        if (selectedTab == 0) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatsCard(
                    title = "Recordatorios",
                    value = reminders.size.toString(),
                    subtitle = "Activos",
                    color = Color(0xFF355C7D),
                    modifier = Modifier.weight(1f)
                )
                StatsCard(
                    title = "Cuidadores",
                    value = caregivers.size.toString(),
                    subtitle = "Configurados",
                    color = Color(0xFF2A9D8F),
                    modifier = Modifier.weight(1f)
                )
                StatsCard(
                    title = "Compra",
                    value = pendingShoppingCount.toString(),
                    subtitle = "Pendientes",
                    color = Color(0xFFE76F51),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1F3B57))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Estado de proteccion",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    LinearProgressIndicator(
                        progress = { secureReadinessScore },
                        modifier = Modifier.fillMaxWidth(),
                        color = Color(0xFF7BD389),
                        trackColor = Color(0xFF2F5D8A)
                    )
                    Text(
                        if (secureReadinessScore >= 1f) "Sistema preparado para alertas" else "Faltan permisos o familia para alertas completas",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        if (emergencyContacts.isEmpty()) {
                            "Emergencias: nadie marcado. Marca al menos un contacto en Familia."
                        } else {
                            "Emergencias: aviso por SMS a " +
                                emergencyContacts.joinToString(", ") { it.name } + "."
                        },
                        color = Color(0xFFCFE3F5),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        }

        if (selectedTab == 1) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFEAF4FF))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("Vista")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SeniorActionButton(
                            text = if (guidedMode) "Modo guiado activo" else "Activar modo guiado",
                            onClick = { guidedMode = true },
                            modifier = Modifier.weight(1f)
                        )
                        SeniorActionButton(
                            text = if (!guidedMode) "Modo completo activo" else "Modo completo",
                            onClick = { guidedMode = false },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text(
                        text = if (guidedMode) {
                            "Modo guiado: menos opciones y botones grandes. Ideal para uso rapido."
                        } else {
                            "Modo completo: muestra todos los bloques de configuracion."
                        },
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF1F8E9))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("Acciones rapidas")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SeniorActionButton(
                            text = "Plantilla medicacion",
                            onClick = {
                                reminderType = ReminderType.MEDICATION
                                reminderText = "Tomar la medicacion ahora"
                                requiresConfirmation = true
                                reminderHour = "9"
                                reminderMinute = "0"
                                (0..6).forEach { selectedDays[it] = true }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        SeniorActionButton(
                            text = "Plantilla comida",
                            onClick = {
                                reminderType = ReminderType.MEAL
                                reminderText = "Es hora de comer"
                                requiresConfirmation = true
                                reminderHour = "14"
                                reminderMinute = "0"
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SeniorActionButton(
                            text = "Plantilla cita medica",
                            onClick = {
                                reminderType = ReminderType.APPOINTMENT
                                reminderText = "Tienes cita medica hoy"
                                requiresConfirmation = true
                                reminderHour = "12"
                                reminderMinute = "0"
                            },
                            modifier = Modifier.weight(1f)
                        )
                        SeniorActionButton(
                            text = "Plantilla orientacion",
                            onClick = {
                                reminderType = ReminderType.REORIENTATION
                                reminderText = "Reorientacion diaria"
                                requiresConfirmation = false
                                reminderHour = "10"
                                reminderMinute = "0"
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFE3F2FD))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("El tiempo y las noticias")
                    Text(
                        text = configuredPlace?.let {
                            "Ahora se usa ${it.name}. Así el tiempo no cambia si el móvil se queda sin GPS."
                        } ?: "Ahora se usa la ubicación del móvil.",
                        fontSize = 14.sp
                    )
                    OutlinedTextField(
                        value = cityQuery,
                        onValueChange = {
                            cityQuery = it.take(40)
                            cityMessage = null
                        },
                        label = { Text("Ciudad (por ejemplo, Cuenca)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    cityMessage?.let { message ->
                        Text(message, fontSize = 14.sp, color = Color(0xFF1F3B57))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SeniorActionButton(
                            onClick = {
                                scope.launch {
                                    cityMessage = "Buscando esa ciudad…"
                                    val place = PlaceSearch.find(context, cityQuery)
                                    if (place == null) {
                                        cityMessage = "No encuentro esa ciudad. Escribe el nombre y la provincia."
                                    } else {
                                        PreferencesManager.setWeatherPlace(context, place)
                                        cityQuery = ""
                                        cityMessage = "Guardada: ${place.name}. Ya vale para el tiempo y las noticias."
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Buscar y guardar")
                        }
                        SeniorActionButton(
                            onClick = {
                                scope.launch {
                                    PreferencesManager.clearWeatherPlace(context)
                                    cityQuery = ""
                                    cityMessage = "Se usará la ubicación del móvil (hace falta GPS)."
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Usar mi GPS")
                        }
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF4E5))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("Permisos importantes")
                    Text("SMS: ${if (smsGranted) "Concedido" else "Pendiente"}")
                    SeniorActionButton(onClick = {
                        if (!smsGranted) {
                            requestSmsPermission.launch(Manifest.permission.SEND_SMS)
                        }
                    }) {
                        Text(if (smsGranted) "SMS listo" else "Conceder SMS")
                    }

                    Text("Llamadas: ${if (callGranted) "Concedido" else "Pendiente"}")
                    if (!callGranted) {
                        Text(
                            "Sin este permiso la emergencia abre el marcador con el 112 escrito: " +
                                "el mayor tiene que pulsar LLAMAR.",
                            fontSize = 14.sp
                        )
                    }
                    SeniorActionButton(onClick = {
                        if (!callGranted) {
                            requestCallPermission.launch(Manifest.permission.CALL_PHONE)
                        }
                    }) {
                        Text(if (callGranted) "Llamadas listas" else "Conceder llamadas")
                    }

                    Text("Notificaciones: ${if (notificationsGranted) "Concedido" else "Pendiente"}")
                    SeniorActionButton(onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsGranted) {
                            requestNotificationsPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }) {
                        Text(if (notificationsGranted) "Notificaciones listas" else "Conceder notificaciones")
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFEDE7F6))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("Modo tranquilo")
                    Text(
                        "Elige los ratos en que el móvil no debe sonar: la misa, el médico, la siesta. " +
                            "Durante ese rato no suena ni habla. Las llamadas que hagas tú y el 112 funcionan igual.",
                        fontSize = 14.sp
                    )
                    Text(
                        text = when {
                            quietNowWindow != null ->
                                "Ahora: EN SILENCIO hasta las ${QuietSchedule.clock(quietNowWindow.endMinute)} " +
                                    "(${quietNowWindow.label})"
                            quietConfig.enabled && quietConfig.windows.isNotEmpty() ->
                                "Ahora: el móvil suena normal."
                            else -> "Modo tranquilo apagado."
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = if (quietNowWindow != null) Color(0xFF4A148C) else Color(0xFF1F2937)
                    )
                    if (!soundPermission) {
                        Text(
                            "Falta el permiso de sonido: sin él el móvil no puede quedarse en silencio.",
                            fontSize = 14.sp,
                            color = Color(0xFFB00020)
                        )
                        SeniorActionButton(onClick = {
                            soundPolicyLauncher.launch(QuietHoursManager.policyAccessIntent())
                        }) {
                            Text("Dar permiso de sonido")
                        }
                    }
                    SeniorActionButton(onClick = {
                        scope.launch {
                            PreferencesManager.setQuietEnabled(context, !quietConfig.enabled)
                            QuietHoursManager.sync(context)
                        }
                    }) {
                        Text(if (quietConfig.enabled) "Desactivar modo tranquilo" else "Activar modo tranquilo")
                    }

                    quietConfig.windows.forEach { window ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                QuietSchedule.describe(window),
                                modifier = Modifier.weight(1f),
                                fontSize = 14.sp
                            )
                            SeniorActionButton(onClick = {
                                scope.launch {
                                    PreferencesManager.setQuietWindows(context, quietConfig.windows - window)
                                    QuietHoursManager.sync(context)
                                }
                                quietMessage = "Quitado: ${window.label}"
                                quietMessageIsError = false
                            }) {
                                Text("Quitar")
                            }
                        }
                    }
                    HorizontalDivider()
                    Text("Añadir un rato de silencio", fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = quietLabel,
                        onValueChange = {
                            quietLabel = it.take(QuietSchedule.MAX_LABEL_LENGTH)
                            quietMessage = null
                        },
                        label = { Text("Nombre (Misa, Médico...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        QuietNumberField(quietStartHour, { quietStartHour = it }, "Hora")
                        Text(":")
                        QuietNumberField(quietStartMinute, { quietStartMinute = it }, "Min")
                        Text("a", fontSize = 18.sp, modifier = Modifier.padding(horizontal = 6.dp))
                        QuietNumberField(quietEndHour, { quietEndHour = it }, "Hora")
                        Text(":")
                        QuietNumberField(quietEndMinute, { quietEndMinute = it }, "Min")
                    }
                    Text("Días en que empieza", fontSize = 14.sp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        QuietSchedule.SHORT_DAY_NAMES.forEachIndexed { index, dayLabel ->
                            DayToggle(dayLabel, quietDays, index)
                        }
                    }
                    quietMessage?.let { text ->
                        Text(
                            text,
                            fontSize = 14.sp,
                            color = if (quietMessageIsError) Color(0xFFB00020) else Color(0xFF2E7D32)
                        )
                    }
                    SeniorActionButton(onClick = {
                        val window = QuietWindow(
                            label = quietLabel,
                            startMinute = (quietStartHour.toIntOrNull() ?: -1) * 60 +
                                (quietStartMinute.toIntOrNull() ?: -1),
                            endMinute = (quietEndHour.toIntOrNull() ?: -1) * 60 +
                                (quietEndMinute.toIntOrNull() ?: -1),
                            days = quietDays.joinToString(separator = "") { if (it) "1" else "0" },
                        )
                        when {
                            QuietSchedule.problem(window) != null -> {
                                quietMessage = QuietSchedule.problem(window)
                                quietMessageIsError = true
                            }
                            quietConfig.windows.size >= 6 -> {
                                quietMessage = "Ya hay seis ratos. Quita uno para añadir otro."
                                quietMessageIsError = true
                            }
                            else -> scope.launch {
                                PreferencesManager.setQuietWindows(context, quietConfig.windows + window)
                                PreferencesManager.setQuietEnabled(context, true)
                                QuietHoursManager.sync(context)
                                quietLabel = ""
                                quietMessage = "Guardado: ${QuietSchedule.describe(window)}"
                                quietMessageIsError = false
                            }
                        }
                    }) {
                        Text("Añadir silencio")
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF5F0FF))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("Cambiar PIN")
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = {
                            newPin = it.filter { c -> c.isDigit() }.take(8)
                            newPinMessage = null
                            newPinSaved = false
                        },
                        label = { Text("Nuevo PIN (4-8 numeros)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    newPinMessage?.let { text ->
                        Text(text, color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
                    }
                    if (newPinSaved) {
                        Text("PIN guardado. Usalo la proxima vez que entres.", color = Color(0xFF2E7D32), fontSize = 14.sp)
                    }
                    SeniorActionButton(onClick = {
                        scope.launch {
                            when (val result = CaregiverPinManager.create(context, newPin)) {
                                is CaregiverPinManager.Result.Ok -> {
                                    newPin = ""
                                    newPinSaved = true
                                }
                                is CaregiverPinManager.Result.Weak -> newPinMessage = result.message
                                else -> newPinMessage = "No se pudo guardar el PIN."
                            }
                        }
                    }) {
                        Text("Guardar PIN")
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFF5F0FF))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("Palabra secreta")
                    Text(
                        if (hasSecretWord) {
                            "Ya hay una palabra guardada. Puedes cambiarla o borrarla."
                        } else {
                            "Si algun dia no recuerdas el PIN, podras entrar escribiendo esta palabra. " +
                                "Solo la debe saber la familia."
                        },
                        fontSize = 14.sp
                    )
                    OutlinedTextField(
                        value = secretWord,
                        onValueChange = {
                            secretWord = it.take(24)
                            secretWordMessage = null
                            secretWordSaved = false
                        },
                        label = { Text("Palabra secreta (4-24 letras)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    secretWordMessage?.let { text ->
                        Text(text, color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
                    }
                    if (secretWordSaved) {
                        Text(
                            "Palabra guardada. Ya vale en la puerta del panel.",
                            color = Color(0xFF2E7D32),
                            fontSize = 14.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SeniorActionButton(
                            onClick = {
                                scope.launch {
                                    when (val result = CaregiverPinManager.setSecretWord(context, secretWord)) {
                                        is CaregiverPinManager.Result.Ok -> {
                                            secretWord = ""
                                            secretWordMessage = null
                                            secretWordSaved = true
                                            hasSecretWord = true
                                        }
                                        is CaregiverPinManager.Result.Weak -> secretWordMessage = result.message
                                        else -> secretWordMessage = "No se pudo guardar la palabra."
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Guardar palabra")
                        }
                        if (hasSecretWord) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        CaregiverPinManager.clearSecretWord(context)
                                        secretWord = ""
                                        secretWordMessage = null
                                        secretWordSaved = false
                                        hasSecretWord = false
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(58.dp)
                            ) {
                                Text("Borrar palabra")
                            }
                        }
                    }
                }
            }
        }

        }

        if (selectedTab == 2) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle(if (editingReminderId == null) "Nuevo recordatorio" else "Editar recordatorio")
                    OutlinedTextField(
                        value = reminderText,
                        onValueChange = { reminderText = it },
                        label = { Text("Texto del recordatorio") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = reminderHour,
                            onValueChange = { reminderHour = it.filter { ch -> ch.isDigit() }.take(2) },
                            label = { Text("Hora") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = reminderMinute,
                            onValueChange = { reminderMinute = it.filter { ch -> ch.isDigit() }.take(2) },
                            label = { Text("Min") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }

                    Text("Tipo")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReminderTypeButton(reminderType, ReminderType.MEDICATION, "Medicación") {
                            reminderType = it
                        }
                        ReminderTypeButton(reminderType, ReminderType.MEAL, "Comida") {
                            reminderType = it
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReminderTypeButton(reminderType, ReminderType.APPOINTMENT, "Cita") {
                            reminderType = it
                        }
                        ReminderTypeButton(reminderType, ReminderType.HYGIENE, "Higiene") {
                            reminderType = it
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReminderTypeButton(reminderType, ReminderType.REORIENTATION, "Orientación") {
                            reminderType = it
                        }
                        ReminderTypeButton(reminderType, ReminderType.SAFETY, "Seguridad") {
                            reminderType = it
                        }
                    }

                    Text("Dias activos")
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        DayToggle("L", selectedDays, 0)
                        DayToggle("M", selectedDays, 1)
                        DayToggle("X", selectedDays, 2)
                        DayToggle("J", selectedDays, 3)
                        DayToggle("V", selectedDays, 4)
                        DayToggle("S", selectedDays, 5)
                        DayToggle("D", selectedDays, 6)
                    }

                    Text("¿Solo un día? (para citas)")
                    OutlinedTextField(
                        value = reminderDate,
                        onValueChange = {
                            reminderDate = it.filter { ch -> ch.isDigit() || ch == '-' }.take(10)
                            reminderDateError = null
                        },
                        label = { Text("Fecha AAAA-MM-DD (vacío = se repite)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SeniorActionButton(
                            onClick = {
                                reminderDate = LocalDate.now().toString()
                                reminderDateError = null
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Hoy")
                        }
                        SeniorActionButton(
                            onClick = {
                                reminderDate = LocalDate.now().plusDays(1).toString()
                                reminderDateError = null
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Mañana")
                        }
                        SeniorActionButton(
                            onClick = {
                                reminderDate = ""
                                reminderDateError = null
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Quitar")
                        }
                    }
                    reminderDateError?.let { message ->
                        Text(message, color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = requiresConfirmation,
                            onCheckedChange = { requiresConfirmation = it }
                        )
                        Text("Requiere confirmacion")
                    }

                    SeniorActionButton(onClick = {
                        val days = selectedDays.joinToString(separator = "") { if (it) "1" else "0" }
                        val oneOff = reminderDate.trim().takeIf { it.isNotEmpty() }
                        val parsedDate = oneOff?.let { raw ->
                            runCatching { LocalDate.parse(raw) }.getOrNull()
                        }
                        if (oneOff != null && parsedDate == null) {
                            reminderDateError = "La fecha tiene que ser como 2026-03-12."
                            return@SeniorActionButton
                        }

                        val editId = editingReminderId
                        if (editId == null) {
                            vm.addReminder(
                                content = reminderText,
                                type = reminderType,
                                hour = reminderHour.toIntOrNull() ?: 9,
                                minute = reminderMinute.toIntOrNull() ?: 0,
                                daysOfWeek = days,
                                requiresConfirmation = requiresConfirmation,
                                onDate = parsedDate?.toString(),
                            )
                        } else {
                            vm.updateReminder(
                                id = editId,
                                content = reminderText,
                                type = reminderType,
                                hour = reminderHour.toIntOrNull() ?: 9,
                                minute = reminderMinute.toIntOrNull() ?: 0,
                                daysOfWeek = days,
                                requiresConfirmation = requiresConfirmation,
                                previousMissedCount = editingPreviousMissedCount,
                                onDate = parsedDate?.toString(),
                            )
                        }

                        reminderText = ""
                        reminderHour = "9"
                        reminderMinute = "0"
                        reminderType = ReminderType.MEDICATION
                        requiresConfirmation = true
                        reminderDate = ""
                        reminderDateError = null
                        (0..6).forEach { selectedDays[it] = true }
                        editingReminderId = null
                        editingPreviousMissedCount = 0
                    }) {
                        Text(if (editingReminderId == null) "Anadir recordatorio" else "Guardar cambios")
                    }

                    if (editingReminderId != null) {
                        SeniorActionButton(onClick = {
                            reminderText = ""
                            reminderHour = "9"
                            reminderMinute = "0"
                            reminderType = ReminderType.MEDICATION
                            requiresConfirmation = true
                            reminderDate = ""
                            reminderDateError = null
                            (0..6).forEach { selectedDays[it] = true }
                            editingReminderId = null
                            editingPreviousMissedCount = 0
                        }) {
                            Text("Cancelar edicion")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Recordatorios activos")
                    reminders.forEach { reminder ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${reminder.hour.toString().padStart(2, '0')}:${reminder.minute.toString().padStart(2, '0')} - " +
                                    reminder.content +
                                    (reminder.onDate?.let { date -> "  (solo $date)" } ?: ""),
                                modifier = Modifier.weight(1f),
                                fontSize = if (guidedMode) 20.sp else 16.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SeniorActionButton(onClick = {
                                    editingReminderId = reminder.id
                                    editingPreviousMissedCount = reminder.missedCount
                                    reminderText = reminder.content
                                    reminderHour = reminder.hour.toString()
                                    reminderMinute = reminder.minute.toString()
                                    reminderType = reminder.type
                                    requiresConfirmation = reminder.requiresConfirmation
                                    reminderDate = reminder.onDate.orEmpty()
                                    reminderDateError = null
                                    reminder.daysOfWeek.forEachIndexed { index, c ->
                                        if (index in 0..6) selectedDays[index] = c == '1'
                                    }
                                }) {
                                    Text("Editar")
                                }
                                SeniorActionButton(onClick = { vm.deleteReminder(reminder.id) }) { Text("Eliminar") }
                            }
                        }
                    }
                }
            }
        }

        }

        if (selectedTab == 3) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFE3F2FD))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("Contactos cuidadores")
                    OutlinedTextField(
                        value = caregiverName,
                        onValueChange = { caregiverName = it },
                        label = { Text("Nombre") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = caregiverPhone,
                        onValueChange = { caregiverPhone = it },
                        label = { Text("Telefono") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("¿Quién es? (así lo verá en LLAMAR)")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ContactDirectory.RELATIONS.forEach { relation ->
                            SeniorActionButton(
                                text = if (relation == caregiverRelation) "✓ $relation" else relation,
                                onClick = { caregiverRelation = relation },
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = caregiverPrimary,
                            onCheckedChange = { caregiverPrimary = it }
                        )
                        Text("Principal")
                    }
                    SeniorActionButton(onClick = {
                        vm.addCaregiver(caregiverName, caregiverPhone, caregiverRelation, caregiverPrimary)
                        caregiverName = ""
                        caregiverPhone = ""
                        caregiverPrimary = false
                        caregiverRelation = ContactDirectory.RELATIONS.first()
                    }) {
                        Text("Anadir cuidador")
                    }

                    caregivers.forEach { caregiver ->
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${ContactDirectory.canonicalRelation(caregiver.relation)}: ${caregiver.name}" +
                                            (if (caregiver.isPrimary) "  [Principal]" else ""),
                                        fontSize = if (guidedMode) 20.sp else 16.sp
                                    )
                                    Text(caregiver.phone, fontSize = 14.sp)
                                }
                                SeniorActionButton(onClick = { vm.deleteCaregiver(caregiver.id) }) {
                                    Text("Borrar")
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = caregiver.notifyFallDetection,
                                    onCheckedChange = { notify ->
                                        vm.setCaregiverNotifyFall(caregiver.id, notify)
                                    }
                                )
                                Text("Avisar en emergencias (SMS)", fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle("Llamadas de desconocidos")
                    if (!CallGuardCenter.isSupported()) {
                        Text(
                            "Este móvil es anterior a Android 10 y no puede filtrar llamadas. " +
                                "Todo lo demás funciona igual.",
                            fontSize = 14.sp
                        )
                    } else {
                        Text(
                            "Los teléfonos de esta pestaña y el 112 siempre pasan. Un número que nadie " +
                                "conoce no hace sonar el móvil.",
                            fontSize = 14.sp
                        )
                        Text(
                            if (callRoleHeld) {
                                "Permiso de filtrado: concedido"
                            } else {
                                "Permiso de filtrado: pendiente"
                            },
                            fontWeight = FontWeight.Bold,
                            color = if (callRoleHeld) Color(0xFF2E7D32) else Color(0xFFB00020)
                        )
                        if (!callRoleHeld) {
                            SeniorActionButton(onClick = {
                                CallGuardCenter.roleRequestIntent(context)?.let { intent ->
                                    callRoleLauncher.launch(intent)
                                }
                            }) {
                                Text("Dar permiso de filtrado")
                            }
                        }
                        SeniorActionButton(onClick = {
                            scope.launch {
                                PreferencesManager.setCallGuardEnabled(context, !callGuardConfig.enabled)
                            }
                            callGuardMessage = if (callGuardConfig.enabled) "Filtro apagado." else "Filtro activado."
                        }) {
                            Text(if (callGuardConfig.enabled) "Filtro activado" else "Activar filtro")
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = callGuardConfig.blockHidden,
                                onCheckedChange = { checked ->
                                    scope.launch { PreferencesManager.setCallGuardBlockHidden(context, checked) }
                                }
                            )
                            Text("Bloquear también los números ocultos")
                        }
                        OutlinedTextField(
                            value = allowedNumberInput,
                            onValueChange = {
                                allowedNumberInput = it.take(20)
                                callGuardMessage = null
                            },
                            label = { Text("Otro número permitido") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        SeniorActionButton(onClick = {
                            val clean = CallGuard.normalizeNumber(allowedNumberInput)
                            if (clean == null) {
                                callGuardMessage = "Escribe un número de teléfono."
                            } else scope.launch {
                                val added = PreferencesManager.addCallGuardNumber(context, clean)
                                callGuardMessage = if (added) {
                                    "Permitido: ${CallGuard.prettyNumber(clean)}"
                                } else {
                                    "Ese número ya estaba en la lista."
                                }
                                allowedNumberInput = ""
                            }
                        }) {
                            Text("Permitir este número")
                        }
                        callGuardMessage?.let { text ->
                            Text(text, fontSize = 14.sp)
                        }
                        callGuardConfig.allowedNumbers.sorted().forEach { number ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(CallGuard.prettyNumber(number), modifier = Modifier.weight(1f))
                                SeniorActionButton(onClick = {
                                    scope.launch { PreferencesManager.removeCallGuardNumber(context, number) }
                                }) {
                                    Text("Quitar")
                                }
                            }
                        }
                        blockedCall?.let { last ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Última bloqueada: ${last.number}${blockedMoment(last.at)}",
                                    modifier = Modifier.weight(1f),
                                    fontSize = 14.sp
                                )
                                SeniorActionButton(onClick = {
                                    scope.launch { PreferencesManager.clearBlockedCall(context) }
                                }) {
                                    Text("Borrar")
                                }
                            }
                        }
                        Text(
                            "Si llaman y no está en la lista, el móvil no suena ni avisa. " +
                                "La llamada sí queda en el registro del teléfono.",
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        }

        if (selectedTab == 4) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3E0))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("Lista de compra")
                    OutlinedTextField(
                        value = shoppingName,
                        onValueChange = { shoppingName = it },
                        label = { Text("Producto") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = shoppingQty,
                        onValueChange = { shoppingQty = it },
                        label = { Text("Cantidad") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    SeniorActionButton(onClick = {
                        vm.addShoppingItem(shoppingName, shoppingQty)
                        shoppingName = ""
                        shoppingQty = ""
                    }) {
                        Text("Anadir producto")
                    }

                    shopping.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${if (item.bought) "[Comprado] " else ""}${item.name} ${item.quantity ?: ""}")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SeniorActionButton(onClick = { vm.setBought(item.id, !item.bought) }) {
                                    Text(if (item.bought) "Pendiente" else "Comprado")
                                }
                                SeniorActionButton(onClick = { vm.removeShoppingItem(item.id) }) {
                                    Text("Borrar")
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF1F2937)
    )
}

@Composable
private fun StatsCard(
    title: String,
    value: String,
    subtitle: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = color)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(title, color = Color.White, fontSize = 12.sp)
            Text(value, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
            Text(subtitle, color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp)
        }
    }
}

@Composable
private fun SeniorActionButton(
    text: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (() -> Unit)? = null,
) {
    Button(
        onClick = onClick,
        modifier = modifier
            .height(58.dp)
    ) {
        if (content != null) {
            content()
        } else {
            Text(
                text = text.orEmpty(),
                fontSize = 18.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun DayToggle(label: String, selectedDays: MutableList<Boolean>, index: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
            checked = selectedDays[index],
            onCheckedChange = { checked -> selectedDays[index] = checked }
        )
        Text(label)
    }
}

/** Campo corto (HH o MM) del formulario de silencio: solo digitos, dos como maximo. */
@Composable
private fun QuietNumberField(value: String, onValueChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value,
        onValueChange = { raw -> onValueChange(raw.filter { it.isDigit() }.take(2)) },
        label = { Text(label, fontSize = 12.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.width(84.dp),
    )
}

/** " · 11 dic, 15:30" para la ultima llamada bloqueada; vacio si no hay fecha. */
private fun blockedMoment(at: Long): String {
    if (at <= 0L) return ""
    val formatter = SimpleDateFormat("d MMM, HH:mm", Locale("es", "ES"))
    return " · ${formatter.format(Date(at))}"
}

/** Boton de tipo de aviso con marca cuando es el elegido (medicina, comida, cita...). */
@Composable
private fun RowScope.ReminderTypeButton(
    selected: ReminderType,
    type: ReminderType,
    label: String,
    onClick: (ReminderType) -> Unit,
) {
    SeniorActionButton(
        text = if (selected == type) "✓ $label" else label,
        onClick = { onClick(type) },
        modifier = Modifier.weight(1f),
    )
}
