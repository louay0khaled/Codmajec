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
 * The product's BASE identity is [AppTheme.WARM_ARTISAN]: the
 * owner-chosen direction F — cream/sand world, terracotta + amber,
 * deep-earth bars — recorded EXACTLY from spec §1 (its light and dark
 * schemes are literal, not derived: [artisanLightScheme] /
 * [artisanDarkScheme]). The eight v1.9 brand identities were deleted by
 * owner order. 1.4-dev.7 adds seven ADDITIVE rainbow accents beside the
 * base (RAINBOW_* — derived from the artisan schemes by re-hueing only
 * the accent family; see the rainbow section below). [schemeFor]
 * returns each identity's exact scheme for the mode. The 450ms color
 * crossfade on mode switches is kept.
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
 * WARM_ARTISAN is the base; the RAINBOW_* accents sit beside it (see
 * [BrandIdentities]).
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

// ------------------------------------------- Rainbow accents (1.4-dev.7)
//
// Seven ADDITIVE accents beside the base identity (owner: «إضافة للثيم
// الأساسي وليس استبدالًا له»). Each is DERIVED from the artisan schemes
// via copy(): ONLY the accent family moves to the theme hue — primary /
// secondary / tertiary, their containers and inversePrimary. Surfaces,
// outlines and the ink stay the warm artisan neutrals, so the app still
// reads as one product; ERROR and the semantic roles are NOT overridden
// — debt/danger/success keep their fixed meaning-colors in every theme.
// Contrast: saturated primaries carry white on-colors; YELLOW is the
// deliberate exception — a deeper gold primary with near-black warm
// on-colors in light mode, and a vivid yellow with dark on-colors at
// night (white text on yellow is illegible in both).

private fun rainbowLight(
    primary: Color, onPrimary: Color,
    primaryContainer: Color, onPrimaryContainer: Color,
    secondary: Color, onSecondary: Color,
    secondaryContainer: Color, onSecondaryContainer: Color,
    tertiary: Color, onTertiary: Color,
    tertiaryContainer: Color, onTertiaryContainer: Color,
    inversePrimary: Color
): ColorScheme = artisanLightScheme.copy(
    primary = primary, onPrimary = onPrimary,
    primaryContainer = primaryContainer, onPrimaryContainer = onPrimaryContainer,
    secondary = secondary, onSecondary = onSecondary,
    secondaryContainer = secondaryContainer, onSecondaryContainer = onSecondaryContainer,
    tertiary = tertiary, onTertiary = onTertiary,
    tertiaryContainer = tertiaryContainer, onTertiaryContainer = onTertiaryContainer,
    inversePrimary = inversePrimary
)

private fun rainbowDark(
    primary: Color, onPrimary: Color,
    primaryContainer: Color, onPrimaryContainer: Color,
    secondary: Color, onSecondary: Color,
    secondaryContainer: Color, onSecondaryContainer: Color,
    tertiary: Color, onTertiary: Color,
    tertiaryContainer: Color, onTertiaryContainer: Color,
    inversePrimary: Color
): ColorScheme = artisanDarkScheme.copy(
    primary = primary, onPrimary = onPrimary,
    primaryContainer = primaryContainer, onPrimaryContainer = onPrimaryContainer,
    secondary = secondary, onSecondary = onSecondary,
    secondaryContainer = secondaryContainer, onSecondaryContainer = onSecondaryContainer,
    tertiary = tertiary, onTertiary = onTertiary,
    tertiaryContainer = tertiaryContainer, onTertiaryContainer = onTertiaryContainer,
    inversePrimary = inversePrimary
)

private val White = Color(0xFFFFFFFF)

val rainbowRedLight: ColorScheme = rainbowLight(
    primary = Color(0xFFB3261E), onPrimary = White,
    primaryContainer = Color(0xFFF6DAD3), onPrimaryContainer = Color(0xFF4A130C),
    secondary = Color(0xFFA8563C), onSecondary = White,
    secondaryContainer = Color(0xFFF3D9CE), onSecondaryContainer = Color(0xFF4A2415),
    tertiary = Color(0xFF7A5C2E), onTertiary = White,
    tertiaryContainer = Color(0xFFF1E3C2), onTertiaryContainer = Color(0xFF3D2E10),
    inversePrimary = Color(0xFFFFB4A8)
)
val rainbowRedDark: ColorScheme = rainbowDark(
    primary = Color(0xFFFF8A80), onPrimary = Color(0xFF5F1410),
    primaryContainer = Color(0xFF6E1B14), onPrimaryContainer = Color(0xFFFFDAD3),
    secondary = Color(0xFFE8A08C), onSecondary = Color(0xFF4A2415),
    secondaryContainer = Color(0xFF5A2E1E), onSecondaryContainer = Color(0xFFF6DAD0),
    tertiary = Color(0xFFD8B36A), onTertiary = Color(0xFF3D2E10),
    tertiaryContainer = Color(0xFF54431C), onTertiaryContainer = Color(0xFFF3E3BC),
    inversePrimary = Color(0xFF8F2318)
)

val rainbowOrangeLight: ColorScheme = rainbowLight(
    primary = Color(0xFFBC5700), onPrimary = White,
    primaryContainer = Color(0xFFF8DFC4), onPrimaryContainer = Color(0xFF4A2603),
    secondary = Color(0xFFA86E0A), onSecondary = White,
    secondaryContainer = Color(0xFFF6E3BC), onSecondaryContainer = Color(0xFF453005),
    tertiary = Color(0xFF7C7A3F), onTertiary = Color(0xFFFFFBEF),
    tertiaryContainer = Color(0xFFECE9C8), onTertiaryContainer = Color(0xFF3E3D1C),
    inversePrimary = Color(0xFFFFC79A)
)
val rainbowOrangeDark: ColorScheme = rainbowDark(
    primary = Color(0xFFF5A54A), onPrimary = Color(0xFF4A2600),
    primaryContainer = Color(0xFF6B3A0E), onPrimaryContainer = Color(0xFFFFE3C2),
    secondary = Color(0xFFF2C063), onSecondary = Color(0xFF453005),
    secondaryContainer = Color(0xFF5C430E), onSecondaryContainer = Color(0xFFF9EBC6),
    tertiary = Color(0xFFB9B96F), onTertiary = Color(0xFF23230C),
    tertiaryContainer = Color(0xFF46431C), onTertiaryContainer = Color(0xFFE3E3B0),
    inversePrimary = Color(0xFF9A4E00)
)

val rainbowYellowLight: ColorScheme = rainbowLight(
    primary = Color(0xFFA88400), onPrimary = Color(0xFF2E2300),
    primaryContainer = Color(0xFFF7E8A8), onPrimaryContainer = Color(0xFF3D3200),
    secondary = Color(0xFFC07F13), onSecondary = Color(0xFF2E2300),
    secondaryContainer = Color(0xFFF9EFC2), onSecondaryContainer = Color(0xFF453A05),
    tertiary = Color(0xFF7C7A3F), onTertiary = Color(0xFFFFFBEF),
    tertiaryContainer = Color(0xFFECE9C8), onTertiaryContainer = Color(0xFF3E3D1C),
    inversePrimary = Color(0xFFFFD94D)
)
val rainbowYellowDark: ColorScheme = rainbowDark(
    primary = Color(0xFFF2C618), onPrimary = Color(0xFF3A3000),
    primaryContainer = Color(0xFF5C4B00), onPrimaryContainer = Color(0xFFFFF0B3),
    secondary = Color(0xFFFFD94D), onSecondary = Color(0xFF3A3000),
    secondaryContainer = Color(0xFF665500), onSecondaryContainer = Color(0xFFFFF3C4),
    tertiary = Color(0xFFC0C080), onTertiary = Color(0xFF2A2A10),
    tertiaryContainer = Color(0xFF4C4C22), onTertiaryContainer = Color(0xFFEAEABE),
    inversePrimary = Color(0xFFA88400)
)

val rainbowGreenLight: ColorScheme = rainbowLight(
    primary = Color(0xFF2E7D32), onPrimary = White,
    primaryContainer = Color(0xFFD8ECD2), onPrimaryContainer = Color(0xFF0F3814),
    secondary = Color(0xFF4E7A27), onSecondary = White,
    secondaryContainer = Color(0xFFE2EBCB), onSecondaryContainer = Color(0xFF243D0E),
    tertiary = Color(0xFF2F6B5E), onTertiary = White,
    tertiaryContainer = Color(0xFFD2EAE2), onTertiaryContainer = Color(0xFF10332B),
    inversePrimary = Color(0xFFA5D6A7)
)
val rainbowGreenDark: ColorScheme = rainbowDark(
    primary = Color(0xFF6FCF7E), onPrimary = Color(0xFF0B3814),
    primaryContainer = Color(0xFF14501F), onPrimaryContainer = Color(0xFFC9F2D2),
    secondary = Color(0xFFA5D68A), onSecondary = Color(0xFF243D0E),
    secondaryContainer = Color(0xFF2E4D18), onSecondaryContainer = Color(0xFFE2EBCB),
    tertiary = Color(0xFF6FBFA9), onTertiary = Color(0xFF10332B),
    tertiaryContainer = Color(0xFF1D4A3E), onTertiaryContainer = Color(0xFFD2EAE2),
    inversePrimary = Color(0xFF2E7D32)
)

val rainbowBlueLight: ColorScheme = rainbowLight(
    primary = Color(0xFF1565C0), onPrimary = White,
    primaryContainer = Color(0xFFD6E6F7), onPrimaryContainer = Color(0xFF0B2C52),
    secondary = Color(0xFF3D7EA6), onSecondary = White,
    secondaryContainer = Color(0xFFD8EAF3), onSecondaryContainer = Color(0xFF12384A),
    tertiary = Color(0xFF47617B), onTertiary = White,
    tertiaryContainer = Color(0xFFDCE6EE), onTertiaryContainer = Color(0xFF1C2E3D),
    inversePrimary = Color(0xFFA8CDF5)
)
val rainbowBlueDark: ColorScheme = rainbowDark(
    primary = Color(0xFF82B4F5), onPrimary = Color(0xFF0B2C52),
    primaryContainer = Color(0xFF14406E), onPrimaryContainer = Color(0xFFD6E6F7),
    secondary = Color(0xFF8FC1D9), onSecondary = Color(0xFF12384A),
    secondaryContainer = Color(0xFF1E4258), onSecondaryContainer = Color(0xFFD8EAF3),
    tertiary = Color(0xFF9FA8DA), onTertiary = Color(0xFF1C2E3D),
    tertiaryContainer = Color(0xFF2C3A55), onTertiaryContainer = Color(0xFFDCE6EE),
    inversePrimary = Color(0xFF1565C0)
)

val rainbowIndigoLight: ColorScheme = rainbowLight(
    primary = Color(0xFF3949AB), onPrimary = White,
    primaryContainer = Color(0xFFDDE1F5), onPrimaryContainer = Color(0xFF131B4D),
    secondary = Color(0xFF4A5AA8), onSecondary = White,
    secondaryContainer = Color(0xFFE1E5F6), onSecondaryContainer = Color(0xFF1B2450),
    tertiary = Color(0xFF6D5BA8), onTertiary = White,
    tertiaryContainer = Color(0xFFE7DFF5), onTertiaryContainer = Color(0xFF2A1E4D),
    inversePrimary = Color(0xFFB3BCE8)
)
val rainbowIndigoDark: ColorScheme = rainbowDark(
    primary = Color(0xFF9FA8DA), onPrimary = Color(0xFF131B4D),
    primaryContainer = Color(0xFF2A3468), onPrimaryContainer = Color(0xFFDDE1F5),
    secondary = Color(0xFFB3BCE8), onSecondary = Color(0xFF1B2450),
    secondaryContainer = Color(0xFF323D75), onSecondaryContainer = Color(0xFFE1E5F6),
    tertiary = Color(0xFFC5A3E0), onTertiary = Color(0xFF2A1E4D),
    tertiaryContainer = Color(0xFF403060), onTertiaryContainer = Color(0xFFE7DFF5),
    inversePrimary = Color(0xFF3949AB)
)

val rainbowVioletLight: ColorScheme = rainbowLight(
    primary = Color(0xFF7B1FA2), onPrimary = White,
    primaryContainer = Color(0xFFF0DBF7), onPrimaryContainer = Color(0xFF35094A),
    secondary = Color(0xFF8A3CA8), onSecondary = White,
    secondaryContainer = Color(0xFFF3E2F8), onSecondaryContainer = Color(0xFF3D1252),
    tertiary = Color(0xFFAD4E7A), onTertiary = White,
    tertiaryContainer = Color(0xFFF8DEE9), onTertiaryContainer = Color(0xFF4D1730),
    inversePrimary = Color(0xFFE1A8EC)
)
val rainbowVioletDark: ColorScheme = rainbowDark(
    primary = Color(0xFFCE93D8), onPrimary = Color(0xFF35094A),
    primaryContainer = Color(0xFF4E1D63), onPrimaryContainer = Color(0xFFF3D9FA),
    secondary = Color(0xFFE1A8EC), onSecondary = Color(0xFF3D1252),
    secondaryContainer = Color(0xFF552763), onSecondaryContainer = Color(0xFFF3E2F8),
    tertiary = Color(0xFFF0A6C0), onTertiary = Color(0xFF4D1730),
    tertiaryContainer = Color(0xFF5E2438), onTertiaryContainer = Color(0xFFF8DEE9),
    inversePrimary = Color(0xFF7B1FA2)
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
    ),
    // Rainbow accents (1.4-dev.7): the identity record carries the hue
    // for the glass backdrop wash; surfaces stay the artisan neutrals,
    // mirroring the copied schemes above.
    AppTheme.RAINBOW_RED to BrandIdentity(
        light = IdentityColors(
            primary = Color(0xFFB3261E), onPrimary = White,
            secondary = Color(0xFFA8563C),
            background = Color(0xFFFAF2E3), surface = Color(0xFFFFFDF7),
            onSurface = ArtisanInk,
            surfaceVariant = Color(0xFFF3E5C6), onSurfaceVariant = Color(0xFF8A6A52),
            outline = Color(0xFFDEC9A4)
        ),
        dark = IdentityColors(
            primary = Color(0xFFFF8A80), onPrimary = Color(0xFF5F1410),
            secondary = Color(0xFFE8A08C),
            background = Color(0xFF221407), surface = Color(0xFF2E1B0B),
            onSurface = Color(0xFFF7E8CE),
            surfaceVariant = Color(0xFF402A12), onSurfaceVariant = Color(0xFFC8A97E),
            outline = Color(0xFF6E4E26)
        ),
        exactLight = rainbowRedLight, exactDark = rainbowRedDark
    ),
    AppTheme.RAINBOW_ORANGE to BrandIdentity(
        light = IdentityColors(
            primary = Color(0xFFBC5700), onPrimary = White,
            secondary = Color(0xFFA86E0A),
            background = Color(0xFFFAF2E3), surface = Color(0xFFFFFDF7),
            onSurface = ArtisanInk,
            surfaceVariant = Color(0xFFF3E5C6), onSurfaceVariant = Color(0xFF8A6A52),
            outline = Color(0xFFDEC9A4)
        ),
        dark = IdentityColors(
            primary = Color(0xFFF5A54A), onPrimary = Color(0xFF4A2600),
            secondary = Color(0xFFF2C063),
            background = Color(0xFF221407), surface = Color(0xFF2E1B0B),
            onSurface = Color(0xFFF7E8CE),
            surfaceVariant = Color(0xFF402A12), onSurfaceVariant = Color(0xFFC8A97E),
            outline = Color(0xFF6E4E26)
        ),
        exactLight = rainbowOrangeLight, exactDark = rainbowOrangeDark
    ),
    AppTheme.RAINBOW_YELLOW to BrandIdentity(
        light = IdentityColors(
            primary = Color(0xFFA88400), onPrimary = Color(0xFF2E2300),
            secondary = Color(0xFFC07F13),
            background = Color(0xFFFAF2E3), surface = Color(0xFFFFFDF7),
            onSurface = ArtisanInk,
            surfaceVariant = Color(0xFFF3E5C6), onSurfaceVariant = Color(0xFF8A6A52),
            outline = Color(0xFFDEC9A4)
        ),
        dark = IdentityColors(
            primary = Color(0xFFF2C618), onPrimary = Color(0xFF3A3000),
            secondary = Color(0xFFFFD94D),
            background = Color(0xFF221407), surface = Color(0xFF2E1B0B),
            onSurface = Color(0xFFF7E8CE),
            surfaceVariant = Color(0xFF402A12), onSurfaceVariant = Color(0xFFC8A97E),
            outline = Color(0xFF6E4E26)
        ),
        exactLight = rainbowYellowLight, exactDark = rainbowYellowDark
    ),
    AppTheme.RAINBOW_GREEN to BrandIdentity(
        light = IdentityColors(
            primary = Color(0xFF2E7D32), onPrimary = White,
            secondary = Color(0xFF4E7A27),
            background = Color(0xFFFAF2E3), surface = Color(0xFFFFFDF7),
            onSurface = ArtisanInk,
            surfaceVariant = Color(0xFFF3E5C6), onSurfaceVariant = Color(0xFF8A6A52),
            outline = Color(0xFFDEC9A4)
        ),
        dark = IdentityColors(
            primary = Color(0xFF6FCF7E), onPrimary = Color(0xFF0B3814),
            secondary = Color(0xFFA5D68A),
            background = Color(0xFF221407), surface = Color(0xFF2E1B0B),
            onSurface = Color(0xFFF7E8CE),
            surfaceVariant = Color(0xFF402A12), onSurfaceVariant = Color(0xFFC8A97E),
            outline = Color(0xFF6E4E26)
        ),
        exactLight = rainbowGreenLight, exactDark = rainbowGreenDark
    ),
    AppTheme.RAINBOW_BLUE to BrandIdentity(
        light = IdentityColors(
            primary = Color(0xFF1565C0), onPrimary = White,
            secondary = Color(0xFF3D7EA6),
            background = Color(0xFFFAF2E3), surface = Color(0xFFFFFDF7),
            onSurface = ArtisanInk,
            surfaceVariant = Color(0xFFF3E5C6), onSurfaceVariant = Color(0xFF8A6A52),
            outline = Color(0xFFDEC9A4)
        ),
        dark = IdentityColors(
            primary = Color(0xFF82B4F5), onPrimary = Color(0xFF0B2C52),
            secondary = Color(0xFF8FC1D9),
            background = Color(0xFF221407), surface = Color(0xFF2E1B0B),
            onSurface = Color(0xFFF7E8CE),
            surfaceVariant = Color(0xFF402A12), onSurfaceVariant = Color(0xFFC8A97E),
            outline = Color(0xFF6E4E26)
        ),
        exactLight = rainbowBlueLight, exactDark = rainbowBlueDark
    ),
    AppTheme.RAINBOW_INDIGO to BrandIdentity(
        light = IdentityColors(
            primary = Color(0xFF3949AB), onPrimary = White,
            secondary = Color(0xFF4A5AA8),
            background = Color(0xFFFAF2E3), surface = Color(0xFFFFFDF7),
            onSurface = ArtisanInk,
            surfaceVariant = Color(0xFFF3E5C6), onSurfaceVariant = Color(0xFF8A6A52),
            outline = Color(0xFFDEC9A4)
        ),
        dark = IdentityColors(
            primary = Color(0xFF9FA8DA), onPrimary = Color(0xFF131B4D),
            secondary = Color(0xFFB3BCE8),
            background = Color(0xFF221407), surface = Color(0xFF2E1B0B),
            onSurface = Color(0xFFF7E8CE),
            surfaceVariant = Color(0xFF402A12), onSurfaceVariant = Color(0xFFC8A97E),
            outline = Color(0xFF6E4E26)
        ),
        exactLight = rainbowIndigoLight, exactDark = rainbowIndigoDark
    ),
    AppTheme.RAINBOW_VIOLET to BrandIdentity(
        light = IdentityColors(
            primary = Color(0xFF7B1FA2), onPrimary = White,
            secondary = Color(0xFF8A3CA8),
            background = Color(0xFFFAF2E3), surface = Color(0xFFFFFDF7),
            onSurface = ArtisanInk,
            surfaceVariant = Color(0xFFF3E5C6), onSurfaceVariant = Color(0xFF8A6A52),
            outline = Color(0xFFDEC9A4)
        ),
        dark = IdentityColors(
            primary = Color(0xFFCE93D8), onPrimary = Color(0xFF35094A),
            secondary = Color(0xFFE1A8EC),
            background = Color(0xFF221407), surface = Color(0xFF2E1B0B),
            onSurface = Color(0xFFF7E8CE),
            surfaceVariant = Color(0xFF402A12), onSurfaceVariant = Color(0xFFC8A97E),
            outline = Color(0xFF6E4E26)
        ),
        exactLight = rainbowVioletLight, exactDark = rainbowVioletDark
    )
)

// Typography lives in Type.kt (Thmanyah Serif Display only, the v4 scale)
// and the shape scale in Shape.kt.

// ---------------------------------------------------------------- Locals

/** The active visual identity — a few components read it for gradient accents. */
val LocalAppTheme = staticCompositionLocalOf { AppTheme.WARM_ARTISAN }

/** The resolved light/dark boolean (after ThemeMode is applied) — used by theme previews. */
val LocalDarkTheme = staticCompositionLocalOf { false }

/**
 * The scheme lookup: returns the identity's exact scheme for the mode
 * (the artisan schemes for the base identity, the hue-derived copies
 * for a rainbow accent), falling back to the artisan scheme of the
 * mode if an identity ever lacked an exact scheme.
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
