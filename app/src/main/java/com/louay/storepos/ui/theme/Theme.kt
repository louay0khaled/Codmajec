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
import androidx.compose.ui.graphics.luminance
import com.louay.storepos.data.session.AppTheme

/**
 * Design system v4 — «دافئ حرفي» (Warm Artisan, spec 2026-10-24).
 *
 * The flagship identity is [AppTheme.WARM_ARTISAN]: the owner-chosen
 * direction F — cream/sand world, terracotta + amber, deep-earth bars —
 * recorded EXACTLY from spec §1 (its light and dark schemes are literal,
 * not derived: [artisanLightScheme] / [artisanDarkScheme]).
 *
 * The eight brand identities survive INSIDE the warm language (§9): each
 * keeps its brand primary/secondary seeds, but every surface is re-recorded
 * as a warm cream (light) or warm chocolate (dark) tinted toward the brand
 * hue, and [schemeFor] derives the F role structure from them — peach
 * containers, a deep-earth inverse bar deepened from the brand primary,
 * an amber-analog secondary container, the warm brick error. Identities
 * change COLORS, never layout or form; the 450ms color crossfade on
 * identity/mode switches is kept.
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

/** apple.com accent (design study 2026-10-22) — the APPLE identity's primary seed. */
val AppleBlue = Color(0xFF0071E3)
val AppleBlueDark = Color(0xFF2997FF)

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
 * A brand identity: its day palette, its night palette, an optional
 * signature gradient (Instagram), and — for the flagship WARM_ARTISAN
 * only — the EXACT spec schemes, which [schemeFor] returns verbatim
 * instead of deriving roles from the nine recorded colors.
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
    // Warm Artisan — the flagship. The record mirrors §1's seed roles (the
    // backdrop/pickers read it); the schemes themselves are the exact ones.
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
    // Apple — blue seed on the quietest warm neutral: barely-tinted cream
    // by day, warm charcoal-chocolate by night.
    AppTheme.APPLE to BrandIdentity(
        light = IdentityColors(
            primary = AppleBlue, onPrimary = Color.White,
            secondary = Color(0xFF6E6E73),
            background = Color(0xFFF6F3EC), surface = Color(0xFFFFFEF9),
            onSurface = Color(0xFF2B2118),
            surfaceVariant = Color(0xFFEDEAE1), onSurfaceVariant = Color(0xFF7A6A58),
            outline = Color(0xFFDDD5C4)
        ),
        dark = IdentityColors(
            primary = AppleBlueDark, onPrimary = Color(0xFF001A33),
            secondary = Color(0xFFAEAEB2),
            background = Color(0xFF1D1710), surface = Color(0xFF2A211A),
            onSurface = Color(0xFFF5EDE0),
            surfaceVariant = Color(0xFF3A2E22), onSurfaceVariant = Color(0xFFB8A88F),
            outline = Color(0xFF4A3B28)
        )
    ),
    // WhatsApp — the green seed; its classic chat beige was already warm,
    // now a proper cream; night is chocolate deepened toward green.
    AppTheme.WHATSAPP to BrandIdentity(
        light = IdentityColors(
            primary = Color(0xFF00A884), onPrimary = Color.White,
            secondary = Color(0xFF128C7E),
            background = Color(0xFFF3EDE0), surface = Color(0xFFFFFCF4),
            onSurface = Color(0xFF241C14),
            surfaceVariant = Color(0xFFE9E0CC), onSurfaceVariant = Color(0xFF6E6151),
            outline = Color(0xFFDCD0B8)
        ),
        dark = IdentityColors(
            primary = Color(0xFF00A884), onPrimary = Color.White,
            secondary = Color(0xFF25D366),
            background = Color(0xFF171309), surface = Color(0xFF241C11),
            onSurface = Color(0xFFEFE7D6),
            surfaceVariant = Color(0xFF33291A), onSurfaceVariant = Color(0xFFA79B82),
            outline = Color(0xFF403420)
        )
    ),
    // Telegram — sky-blue seed on warm paper; night chocolate toward blue.
    AppTheme.TELEGRAM to BrandIdentity(
        light = IdentityColors(
            primary = Color(0xFF229ED9), onPrimary = Color.White,
            secondary = Color(0xFF1B7FB8),
            background = Color(0xFFF5F1E8), surface = Color(0xFFFFFEF9),
            onSurface = Color(0xFF2A211A),
            surfaceVariant = Color(0xFFEAE6DA), onSurfaceVariant = Color(0xFF776A58),
            outline = Color(0xFFDCD4C0)
        ),
        dark = IdentityColors(
            primary = Color(0xFF2AABEE), onPrimary = Color.White,
            secondary = Color(0xFF229ED9),
            background = Color(0xFF16130E), surface = Color(0xFF231C12),
            onSurface = Color(0xFFF2EADA),
            surfaceVariant = Color(0xFF312619), onSurfaceVariant = Color(0xFFA99C85),
            outline = Color(0xFF3E3018)
        )
    ),
    // Spotify — green seed (black text, Spotify's own treatment) on warm
    // paper; night warm near-black chocolate.
    AppTheme.SPOTIFY to BrandIdentity(
        light = IdentityColors(
            primary = Color(0xFF1DB954), onPrimary = Color(0xFF000000),
            secondary = Color(0xFF191414),
            background = Color(0xFFF6F2E9), surface = Color(0xFFFFFEFA),
            onSurface = Color(0xFF241D15),
            surfaceVariant = Color(0xFFECE8DC), onSurfaceVariant = Color(0xFF766A55),
            outline = Color(0xFFDED5C2)
        ),
        dark = IdentityColors(
            primary = Color(0xFF1DB954), onPrimary = Color(0xFF000000),
            secondary = Color(0xFFB3B3B3),
            background = Color(0xFF171310), surface = Color(0xFF251E16),
            onSurface = Color(0xFFF4EEE1),
            surfaceVariant = Color(0xFF342A1E), onSurfaceVariant = Color(0xFFAEA189),
            outline = Color(0xFF42351F)
        )
    ),
    // Netflix — red seed on warm blush-cream; night chocolate toward red.
    AppTheme.NETFLIX to BrandIdentity(
        light = IdentityColors(
            primary = Color(0xFFE50914), onPrimary = Color.White,
            secondary = Color(0xFF564D4D),
            background = Color(0xFFF7F1E9), surface = Color(0xFFFFFBF5),
            onSurface = Color(0xFF2C1E16),
            surfaceVariant = Color(0xFFEFE3D6), onSurfaceVariant = Color(0xFF7D6855),
            outline = Color(0xFFE0D2BE)
        ),
        dark = IdentityColors(
            primary = Color(0xFFE50914), onPrimary = Color.White,
            secondary = Color(0xFFB3B3B3),
            background = Color(0xFF1A120C), surface = Color(0xFF291B11),
            onSurface = Color(0xFFF7EBDC),
            surfaceVariant = Color(0xFF38251A), onSurfaceVariant = Color(0xFFB49F87),
            outline = Color(0xFF463222)
        )
    ),
    // Instagram — magenta seed + the signature gradient (kept verbatim);
    // surfaces are warm rose-cream / rose-chocolate.
    AppTheme.INSTAGRAM to BrandIdentity(
        light = IdentityColors(
            primary = Color(0xFFD62976), onPrimary = Color.White,
            secondary = Color(0xFF962FBF),
            background = Color(0xFFF8F2EA), surface = Color(0xFFFFFBF5),
            onSurface = Color(0xFF2E1E1A),
            surfaceVariant = Color(0xFFF1E4D8), onSurfaceVariant = Color(0xFF80685C),
            outline = Color(0xFFE2D2C2)
        ),
        dark = IdentityColors(
            primary = Color(0xFFE94F7A), onPrimary = Color.White,
            secondary = Color(0xFFA239CA),
            background = Color(0xFF1C1210), surface = Color(0xFF2B1B16),
            onSurface = Color(0xFFF8EDE4),
            surfaceVariant = Color(0xFF3A271F), onSurfaceVariant = Color(0xFFB7A08E),
            outline = Color(0xFF4A3423)
        ),
        gradient = listOf(
            Color(0xFFFEDA75), Color(0xFFFA7E1E), Color(0xFFD62976),
            Color(0xFF962FBF), Color(0xFF4F5BD5)
        )
    ),
    // X — black seed, blue accent; day warm paper, night warm lights-out.
    // (At night the seed inverts to white, exactly like X's own dark UI.)
    AppTheme.X_TWITTER to BrandIdentity(
        light = IdentityColors(
            primary = Color(0xFF0F1419), onPrimary = Color.White,
            secondary = Color(0xFF1D9BF0),
            background = Color(0xFFF5F2EC), surface = Color(0xFFFFFEFA),
            onSurface = Color(0xFF221A12),
            surfaceVariant = Color(0xFFEBE7DC), onSurfaceVariant = Color(0xFF71624E),
            outline = Color(0xFFDAD2BF)
        ),
        dark = IdentityColors(
            primary = Color(0xFFEFF3F4), onPrimary = Color(0xFF000000),
            secondary = Color(0xFF1D9BF0),
            background = Color(0xFF16110B), surface = Color(0xFF241B11),
            onSurface = Color(0xFFF3EBDB),
            surfaceVariant = Color(0xFF332619), onSurfaceVariant = Color(0xFFAB9C80),
            outline = Color(0xFF3E3018)
        )
    ),
    // YouTube — red seed (lifted at night, as YouTube itself lifts it) on
    // warm paper / warm chocolate.
    AppTheme.YOUTUBE to BrandIdentity(
        light = IdentityColors(
            primary = Color(0xFFFF0000), onPrimary = Color.White,
            secondary = Color(0xFF606060),
            background = Color(0xFFF7F2EA), surface = Color(0xFFFFFCF6),
            onSurface = Color(0xFF2B1F16),
            surfaceVariant = Color(0xFFEEE4D4), onSurfaceVariant = Color(0xFF7C6953),
            outline = Color(0xFFDED2BC)
        ),
        dark = IdentityColors(
            primary = Color(0xFFFF4E45), onPrimary = Color.White,
            secondary = Color(0xFFAAAAAA),
            background = Color(0xFF191209), surface = Color(0xFF281B10),
            onSurface = Color(0xFFF6EBD9),
            surfaceVariant = Color(0xFF37261A), onSurfaceVariant = Color(0xFFB2A086),
            outline = Color(0xFF453118)
        )
    )
)

// Typography lives in Type.kt (Baloo display + Tajawal text, the v4 scale)
// and the shape scale in Shape.kt — both shared by every identity.

// ---------------------------------------------------------------- Locals

/** The active visual identity — a few components read it for gradient accents. */
val LocalAppTheme = staticCompositionLocalOf { AppTheme.WARM_ARTISAN }

/** The resolved light/dark boolean (after ThemeMode is applied) — used by theme previews. */
val LocalDarkTheme = staticCompositionLocalOf { false }

/** The warm dark-earth anchor every identity's deep bar is deepened toward. */
private val WarmEarthDark = Color(0xFF2A1608)

/** The warm cream every identity's light bar text / dark bar is built from. */
private val WarmCream = Color(0xFFFFF3DF)

/**
 * THE scheme builder: one identity palette → a full Material3 scheme in
 * the v4 language. The flagship returns its exact spec scheme; the brand
 * identities derive: peach primary containers washed toward the paper,
 * a warm amber-analog secondary container, the five-step warm tonal
 * ladder, a deep-earth inverse bar deepened from the brand primary (by
 * day) or warm cream (by night, mirroring §1's dark inverse), and the
 * constant warm brick error.
 */
private fun schemeFor(theme: AppTheme, dark: Boolean): ColorScheme {
    val identity = BrandIdentities.getValue(theme)
    val exact = if (dark) identity.exactDark else identity.exactLight
    if (exact != null) return exact
    val c = if (dark) identity.dark else identity.light
    val primaryContainer = mixColors(c.primary, c.surface, if (dark) 0.62f else 0.86f)
    val onPrimaryContainer = mixColors(c.primary, c.onSurface, if (dark) 0.22f else 0.55f)
    // Secondary wears its text by luminance: bright amber-analogs take the
    // warm ink, deep brand secondaries keep white — the F rule, automated.
    val onSecondary = if (c.secondary.luminance() > 0.30f) {
        mixColors(c.secondary, Color.Black, 0.74f)
    } else {
        Color.White
    }
    val secondaryContainer = mixColors(c.secondary, c.surface, if (dark) 0.66f else 0.84f)
    val onSecondaryContainer = mixColors(c.secondary, c.onSurface, if (dark) 0.25f else 0.50f)
    val tertiaryContainer = mixColors(c.secondary, c.surface, if (dark) 0.68f else 0.86f)
    val error = if (dark) Color(0xFFE88A73) else Color(0xFFB23A26)
    val onError = if (dark) Color(0xFF3A1408) else Color(0xFFFFF3EC)
    val errorContainer = mixColors(error, c.surface, if (dark) 0.68f else 0.88f)
    val onErrorContainer = mixColors(error, c.onSurface, if (dark) 0.25f else 0.45f)
    // The warm tonal ladder: derived ONLY from the identity's recorded
    // background/surface/surfaceVariant, so every identity gets the
    // cream → sand → deep-sand layering without a hand-tuned fork.
    val containerLowest: Color
    val containerLow: Color
    val container: Color
    val containerHigh: Color
    val containerHighest: Color
    if (dark) {
        containerLowest = mixColors(c.background, c.surface, 0.30f)
        containerLow = mixColors(c.background, c.surface, 0.55f)
        container = c.surface
        containerHigh = mixColors(c.surface, c.surfaceVariant, 0.5f)
        containerHighest = mixColors(c.surfaceVariant, c.onSurface, 0.06f)
    } else {
        containerLowest = c.surface
        containerLow = mixColors(c.background, c.surface, 0.45f)
        container = mixColors(c.surfaceVariant, c.surface, 0.5f)
        containerHigh = c.surfaceVariant
        containerHighest = mixColors(c.surfaceVariant, c.onSurface, 0.05f)
    }
    val surfaceDim = mixColors(c.background, c.onSurface, if (dark) 0.04f else 0.05f)
    val surfaceBright = if (dark) mixColors(c.surface, Color.White, 0.08f) else c.surface
    // Inverse roles — the deep-earth bar family: by day the brand primary
    // deepened toward warm earth (terracotta-deep for the flagship's kin),
    // by night warm cream slightly tinted, exactly §1's dark treatment.
    val inverseSurface: Color
    val inverseOnSurface: Color
    val inversePrimary: Color
    if (dark) {
        inverseSurface = mixColors(WarmCream, c.primary, 0.10f)
        inverseOnSurface = mixColors(Color(0xFF3A1E08), c.primary, 0.25f)
        inversePrimary = mixColors(c.primary, WarmEarthDark, 0.35f)
    } else {
        inverseSurface = mixColors(c.primary, WarmEarthDark, 0.45f)
        inverseOnSurface = mixColors(WarmCream, c.primary, 0.05f)
        inversePrimary = mixColors(c.primary, WarmCream, 0.45f)
    }
    return if (dark) {
        darkColorScheme(
            primary = c.primary,
            onPrimary = c.onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = c.secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = c.secondary,
            onTertiary = onSecondary,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = c.onSurface,
            background = c.background,
            onBackground = c.onSurface,
            surface = c.surface,
            onSurface = c.onSurface,
            surfaceVariant = c.surfaceVariant,
            onSurfaceVariant = c.onSurfaceVariant,
            surfaceDim = surfaceDim,
            surfaceBright = surfaceBright,
            surfaceContainerLowest = containerLowest,
            surfaceContainerLow = containerLow,
            surfaceContainer = container,
            surfaceContainerHigh = containerHigh,
            surfaceContainerHighest = containerHighest,
            inverseSurface = inverseSurface,
            inverseOnSurface = inverseOnSurface,
            inversePrimary = inversePrimary,
            surfaceTint = c.primary,
            outline = c.outline,
            outlineVariant = mixColors(c.outline, c.surface, 0.45f),
            scrim = Color(0xFF331A06),
            error = error,
            onError = onError,
            errorContainer = errorContainer,
            onErrorContainer = onErrorContainer
        )
    } else {
        lightColorScheme(
            primary = c.primary,
            onPrimary = c.onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = c.secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = c.secondary,
            onTertiary = onSecondary,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = c.onSurface,
            background = c.background,
            onBackground = c.onSurface,
            surface = c.surface,
            onSurface = c.onSurface,
            surfaceVariant = c.surfaceVariant,
            onSurfaceVariant = c.onSurfaceVariant,
            surfaceDim = surfaceDim,
            surfaceBright = surfaceBright,
            surfaceContainerLowest = containerLowest,
            surfaceContainerLow = containerLow,
            surfaceContainer = container,
            surfaceContainerHigh = containerHigh,
            surfaceContainerHighest = containerHighest,
            inverseSurface = inverseSurface,
            inverseOnSurface = inverseOnSurface,
            inversePrimary = inversePrimary,
            surfaceTint = c.primary,
            outline = c.outline,
            outlineVariant = mixColors(c.outline, c.surface, 0.45f),
            scrim = Color(0xFF331A06),
            error = error,
            onError = onError,
            errorContainer = errorContainer,
            onErrorContainer = onErrorContainer
        )
    }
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
