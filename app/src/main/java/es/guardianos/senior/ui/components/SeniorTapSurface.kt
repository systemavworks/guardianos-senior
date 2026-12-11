package es.guardianos.senior.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Tiempo minimo (ms) que hay que mantener el dedo para que el toque cuente. Es el "press guard" de
 * AbueloOS: un roce al sacar el movil del bolsillo ya no llama ni abre nada.
 */
const val SENIOR_MIN_PRESS_MS = 90L

/** Esquinas de los botones grandes de la pantalla de inicio. */
val SeniorButtonShape = RoundedCornerShape(22.dp)

/**
 * Boton grande pensado para manos temblorosas o torpes:
 * - el toque solo cuenta si el dedo se mantiene [minPressMs] y se levanta dentro del boton,
 * - vibra al apoyar el dedo (confirmacion sin mirar la pantalla),
 * - se encoge un poco mientras esta pulsado,
 * - expone la accion de accesibilidad (TalkBack) como cualquier boton.
 */
@Composable
fun SeniorTapSurface(
    contentDescription: String,
    color: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    minPressMs: Long = SENIOR_MIN_PRESS_MS,
    brush: Brush? = null,
    elevation: Dp = 0.dp,
    borderColor: Color? = null,
    showHoldProgress: Boolean = false,
    holdProgressColor: Color = Color.White.copy(alpha = 0.55f),
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        label = "senior-tap-scale",
    )
    // Barra que crece mientras se mantiene el dedo: el mayor ve cuanto le falta para que cuente.
    val holdProgress by animateFloatAsState(
        targetValue = if (pressed && showHoldProgress) 1f else 0f,
        animationSpec = tween(durationMillis = minPressMs.toInt().coerceAtLeast(1)),
        label = "senior-hold-progress",
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.6f
            }
            .then(if (elevation > 0.dp) Modifier.shadow(elevation, SeniorButtonShape) else Modifier)
            .clip(SeniorButtonShape)
            .background(brush = brush ?: SolidColor(color))
            .then(
                if (borderColor != null) {
                    Modifier.border(1.dp, borderColor, SeniorButtonShape)
                } else {
                    Modifier
                }
            )
            .semantics {
                role = Role.Button
                // Con receptor explicito: el parametro onClick de esta funcion no estorba.
                this.onClick(label = contentDescription) {
                    if (enabled) onClick()
                    true
                }
            }
            .pointerInput(enabled, minPressMs, onClick) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)

                    var cancelled = false
                    var heldMs = 0L
                    var releasedInside = false

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        if (event.changes.any { it.isConsumed }) {
                            cancelled = true
                            break
                        }
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.pressed) continue
                        heldMs = change.uptimeMillis - down.uptimeMillis
                        releasedInside = change.position.x in 0f..size.width.toFloat() &&
                            change.position.y in 0f..size.height.toFloat()
                        change.consume()
                        break
                    }

                    pressed = false
                    if (!cancelled && heldMs >= minPressMs && releasedInside) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onClick()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        content()
        if (showHoldProgress) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(holdProgress)
                    .height(8.dp)
                    .background(holdProgressColor),
            )
        }
    }
}
