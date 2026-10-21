package com.louay.storepos.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** One UI-inspired palette: calm surfaces, Samsung blue primary, deep-charcoal dark mode. */
val SamsungBlue = Color(0xFF1E6EF3)
val SamsungBlueDark = Color(0xFF1554C4)
val SkyBlue = Color(0xFF4D9FFF)
val AccentGreen = Color(0xFF00A86B)
val AccentAmber = Color(0xFFE8A13D)
val AccentRed = Color(0xFFE5484D)

val LightBackground = Color(0xFFF5F5F7)
val DarkBackground = Color(0xFF121417)
val DarkSurface = Color(0xFF1B1E24)
val DarkSurfaceVariant = Color(0xFF262A31)

private val LightColors = lightColorScheme(
    primary = SamsungBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEAFF),
    onPrimaryContainer = SamsungBlueDark,
    secondary = AccentGreen,
    onSecondary = Color.White,
    background = LightBackground,
    onBackground = Color(0xFF1B1E24),
    surface = Color.White,
    onSurface = Color(0xFF1B1E24),
    surfaceVariant = Color(0xFFECECF0),
    onSurfaceVariant = Color(0xFF5A6068),
    outline = Color(0xFFD6D9DF),
    outlineVariant = Color(0xFFE3E5EA),
    error = AccentRed,
    onError = Color.White
)

private val DarkColors = darkColorScheme(
    primary = SkyBlue,
    onPrimary = Color(0xFF0B1526),
    primaryContainer = Color(0xFF173A6B),
    onPrimaryContainer = Color(0xFFCFE4FF),
    secondary = AccentGreen,
    onSecondary = Color.White,
    background = DarkBackground,
    onBackground = Color(0xFFF2F3F5),
    surface = DarkSurface,
    onSurface = Color(0xFFF2F3F5),
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFB9BEC7),
    outline = Color(0xFF3A3F47),
    outlineVariant = Color(0xFF2C3037),
    error = AccentRed,
    onError = Color.White
)

private val AppTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 38.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 32.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 27.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp
    )
)

private val AppShapes = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(28.dp)
)

@Composable
fun StorePosTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
