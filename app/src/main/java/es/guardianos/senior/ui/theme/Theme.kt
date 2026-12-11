package es.guardianos.senior.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import es.guardianos.senior.R

/**
 * Tema claro: fondo crema, texto casi negro y acentos vivos. La version anterior era oscura con
 * tipografia escasa; ahora todos los estilos base son grandes para que no haya que forzar tamaños
 * pantalla por pantalla.
 */
private val SeniorColorScheme = lightColorScheme(
    primary = SeniorPalette.CallGreen,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD7F0DE),
    onPrimaryContainer = Color(0xFF08361A),
    secondary = SeniorPalette.PhotoBlue,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD6E8F8),
    onSecondaryContainer = Color(0xFF04263F),
    tertiary = SeniorPalette.HelperViolet,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE3DDFA),
    onTertiaryContainer = Color(0xFF201148),
    background = SeniorPalette.Background,
    onBackground = SeniorPalette.TextPrimary,
    surface = SeniorPalette.Surface,
    onSurface = SeniorPalette.TextPrimary,
    surfaceVariant = SeniorPalette.SurfaceWarm,
    onSurfaceVariant = SeniorPalette.TextSecondary,
    outline = SeniorPalette.Border,
    outlineVariant = SeniorPalette.Border,
    error = SeniorPalette.DangerRed,
    onError = Color.White,
    errorContainer = Color(0xFFFBDCDD),
    onErrorContainer = Color(0xFF4A0508),
)

/**
 * Atkinson Hyperlegible Next (SIL OFL 1.1) esta pensada para baja vision: las letras se distinguen
 * entre si (l/I/1, O/0, b/d) y aguanta mejor el texto grande. Licencia en res/raw.
 */
private val Atkinson = FontFamily(
    Font(R.font.atkinson_next_500, FontWeight.Normal),
    Font(R.font.atkinson_next_500, FontWeight.Medium),
    Font(R.font.atkinson_next_700, FontWeight.SemiBold),
    Font(R.font.atkinson_next_700, FontWeight.Bold),
    Font(R.font.atkinson_next_800, FontWeight.Black),
)

private fun seniorStyle(
    size: Int,
    lineHeight: Int,
    weight: FontWeight = FontWeight.Normal,
): TextStyle = TextStyle(
    fontFamily = Atkinson,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    fontWeight = weight,
)

private val SeniorTypography = Typography(
    displayLarge = seniorStyle(46, 52, FontWeight.Bold),
    displayMedium = seniorStyle(40, 46, FontWeight.Bold),
    displaySmall = seniorStyle(34, 40, FontWeight.Bold),
    headlineLarge = seniorStyle(32, 38, FontWeight.Bold),
    headlineMedium = seniorStyle(28, 34, FontWeight.Bold),
    headlineSmall = seniorStyle(24, 30, FontWeight.SemiBold),
    titleLarge = seniorStyle(22, 28, FontWeight.SemiBold),
    titleMedium = seniorStyle(20, 26, FontWeight.Medium),
    titleSmall = seniorStyle(18, 24, FontWeight.Medium),
    bodyLarge = seniorStyle(20, 28),
    bodyMedium = seniorStyle(18, 26),
    bodySmall = seniorStyle(16, 22),
    labelLarge = seniorStyle(20, 24, FontWeight.SemiBold),
    labelMedium = seniorStyle(16, 20, FontWeight.Medium),
    labelSmall = seniorStyle(14, 18, FontWeight.Medium),
)

@Composable
fun GuardianOSSeniorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SeniorColorScheme,
        typography = SeniorTypography,
        shapes = androidx.compose.material3.Shapes(
            extraSmall = SeniorShape.Field,
            small = SeniorShape.Field,
            medium = SeniorShape.Tile,
            large = SeniorShape.Card,
            extraLarge = SeniorShape.Card,
        ),
        content = content,
    )
}

