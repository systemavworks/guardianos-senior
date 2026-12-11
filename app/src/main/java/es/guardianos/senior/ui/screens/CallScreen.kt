package es.guardianos.senior.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import es.guardianos.senior.R
import es.guardianos.senior.core.contacts.ContactDirectory
import es.guardianos.senior.core.contacts.DirectoryContact
import es.guardianos.senior.data.CaregiverViewModel
import es.guardianos.senior.ui.components.SeniorScreenScaffold
import es.guardianos.senior.ui.components.SeniorTile
import es.guardianos.senior.ui.components.dialPhone
import es.guardianos.senior.ui.components.speakToSenior
import es.guardianos.senior.ui.theme.SeniorPalette

/**
 * LLAMAR: los telefonos de casa, con el papel delante ("HIJA - Lucía") y sin buscar en la agenda.
 *
 * El orden lo decide [ContactDirectory]: primero el principal y luego la familia directa, el
 * cuidador, el medico y el vecino. Abajo, siempre a la vista, el 112 y el marcador libre.
 */
@Composable
fun CallScreen(
    context: Context,
    onClose: () -> Unit,
    viewModel: CaregiverViewModel = viewModel(),
) {
    val caregivers by viewModel.caregivers.collectAsStateWithLifecycle()
    val contacts = remember(caregivers) {
        ContactDirectory.arrange(
            caregivers.map { caregiver ->
                DirectoryContact(
                    id = caregiver.id,
                    name = caregiver.name,
                    phone = caregiver.phone,
                    relation = caregiver.relation,
                    isPrimary = caregiver.isPrimary,
                )
            }
        )
    }
    val scope = rememberCoroutineScope()

    SeniorScreenScaffold(
        title = "LLAMAR",
        subtitle = "hija, médico, vecino…",
        onBack = onClose,
    ) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (contacts.isEmpty()) {
                item {
                    InfoCard(
                        title = "Todavía no hay teléfonos",
                        body = "La familia puede añadirlos en el panel: LLAMAR, Familia. " +
                            "Mientras tanto, abajo tienes el 112 y el marcador.",
                    )
                }
            } else {
                item {
                    SeniorTile(
                        iconRes = R.drawable.ic_radio,
                        label = "OÍR",
                        caption = "quién está en la lista",
                        topColor = SeniorPalette.HelperViolet,
                        bottomColor = SeniorPalette.HelperVioletDeep,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(76.dp),
                        onClick = { speakToSenior(scope, context, contactsSpeech(contacts)) },
                    )
                }
                items(contacts.chunked(2), key = { row -> row.joinToString("|") { it.id } }) { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { contact ->
                            SeniorTile(
                                iconRes = R.drawable.ic_call,
                                label = ContactDirectory.canonicalRelation(contact.relation).uppercase(),
                                caption = contact.name,
                                topColor = SeniorPalette.CallGreen,
                                bottomColor = SeniorPalette.CallGreenDeep,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(112.dp),
                                onClick = { dialPhone(context, contact.phone) },
                            )
                        }
                        // Fila impar: hueco del mismo ancho para que la tarjeta no se estire.
                        if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SeniorTile(
                iconRes = R.drawable.ic_emergency,
                label = "112",
                caption = "urgencias",
                topColor = SeniorPalette.DangerRed,
                bottomColor = SeniorPalette.DangerRedDeep,
                modifier = Modifier
                    .weight(1f)
                    .height(98.dp),
                onClick = { dialPhone(context, "112") },
            )
            SeniorTile(
                iconRes = R.drawable.ic_call,
                label = "OTRO NÚMERO",
                caption = "marcador libre",
                topColor = SeniorPalette.TextSecondary,
                bottomColor = SeniorPalette.TextPrimary,
                modifier = Modifier
                    .weight(1f)
                    .height(98.dp),
                onClick = { dialPhone(context, null) },
            )
        }
    }
}

/**
 * Lo que se dice al pulsar OÍR: papel y nombre, sin siglas raras. Se corta a cuatro contactos para
 * que la frase no se haga eterna.
 */
internal fun contactsSpeech(contacts: List<DirectoryContact>): String {
    if (contacts.isEmpty()) {
        return "Todavía no hay teléfonos guardados. La familia puede añadirlos en el panel."
    }
    val names = contacts.take(4).joinToString(", ") { contact ->
        "${ContactDirectory.canonicalRelation(contact.relation)}: ${contact.name}"
    }
    val rest = contacts.size - 4
    return if (rest > 0) {
        "Puedes llamar a $names y a $rest más. Toca la tarjeta y se abre el marcador."
    } else {
        "Puedes llamar a $names. Toca la tarjeta y se abre el marcador."
    }
}
