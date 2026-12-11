package es.guardianos.senior.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Paleta pensada para vista cansada: fondos calidos y claros, texto casi negro y botones en colores
 * saturados con texto blanco. Todos los pares color/texto cumplen contraste AA (>= 4.5:1).
 */
object SeniorPalette {
    val Background = Color(0xFFFFFBF4)
    val Surface = Color(0xFFFFFFFF)
    val SurfaceWarm = Color(0xFFFFF1DE)
    val TextPrimary = Color(0xFF14181C)
    val TextSecondary = Color(0xFF44505C)
    val Border = Color(0xFFE6DDCE)

    val CallGreen = Color(0xFF1B7F3B)
    val CallGreenDeep = Color(0xFF12602B)

    val PhotoBlue = Color(0xFF0B5FA5)
    val PhotoBlueDeep = Color(0xFF08477C)

    val MessageTeal = Color(0xFF0F7B52)
    val MessageTealDeep = Color(0xFF0A5C3D)

    val HelperViolet = Color(0xFF4A2F9E)
    val HelperVioletDeep = Color(0xFF35217A)

    val DangerRed = Color(0xFFC4161C)
    val DangerRedDeep = Color(0xFF8C0F13)

    val Success = Color(0xFF1B7F3B)
    val Warning = Color(0xFF9A5B00)
}

object SeniorShape {
    val Card = RoundedCornerShape(28.dp)
    val Tile = RoundedCornerShape(24.dp)
    val Field = RoundedCornerShape(18.dp)
    val Chip = RoundedCornerShape(50)
}

/** Degradado vertical suave: da volumen a los botones sin perder legibilidad. */
fun seniorGradient(top: Color, bottom: Color): Brush = Brush.verticalGradient(listOf(top, bottom))
