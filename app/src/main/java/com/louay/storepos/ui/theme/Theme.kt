package com.louay.storepos.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.louay.storepos.data.session.AppTheme

/**
 * Design system v4 — «دافئ حرفي» (Warm Artisan, spec 2026-10-24).
 *
 * The product's single identity is [AppTheme.WARM_ARTISAN]: the
 * owner-chosen direction F — cream/sand world, terracotta + amber,
 * deep-earth bars — recorded EXACTLY from spec §1 (its light and dark
 * schemes are literal, not derived: [artisanLightScheme] /
 * [artisanDarkScheme]). The eight v1.9 brand identities were deleted by
 * owner order; [schemeFor] now always returns the artisan schemes. The
 * 450ms color crossfade on mode switches is kept.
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

// ---------------------------------------------------------------- Identities

/** One appearance (day or night) of a brand identity — the raw palette record. */
data class IdentityColors(
    val primary: Color,
    val onPrimary: Color,
    val secondary: Color,
    val background: Color,
    val surface: Color,
    val onSurface: Color,
    val surfaceVariant: Color,
    val onSurfaceVariant: Color,
    val outline: Color
)

/**
 * A visual identity: its day palette, its night palette, an optional
 * signature gradient, and the EXACT spec schemes, which [schemeFor]
 * returns verbatim instead of deriving roles from the recorded colors.
 * Only WARM_ARTISAN remains (see [BrandIdentities]).
 */
data class BrandIdentity(
    val light: IdentityColors,
    val dark: IdentityColors,
    val gradient: List<Color>? = null,
    val exactLight: ColorScheme? = null,
    val exactDark: ColorScheme? = null
)

/** Per-channel linear blend: [f] = 0 → [a], 1 → [b]. */
fun mixColors(a: Color, b: Color, f: Float): Color = Color(
    red = a.red + (b.red - a.red) * f,
    green = a.green + (b.green - a.green) * f,
    blue = a.blue + (b.blue - a.blue) * f,
    alpha = a.alpha + (b.alpha - a.alpha) * f
)

// ------------------------------------------------------- Warm Artisan (§1 exact)

private val ArtisanInk = Color(0xFF47260F)

/** Direction F, day — spec §1 verbatim. */
val artisanLightScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFFA34D1E),
    onPrimary = Color(0xFFFFF6E8),
    primaryContainer = Color(0xFFF6D9B8),
    onPrimaryContainer = Color(0xFF5A2C0D),
    secondary = Color(0xFFD9903F),
    onSecondary = Color(0xFF3A1E05),
    secondaryContainer = Color(0xFFF9E3BC),
    onSecondaryContainer = Color(0xFF6B3D0E),
    tertiary = Color(0xFF7C7A3F),
    onTertiary = Color(0xFFFFFBEF),
    tertiaryContainer = Color(0xFFECE9C8),
    onTertiaryContainer = Color(0xFF3E3D1C),
    background = Color(0xFFFAF2E3),
    onBackground = ArtisanInk,
    surface = Color(0xFFFFFDF7),
    onSurface = ArtisanInk,
    surfaceVariant = Color(0xFFF3E5C6),
    onSurfaceVariant = Color(0xFF8A6A52),
    surfaceDim = Color(0xFFF2E5CB),
    surfaceBright = Color(0xFFFFFDF7),
    surfaceContainerLowest = Color(0xFFFFFDF7),
    surfaceContainerLow = Color(0xFFFCF6E9),
    surfaceContainer = Color(0xFFF7E9CF),
    surfaceContainerHigh = Color(0xFFF1DDB2),
    surfaceContainerHighest = Color(0xFFEAD09E),
    inverseSurface = Color(0xFF7C3A12),
    inverseOnSurface = Color(0xFFFFF3DF),
    inversePrimary = Color(0xFFEFAE5F),
    outline = Color(0xFFDEC9A4),
    outlineVariant = Color(0xFFEDDCBC),
    scrim = Color(0xFF331A06),
    error = Color(0xFFB23A26),
    onError = Color(0xFFFFF3EC),
    errorContainer = Color(0xFFF8DCD2),
    onErrorContainer = Color(0xFF6E1F10)
)

/** Direction F, night — warm chocolate, spec §1 verbatim (gaps derived warm). */
val artisanDarkScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFFE09543),
    onPrimary = Color(0xFF331B05),
    primaryContainer = Color(0xFF5F3410),
    onPrimaryContainer = Color(0xFFF9DCB4),
    secondary = Color(0xFFE8A858),
    onSecondary = Color(0xFF2E1A04),
    secondaryContainer = Color(0xFF54360F),
    onSecondaryContainer = Color(0xFFF5D9AE),
    tertiary = Color(0xFFB9B96F),
    onTertiary = Color(0xFF23230C),
    tertiaryContainer = Color(0xFF46431C),
    onTertiaryContainer = Color(0xFFE3E3B0),
    background = Color(0xFF221407),
    onBackground = Color(0xFFF7E8CE),
    surface = Color(0xFF2E1B0B),
    onSurface = Color(0xFFF7E8CE),
    surfaceVariant = Color(0xFF402A12),
    onSurfaceVariant = Color(0xFFC8A97E),
    surfaceDim = Color(0xFF1E1005),
    surfaceBright = Color(0xFF3A2410),
    surfaceContainerLowest = Color(0xFF241305),
    surfaceContainerLow = Color(0xFF2A1708),
    surfaceContainer = Color(0xFF3A2410),
    surfaceContainerHigh = Color(0xFF4A2E13),
    surfaceContainerHighest = Color(0xFF5A3B17),
    inverseSurface = Color(0xFFF3E3C2),
    inverseOnSurface = Color(0xFF4A2A0E),
    inversePrimary = Color(0xFF8F4517),
    outline = Color(0xFF6E4E26),
    outlineVariant = Color(0xFF4E3517),
    scrim = Color(0xFF331A06),
    error = Color(0xFFE88A73),
    onError = Color(0xFF3A1408),
    errorContainer = Color(0xFF5A2418),
    onErrorContainer = Color(0xFFF5C4B2)
)

val BrandIdentities: Map<AppTheme, BrandIdentity> = mapOf(
    // Warm Artisan — the product's single identity. The record mirrors
    // §1's seed roles (the backdrop reads it); the schemes are exact.
    AppTheme.WARM_ARTISAN to BrandIdentity(
        light = IdentityColors(
            primary = Color(0xFFA34D1E), onPrimary = Color(0xFFFFF6E8),
            secondary = Color(0xFFD9903F),
            background = Color(0xFFFAF2E3), surface = Color(0xFFFFFDF7),
            onSurface = ArtisanInk,
            surfaceVariant = Color(0xFFF3E5C6), onSurfaceVariant = Color(0xFF8A6A52),
            outline = Color(0xFFDEC9A4)
        ),
        dark = IdentityColors(
            primary = Color(0xFFE09543), onPrimary = Color(0xFF331B05),
            secondary = Color(0xFFE8A858),
            background = Color(0xFF221407), surface = Color(0xFF2E1B0B),
            onSurface = Color(0xFFF7E8CE),
            surfaceVariant = Color(0xFF402A12), onSurfaceVariant = Color(0xFFC8A97E),
            outline = Color(0xFF6E4E26)
        ),
        exactLight = artisanLightScheme,
        exactDark = artisanDarkScheme
    )
)

// Typography lives in Type.kt (Baloo display + Tajawal text, the v4 scale)
// and the shape scale in Shape.kt.

// ---------------------------------------------------------------- Locals

/** The active visual identity — a few components read it for gradient accents. */
val LocalAppTheme = staticCompositionLocalOf { AppTheme.WARM_ARTISAN }

/** The resolved light/dark boolean (after ThemeMode is applied) — used by theme previews. */
val LocalDarkTheme = staticCompositionLocalOf { false }

/**
 * The scheme lookup: with a single identity shipping, this always
 * returns the identity's exact artisan scheme for the mode.
 */
private fun schemeFor(theme: AppTheme, dark: Boolean): ColorScheme {
    val identity = BrandIdentities.getValue(theme)
    val exact = if (dark) identity.exactDark else identity.exactLight
    if (exact != null) return exact
    return if (dark) artisanDarkScheme else artisanLightScheme
}

@Composable
fun StorePosTheme(
    appTheme: AppTheme = AppTheme.WARM_ARTISAN,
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
    CompositionLocalProvider(
        LocalAppTheme provides appTheme,
        LocalDarkTheme provides darkTheme
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = StorePosTypography,
            shapes = StorePosShapes,
            content = content
        )
    }
}
