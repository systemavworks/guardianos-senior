package es.guardianos.senior.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import es.guardianos.senior.R
import es.guardianos.senior.data.CaregiverPinManager
import es.guardianos.senior.ui.theme.SeniorPalette
import es.guardianos.senior.ui.theme.SeniorShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch


/**
 * Puerta del panel de mantenimiento. La primera vez pide crear un PIN a la familia; despues
 * comprueba el PIN con bloqueo exponencial (5 min, 10 min, 20 min... hasta 24 h) y muestra cuanto
 * queda de espera. No hay PIN de fabrica: el 1234 de antes ya no abre nada.
 */
@Composable
fun CaregiverPinGate(
    modifier: Modifier = Modifier,
    onUnlocked: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var status by remember { mutableStateOf<CaregiverPinManager.Status?>(null) }
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    /** La familia ha tocado "USAR PALABRA SECRETA": el campo cambia de numeros a letras. */
    var useSecretWord by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        CaregiverPinManager.migrateLegacyPin(context)
        status = CaregiverPinManager.status(context)
    }

    // Mientras el panel esta bloqueado, la cuenta atras se refresca cada segundo.
    LaunchedEffect(status?.locked, status?.remainingMs) {
        if (status?.locked == true) {
            delay(1_000)
            status = CaregiverPinManager.status(context)
        }
    }

    val current = status

    Surface(modifier = modifier.fillMaxSize(), color = SeniorPalette.Background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LockBadge()

            if (current == null) {
                Spacer(modifier = Modifier.height(22.dp))
                CircularProgressIndicator(color = SeniorPalette.CallGreen)
                return@Column
            }

            if (!current.isSet) {
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    "CREAR PIN DE LA FAMILIA",
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "De 4 a 8 numeros, sin secuencias ni numeros repetidos (nada de 1234). " +
                        "Lo usaras para entrar en los ajustes del movil.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(20.dp))
                PinField(
                    value = pin,
                    onValueChange = { pin = it.filter { c -> c.isDigit() }.take(8) },
                    label = "PIN nuevo",
                )
                Spacer(modifier = Modifier.height(12.dp))
                PinField(
                    value = confirmPin,
                    onValueChange = { confirmPin = it.filter { c -> c.isDigit() }.take(8) },
                    label = "Repite el PIN",
                )
                message?.let { text ->
                    Spacer(modifier = Modifier.height(12.dp))
                    ErrorBanner(text)
                }
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(66.dp),
                    enabled = !busy && pin.isNotEmpty() && confirmPin.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SeniorPalette.CallGreen,
                        contentColor = Color.White,
                    ),
                    onClick = {
                        if (pin != confirmPin) {
                            message = "Los dos PIN no son iguales."
                            return@Button
                        }
                        busy = true
                        scope.launch {
                            val result = CaregiverPinManager.create(context, pin)
                            busy = false
                            when (result) {
                                is CaregiverPinManager.Result.Ok -> {
                                    pin = ""
                                    confirmPin = ""
                                    message = null
                                    onUnlocked()
                                }
                                is CaregiverPinManager.Result.Weak -> message = result.message
                                is CaregiverPinManager.Result.Locked -> message = result.message
                                is CaregiverPinManager.Result.Wrong -> message = "No se pudo crear el PIN."
                                is CaregiverPinManager.Result.NotSet -> message = "No se pudo crear el PIN."
                            }
                        }
                    },
                ) {
                    Text(
                        if (busy) "GUARDANDO..." else "CREAR PIN Y ENTRAR",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                return@Column
            }

            Spacer(modifier = Modifier.height(18.dp))
            Text("MODO CUIDADOR", style = MaterialTheme.typography.headlineMedium)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                if (useSecretWord) "Escribe la palabra secreta de la familia" else "Introduce el PIN de la familia",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(22.dp))

            if (current.locked) {
                ErrorBanner(
                    current.message ?: "Demasiados intentos. Espera un poco.",
                    showLockIcon = true,
                )
                return@Column
            }

            if (useSecretWord) {
                PinField(
                    value = pin,
                    onValueChange = { pin = it.take(24) },
                    label = "Palabra secreta",
                    numeric = false,
                )
            } else {
                PinField(
                    value = pin,
                    onValueChange = { pin = it.filter { c -> c.isDigit() }.take(8) },
                    label = "PIN",
                )
            }
            message?.let { text ->
                Spacer(modifier = Modifier.height(12.dp))
                ErrorBanner(text)
            }
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(66.dp),
                enabled = !busy && pin.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SeniorPalette.CallGreen,
                    contentColor = Color.White,
                ),
                onClick = {
                    busy = true
                    scope.launch {
                        val result = if (useSecretWord) {
                            CaregiverPinManager.verifySecretWord(context, pin.trim())
                        } else {
                            CaregiverPinManager.verify(context, pin)
                        }
                        busy = false
                        when (result) {
                            is CaregiverPinManager.Result.Ok -> {
                                pin = ""
                                message = null
                                onUnlocked()
                            }
                            is CaregiverPinManager.Result.Wrong -> {
                                pin = ""
                                message = if (useSecretWord) {
                                    "Palabra incorrecta. Te quedan ${result.failuresLeft} intentos."
                                } else {
                                    "PIN incorrecto. Te quedan ${result.failuresLeft} intentos."
                                }
                            }
                            is CaregiverPinManager.Result.Locked -> {
                                pin = ""
                                message = result.message
                            }
                            is CaregiverPinManager.Result.NotSet -> {
                                message = "No hay PIN guardado. Vuelve a abrir los ajustes."
                            }
                            is CaregiverPinManager.Result.Weak -> message = result.message
                        }
                        status = CaregiverPinManager.status(context)
                    }
                },
            ) {
                Text(
                    if (busy) "COMPROBANDO..." else "ENTRAR",
                    style = MaterialTheme.typography.titleMedium,
                )
            }

            if (current.hasSecretWord) {
                TextButton(
                    onClick = {
                        useSecretWord = !useSecretWord
                        pin = ""
                        message = null
                    },
                ) {
                    Text(
                        if (useSecretWord) "USAR EL PIN" else "USAR PALABRA SECRETA",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun LockBadge() {
    Box(
        modifier = Modifier
            .size(84.dp)
            .background(SeniorPalette.SurfaceWarm, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_lock),
            contentDescription = null,
            tint = SeniorPalette.TextPrimary,
            modifier = Modifier.size(40.dp),
        )
    }
}

@Composable
private fun PinField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    numeric: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, style = MaterialTheme.typography.bodyMedium) },
        textStyle = MaterialTheme.typography.headlineSmall,
        singleLine = true,
        shape = SeniorShape.Field,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (numeric) KeyboardType.NumberPassword else KeyboardType.Text,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ErrorBanner(text: String, showLockIcon: Boolean = false) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = SeniorShape.Field,
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (showLockIcon) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_lock),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(26.dp),
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                textAlign = TextAlign.Start,
            )
        }
    }
}
