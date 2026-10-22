package com.louay.storepos.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.louay.storepos.data.session.AppTheme

/**
 * Design system v3 (app v1.7): FOUR theme families, all orthogonal to the
 * light/dark mode setting:
 *  - TEAL_CLASSIC — design v2 (deep teal, hairline cards). Default; every
 *    existing install keeps this look until the owner picks another theme.
 *  - GLASS_PRO — flagship glassmorphism: neutral palette + blue accent, real
 *    backdrop blur via Haze (see Glass.kt), pill buttons, 20dp flat cards.
 *  - APPLE_CLEAN — apple.com language: #f5f5f7 neutrals, near-black text,
 *    #0071e3 accent, big type, pill buttons, flat 20dp cards.
 *  - DARK_CHARCOAL — the v2 dark scheme evolved into a full theme (deep
 *    charcoal surfaces in dark mode, charcoal-tinted light scheme).
 */
val PrimaryTeal = Color(0xFF0B7A5C)
val PrimaryTealDeep = Color(0xFF065C44)
val PrimaryTealDark = Color(0xFF2FBF93)
val SecondarySlate = Color(0xFF31566B)
val AccentGreen = Color(0xFF1F9D63)
val AccentAmber = Color(0xFFB26A00)
val AccentRed = Color(0xFFC62828)
val HairlineLight = Color(0xFFE2E8EE)
val HairlineDark = Color(0xFF2A363D)

/** apple.com accent (design study 2026-10-22) — GLASS_PRO + APPLE_CLEAN primary. */
val AppleBlue = Color(0xFF0071E3)
val AppleBlueDark = Color(0xFF2997FF)

// ---------------------------------------------------------------- TEAL_CLASSIC

private val LightColors = lightColorScheme(
    primary = PrimaryTeal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDF2E9),
    onPrimaryContainer = Color(0xFF06392B),
    secondary = SecondarySlate,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE7ED),
    onSecondaryContainer = Color(0xFF1D3542),
    background = Color(0xFFF6F7F9),
    onBackground = Color(0xFF0F1B24),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F1B24),
    surfaceVariant = Color(0xFFEEF1F4),
    onSurfaceVariant = Color(0xFF5A6B76),
    outline = HairlineLight,
    outlineVariant = HairlineLight,
    error = AccentRed,
    onError = Color.White
)

private val DarkColors = darkColorScheme(
    primary = PrimaryTealDark,
    onPrimary = Color(0xFF06231A),
    primaryContainer = Color(0xFF123A30),
    onPrimaryContainer = Color(0xFFA7E8D2),
    secondary = Color(0xFF7FA6BC),
    onSecondary = Color(0xFF0C1B24),
    secondaryContainer = Color(0xFF22333D),
    onSecondaryContainer = Color(0xFFC3DCE9),
    background = Color(0xFF0C1114),
    onBackground = Color(0xFFE8F0F2),
    surface = Color(0xFF151C20),
    onSurface = Color(0xFFE8F0F2),
    surfaceVariant = Color(0xFF1E282D),
    onSurfaceVariant = Color(0xFF9DB2BA),
    outline = HairlineDark,
    outlineVariant = Color(0xFF232E34),
    error = Color(0xFFE57373),
    onError = Color(0xFF2B0D0D)
)

// ---------------------------------------------------------------- APPLE_CLEAN

private val AppleCleanLight = lightColorScheme(
    primary = AppleBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8F1FD),
    onPrimaryContainer = Color(0xFF003A70),
    secondary = Color(0xFF6E6E73),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF5F5F7),
    onSecondaryContainer = Color(0xFF1D1D1F),
    background = Color(0xFFF5F5F7),
    onBackground = Color(0xFF1D1D1F),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1D1D1F),
    surfaceVariant = Color(0xFFF5F5F7),
    onSurfaceVariant = Color(0xFF6E6E73),
    outline = Color(0xFFE8E8ED),
    outlineVariant = Color(0xFFE8E8ED),
    error = Color(0xFFD70015),
    onError = Color.White
)

private val AppleCleanDark = darkColorScheme(
    primary = AppleBlueDark,
    onPrimary = Color(0xFF001A33),
    primaryContainer = Color(0xFF0A3055),
    onPrimaryContainer = Color(0xFFB9DCFF),
    secondary = Color(0xFFAEAEB2),
    onSecondary = Color(0xFF1C1C1E),
    secondaryContainer = Color(0xFF2C2C2E),
    onSecondaryContainer = Color(0xFFF5F5F7),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF5F5F7),
    surface = Color(0xFF1C1C1E),
    onSurface = Color(0xFFF5F5F7),
    surfaceVariant = Color(0xFF2C2C2E),
    onSurfaceVariant = Color(0xFFAEAEB2),
    outline = Color(0xFF38383A),
    outlineVariant = Color(0xFF2C2C2E),
    error = Color(0xFFFF6961),
    onError = Color(0xFF330A08)
)

// ---------------------------------------------------------------- GLASS_PRO

private val GlassLight = lightColorScheme(
    primary = AppleBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEBFC),
    onPrimaryContainer = Color(0xFF073763),
    secondary = Color(0xFF5B6ABF),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE4E7F7),
    onSecondaryContainer = Color(0xFF232A52),
    background = Color(0xFFE9EEF4),
    onBackground = Color(0xFF10151C),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF10151C),
    surfaceVariant = Color(0xFFE3EAF1),
    onSurfaceVariant = Color(0xFF55606C),
    outline = Color(0xFFD5DDE6),
    outlineVariant = Color(0xFFDCE3EB),
    error = AccentRed,
    onError = Color.White
)

private val GlassDark = darkColorScheme(
    primary = Color(0xFF4DA3FF),
    onPrimary = Color(0xFF04182E),
    primaryContainer = Color(0xFF10395F),
    onPrimaryContainer = Color(0xFFC4E0FF),
    secondary = Color(0xFF9AA7E8),
    onSecondary = Color(0xFF141830),
    secondaryContainer = Color(0xFF232A4A),
    onSecondaryContainer = Color(0xFFD9DEFF),
    background = Color(0xFF0A0D12),
    onBackground = Color(0xFFEDF2F7),
    surface = Color(0xFF151A21),
    onSurface = Color(0xFFEDF2F7),
    surfaceVariant = Color(0xFF1D242E),
    onSurfaceVariant = Color(0xFF9DABB9),
    outline = Color(0xFF27313D),
    outlineVariant = Color(0xFF202833),
    error = Color(0xFFE57373),
    onError = Color(0xFF2B0D0D)
)

// ---------------------------------------------------------------- DARK_CHARCOAL

private val CharcoalLight = lightColorScheme(
    primary = Color(0xFF37474F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE5E9),
    onPrimaryContainer = Color(0xFF102027),
    secondary = Color(0xFF546E7A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE2E9EC),
    onSecondaryContainer = Color(0xFF1D2B31),
    background = Color(0xFFECEFF1),
    onBackground = Color(0xFF16191B),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF16191B),
    surfaceVariant = Color(0xFFE1E7EA),
    onSurfaceVariant = Color(0xFF54646C),
    outline = Color(0xFFC9D4D9),
    outlineVariant = Color(0xFFD5DEE2),
    error = AccentRed,
    onError = Color.White
)

private val CharcoalDark = darkColorScheme(
    primary = PrimaryTealDark,
    onPrimary = Color(0xFF06231A),
    primaryContainer = Color(0xFF123A30),
    onPrimaryContainer = Color(0xFFA7E8D2),
    secondary = Color(0xFF8FA6B3),
    onSecondary = Color(0xFF0C1216),
    secondaryContainer = Color(0xFF1E2426),
    onSecondaryContainer = Color(0xFFC9D6DC),
    background = Color(0xFF08090A),
    onBackground = Color(0xFFECEFF1),
    surface = Color(0xFF131517),
    onSurface = Color(0xFFECEFF1),
    surfaceVariant = Color(0xFF1B1E20),
    onSurfaceVariant = Color(0xFF9AA7AD),
    outline = Color(0xFF232629),
    outlineVariant = Color(0xFF1C1F21),
    error = Color(0xFFE57373),
    onError = Color(0xFF2B0D0D)
)

// ---------------------------------------------------------------- Typography

private val AppTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,
        fontSize = 30.sp, lineHeight = 38.sp, letterSpacing = 0.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,
        fontSize = 24.sp, lineHeight = 32.sp, letterSpacing = 0.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,
        fontSize = 20.sp, lineHeight = 27.sp, letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = 0.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal,
        fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal,
        fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp, lineHeight = 19.sp, letterSpacing = 0.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Medium,
        fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.sp
    )
)

/**
 * Apple-scale type for GLASS_PRO / APPLE_CLEAN: display + titles one step up,
 * body at Apple's 17sp with ~1.47 line height, slightly negative tracking on
 * the big sizes (from the apple.com design study).
 */
private val BigTypography = AppTypography.copy(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold,
        fontSize = 34.sp, lineHeight = 42.sp, letterSpacing = (-0.3).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp, lineHeight = 36.sp, letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp, lineHeight = 29.sp, letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp, lineHeight = 23.sp, letterSpacing = 0.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal,
        fontSize = 17.sp, lineHeight = 25.sp, letterSpacing = 0.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default, fontWeight = FontWeight.Normal,
        fontSize = 15.sp, lineHeight = 22.sp, letterSpacing = 0.sp
    )
)

// ---------------------------------------------------------------- Shapes

/** Shapes v2: cards 18dp, buttons 14dp. */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

/** Apple-clean shapes: cards 20dp, sheets 28dp. */
private val CleanShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

// ---------------------------------------------------------------- Locals

/** The active theme family — components branch treatments (radius, pill, glass) on it. */
val LocalAppTheme = staticCompositionLocalOf { AppTheme.TEAL_CLASSIC }

/** The resolved light/dark boolean (after ThemeMode is applied) — used by theme previews. */
val LocalDarkTheme = staticCompositionLocalOf { false }

private fun schemeFor(theme: AppTheme, dark: Boolean): ColorScheme = when (theme) {
    AppTheme.TEAL_CLASSIC -> if (dark) DarkColors else LightColors
    AppTheme.GLASS_PRO -> if (dark) GlassDark else GlassLight
    AppTheme.APPLE_CLEAN -> if (dark) AppleCleanDark else AppleCleanLight
    AppTheme.DARK_CHARCOAL -> if (dark) CharcoalDark else CharcoalLight
}

@Composable
fun StorePosTheme(
    appTheme: AppTheme = AppTheme.TEAL_CLASSIC,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val target = schemeFor(appTheme, darkTheme)
    // Theme switching crossfades the structural colors instead of snapping
    // (animateColorAsState on the handful of roles everything else derives from).
    val spec = tween<Color>(450)
    val background by animateColorAsState(target.background, spec, label = "bg")
    val surface by animateColorAsState(target.surface, spec, label = "surface")
    val surfaceVariant by animateColorAsState(target.surfaceVariant, spec, label = "surfaceVariant")
    val primary by animateColorAsState(target.primary, spec, label = "primary")
    val onBackground by animateColorAsState(target.onBackground, spec, label = "onBg")
    val onSurface by animateColorAsState(target.onSurface, spec, label = "onSurface")
    val scheme = target.copy(
        background = background,
        surface = surface,
        surfaceVariant = surfaceVariant,
        primary = primary,
        onBackground = onBackground,
        onSurface = onSurface
    )
    val typography = when (appTheme) {
        AppTheme.GLASS_PRO, AppTheme.APPLE_CLEAN -> BigTypography
        else -> AppTypography
    }
    val shapes = when (appTheme) {
        AppTheme.GLASS_PRO, AppTheme.APPLE_CLEAN -> CleanShapes
        else -> AppShapes
    }
    CompositionLocalProvider(
        LocalAppTheme provides appTheme,
        LocalDarkTheme provides darkTheme
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = typography,
            shapes = shapes,
            content = content
        )
    }
}
