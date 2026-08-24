package dev.anxkhn.localscale.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Typography

val Pine = Color(0xFF1A1714)
val Moss = Color(0xFFD35400)
val Leaf = Color(0xFFE07A3D)
val Mint = Color(0xFFFFB68A)
val Ink = Color(0xFF1A1714)
val Fog = Color(0xFFFAF6F2)
val Paper = Color(0xFFFFFFFF)
val Stone = Color(0xFF3D342E)
val Clay = Color(0xFFD35400)
val Alert = Color(0xFFB3261E)

private val LightColors = lightColorScheme(
    primary = Moss,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE4D1),
    onPrimaryContainer = Pine,
    secondary = Leaf,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE1F5EA),
    onSecondaryContainer = Pine,
    tertiary = Clay,
    onTertiary = Color.White,
    background = Fog,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = Color(0xFFE4E7EA),
    onSurfaceVariant = Stone,
    outline = Color(0xFF4A5C54),
    outlineVariant = Color(0xFF8A9A92),
    error = Alert,
)

private val DarkColors = darkColorScheme(
    primary = Mint,
    onPrimary = Pine,
    primaryContainer = Moss,
    onPrimaryContainer = Mint,
    secondary = Leaf,
    onSecondary = Color.White,
    background = Color(0xFF0B1612),
    onBackground = Color(0xFFE7F1EB),
    surface = Color(0xFF132019),
    onSurface = Color(0xFFE7F1EB),
    surfaceVariant = Color(0xFF1C2C24),
    onSurfaceVariant = Color(0xFFB5C4BB),
    outline = Color(0xFF3E5248),
    tertiary = Color(0xFFFFB68A),
    error = Color(0xFFFFB4AB),
)

val ScaleType = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 52.sp,
        lineHeight = 58.sp,
        letterSpacing = (-0.5).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
)

@Composable
fun LocalScaleTheme(
    themePref: String = "system",
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (themePref) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }
    val colors = if (dark) DarkColors else LightColors
    MaterialTheme(colorScheme = colors, typography = ScaleType, content = content)
}
