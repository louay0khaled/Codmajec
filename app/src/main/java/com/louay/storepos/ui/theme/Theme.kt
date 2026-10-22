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
 * Design system v4 (app v1.8): TWO theme families, orthogonal to the
 * light/dark mode setting:
 *  - APPLE_GLASS — the flagship, rebuilt to the apple.com study tokens after
 *    the owner rejected all four v1.7 themes («لا تشبه Apple في شيئ»): LIGHT
 *    frosted glass (#F5F5F7 backdrop, WHITE cards, #1D1D1F text, #6E6E73
 *    secondary, #0071E3 accent, hairline #E8E8ED, big-title type, full-pill
 *    primary buttons, flat ~1dp cards); dark appearance is iOS dark —
 *    true-black background, #1C1C1E cards. Real backdrop blur via Haze.
 *  - TEAL_CLASSIC — design v2 (deep teal, hairline cards), the legacy
 *    alternative; installs with no stored choice still land here.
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

/** apple.com accent (design study 2026-10-22) — the APPLE_GLASS flagship primary. */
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

// ---------------------------------------------------------------- APPLE_GLASS

/**
 * The flagship (v1.8), straight from the apple.com token study: light =
 * #F5F5F7 world with white cards and the #0071E3 accent; dark = iOS dark
 * (true black, #1C1C1E cards, #2997FF accent). Hairlines #E8E8ED / #38383A.
 */
private val AppleGlassLight = lightColorScheme(
    primary = AppleBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8F1FD),
    onPrimaryContainer = Color(0xFF003A70),
    secondary = Color(0xFF6E6E73),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEDEDF0),
    onSecondaryContainer = Color(0xFF1D1D1F),
    background = Color(0xFFF5F5F7),
    onBackground = Color(0xFF1D1D1F),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1D1D1F),
    surfaceVariant = Color(0xFFEDEDF0),
    onSurfaceVariant = Color(0xFF6E6E73),
    outline = Color(0xFFE8E8ED),
    outlineVariant = Color(0xFFEDEDF0),
    error = Color(0xFFD70015),
    onError = Color.White
)

private val AppleGlassDark = darkColorScheme(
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
 * Apple-scale type for APPLE_GLASS: display + titles one step up,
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
    AppTheme.APPLE_GLASS -> if (dark) AppleGlassDark else AppleGlassLight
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
        AppTheme.APPLE_GLASS -> BigTypography
        AppTheme.TEAL_CLASSIC -> AppTypography
    }
    val shapes = when (appTheme) {
        AppTheme.APPLE_GLASS -> CleanShapes
        AppTheme.TEAL_CLASSIC -> AppShapes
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
