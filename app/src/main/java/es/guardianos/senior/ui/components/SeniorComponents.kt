package es.guardianos.senior.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import es.guardianos.senior.ui.theme.SeniorPalette
import es.guardianos.senior.ui.theme.SeniorShape
import es.guardianos.senior.ui.theme.seniorGradient

/**
 * Acceso grande con icono, etiqueta y una linea de apoyo ("Llamar - Maria"). Mantiene el press guard
 * de [SeniorTapSurface] para que un roce no dispare nada.
 */
@Composable
fun SeniorTile(
    @DrawableRes iconRes: Int,
    label: String,
    modifier: Modifier = Modifier,
    caption: String? = null,
    topColor: Color = MaterialTheme.colorScheme.primary,
    bottomColor: Color = MaterialTheme.colorScheme.primary,
    minPressMs: Long = SENIOR_MIN_PRESS_MS,
    onClick: () -> Unit,
) {
    SeniorTapSurface(
        contentDescription = if (caption.isNullOrBlank()) label else "$label $caption",
        color = topColor,
        brush = seniorGradient(topColor, bottomColor),
        elevation = 4.dp,
        borderColor = Color.White.copy(alpha = 0.18f),
        modifier = modifier,
        minPressMs = minPressMs,
        onClick = onClick,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(42.dp),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!caption.isNullOrBlank()) {
                Text(
                    text = caption,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.92f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Boton compacto de una linea (PREGUNTAR / MÁS COSAS). Mantiene el mismo press guard y el mismo
 * aspecto que [SeniorTile], pero cabe en 68 dp para no comerle sitio a la emergencia.
 */
@Composable
fun SeniorPillButton(
    label: String,
    modifier: Modifier = Modifier,
    topColor: Color = MaterialTheme.colorScheme.primary,
    bottomColor: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
) {
    SeniorTapSurface(
        contentDescription = label,
        color = topColor,
        brush = seniorGradient(topColor, bottomColor),
        elevation = 3.dp,
        borderColor = Color.White.copy(alpha = 0.18f),
        modifier = modifier,
        onClick = onClick,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
    }
}

/** Cabecera de seccion del panel de la familia: titulo grande y texto de ayuda. */
@Composable
fun SeniorSectionCard(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = SeniorShape.Card,
        color = containerColor,
        tonalElevation = 0.dp,
        shadowElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            content()
        }
    }
}

/** Fila de dato con etiqueta a la izquierda y valor destacado a la derecha. */
@Composable
fun SeniorInfoRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
        )
    }
}

/**
 * Pestana en forma de pastilla. Se usa en lugar de TabRow porque admite texto grande (20 sp) y
 * desplazamiento horizontal sin cortar etiquetas.
 */
@Composable
fun SeniorTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val background = if (selected) SeniorPalette.TextPrimary else SeniorPalette.Surface
    val contentColor = if (selected) Color.White else SeniorPalette.TextPrimary
    Box(
        modifier = modifier
            .height(52.dp)
            .clip(SeniorShape.Chip)
            .background(background)
            .border(1.dp, if (selected) background else SeniorPalette.Border, SeniorShape.Chip)
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Tab
                this.selected = selected
            }
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
            maxLines = 1,
        )
    }
}

/** Boton de volver, siempre visible: el mayor no deberia depender del gesto del sistema. */
@Composable
fun SeniorBackButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .height(56.dp)
            .clip(SeniorShape.Chip)
            .background(SeniorPalette.Surface)
            .border(1.dp, SeniorPalette.Border, SeniorShape.Chip)
            .clickable(onClick = onClick)
            .semantics { role = Role.Button }
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "← VOLVER",
            style = MaterialTheme.typography.labelLarge,
            color = SeniorPalette.TextPrimary,
        )
    }
}
