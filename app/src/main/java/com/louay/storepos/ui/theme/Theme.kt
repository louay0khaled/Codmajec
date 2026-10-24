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
 * Design system v3 — «فخامة هادئة» (Quiet Luxury, spec 2026-10-24): the
 * EIGHT brand identities stay exactly as they were (ONE data record each —
 * [BrandIdentity]: a light palette + a dark palette + an optional
 * signature gradient — feeding ONE scheme builder, [schemeFor]; the
 * light/dark mode stays orthogonal). What v3 changes is everything the
 * identities FEED: composition now consumes the full Material color-role
 * set — the tonal surface tiers (surfaceContainerLow…Highest), inverse
 * roles for the deliberately dark elements (floating bars, balance
 * heroes, the drawer brand block) — plus the Tajawal type system
 * (Type.kt) and the v3 shape scale (Shape.kt). Identities still change
 * COLORS, never layout; the 450ms color crossfade on identity/mode
 * switches is kept.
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

/** apple.com accent (design study 2026-10-22) — now the APPLE identity's primary. */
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
 * A brand identity: its day palette, its night palette, and — for Instagram
 * only — the signature gradient used as backdrop / brand accents.
 * Containers and other derived roles are computed by [schemeFor], so adding
 * a ninth identity one day is a data edit, not a code fork.
 */
data class BrandIdentity(
    val light: IdentityColors,
    val dark: IdentityColors,
    val gradient: List<Color>? = null
)

/** Per-channel linear blend: [f] = 0 → [a], 1 → [b]. */
fun mixColors(a: Color, b: Color, f: Float): Color = Color(
    red = a.red + (b.red - a.red) * f,
    green = a.green + (b.green - a.green) * f,
    blue = a.blue + (b.blue - a.blue) * f,
    alpha = a.alpha + (b.alpha - a.alpha) * f
)

val BrandIdentities: Map<AppTheme, BrandIdentity> = mapOf(
    // Apple — the flagship language this design system was rebuilt around in
    // v1.8: #F5F5F7 day world, white cards, #0071E3; night is iOS dark
    // (true black, #1C1C1E cards, #2997FF).
    AppTheme.APPLE to BrandIdentity(
        light = IdentityColors(
            primary = AppleBlue, onPrimary = Color.White,
            secondary = Color(0xFF6E6E73),
            background = Color(0xFFF5F5F7), surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF1D1D1F),
            surfaceVariant = Color(0xFFEDEDF0), onSurfaceVariant = Color(0xFF6E6E73),
            outline = Color(0xFFE8E8ED)
        ),
        dark = IdentityColors(
            primary = AppleBlueDark, onPrimary = Color(0xFF001A33),
            secondary = Color(0xFFAEAEB2),
            background = Color(0xFF000000), surface = Color(0xFF1C1C1E),
            onSurface = Color(0xFFF5F5F7),
            surfaceVariant = Color(0xFF2C2C2E), onSurfaceVariant = Color(0xFFAEAEB2),
            outline = Color(0xFF38383A)
        )
    ),
    // WhatsApp — the modern WA green #00A884; day sits on the classic chat
    // beige #ECE5DD, night is WA dark (#0B141A world, #111B21 panels).
    AppTheme.WHATSAPP to BrandIdentity(
        light = IdentityColors(
            primary = Color(0xFF00A884), onPrimary = Color.White,
            secondary = Color(0xFF128C7E),
            background = Color(0xFFECE5DD), surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF111B21),
            surfaceVariant = Color(0xFFE7DFD3), onSurfaceVariant = Color(0xFF667781),
            outline = Color(0xFFDCD4C6)
        ),
        dark = IdentityColors(
            primary = Color(0xFF00A884), onPrimary = Color.White,
            secondary = Color(0xFF25D366),
            background = Color(0xFF0B141A), surface = Color(0xFF111B21),
            onSurface = Color(0xFFE9EDEF),
            surfaceVariant = Color(0xFF1F2C34), onSurfaceVariant = Color(0xFF8696A0),
            outline = Color(0xFF222D34)
        )
    ),
    // Telegram — the messenger blue #229ED9 (brightened to #2AABEE at night);
    // night is Telegram dark (#0E1621 world, #17212B panels).
    AppTheme.TELEGRAM to BrandIdentity(
        light = IdentityColors(
            primary = Color(0xFF229ED9), onPrimary = Color.White,
            secondary = Color(0xFF1B7FB8),
            background = Color(0xFFF4F4F5), surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF1C1C1E),
            surfaceVariant = Color(0xFFEDEEF0), onSurfaceVariant = Color(0xFF707579),
            outline = Color(0xFFE3E5E8)
        ),
        dark = IdentityColors(
            primary = Color(0xFF2AABEE), onPrimary = Color.White,
            secondary = Color(0xFF229ED9),
            background = Color(0xFF0E1621), surface = Color(0xFF17212B),
            onSurface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFF1E2C3A), onSurfaceVariant = Color(0xFF7F91A4),
            outline = Color(0xFF243340)
        )
    ),
    // Spotify — the green #1DB954 always carries BLACK text (Spotify's own
    // button treatment); night is Spotify's #121212 with #282828 panels.
    AppTheme.SPOTIFY to BrandIdentity(
        light = IdentityColors(
            primary = Color(0xFF1DB954), onPrimary = Color(0xFF000000),
            secondary = Color(0xFF191414),
            background = Color(0xFFFAFAFA), surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF191414),
            surfaceVariant = Color(0xFFEDEDED), onSurfaceVariant = Color(0xFF616161),
            outline = Color(0xFFE0E0E0)
        ),
        dark = IdentityColors(
            primary = Color(0xFF1DB954), onPrimary = Color(0xFF000000),
            secondary = Color(0xFFB3B3B3),
            background = Color(0xFF121212), surface = Color(0xFF1E1E1E),
            onSurface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFF282828), onSurfaceVariant = Color(0xFFB3B3B3),
            outline = Color(0xFF333333)
        )
    ),
    // Netflix — the red #E50914; night is Netflix's #141414 cinema black.
    AppTheme.NETFLIX to BrandIdentity(
        light = IdentityColors(
            primary = Color(0xFFE50914), onPrimary = Color.White,
            secondary = Color(0xFF564D4D),
            background = Color(0xFFFAFAFA), surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF141414),
            surfaceVariant = Color(0xFFECECEC), onSurfaceVariant = Color(0xFF6B6B6B),
            outline = Color(0xFFE0E0E0)
        ),
        dark = IdentityColors(
            primary = Color(0xFFE50914), onPrimary = Color.White,
            secondary = Color(0xFFB3B3B3),
            background = Color(0xFF141414), surface = Color(0xFF1F1F1F),
            onSurface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFF2A2A2A), onSurfaceVariant = Color(0xFFB3B3B3),
            outline = Color(0xFF333333)
        )
    ),
    // Instagram — the gradient identity: solids ride on the gradient's
    // magenta heart #D62976 (lifted at night), and the signature five-stop
    // gradient drives the backdrop and brand accents (see Glass/Components).
    AppTheme.INSTAGRAM to BrandIdentity(
        light = IdentityColors(
            primary = Color(0xFFD62976), onPrimary = Color.White,
            secondary = Color(0xFF962FBF),
            background = Color(0xFFFFFFFF), surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF262626),
            surfaceVariant = Color(0xFFF2F2F2), onSurfaceVariant = Color(0xFF737373),
            outline = Color(0xFFDBDBDB)
        ),
        dark = IdentityColors(
            primary = Color(0xFFE94F7A), onPrimary = Color.White,
            secondary = Color(0xFFA239CA),
            background = Color(0xFF000000), surface = Color(0xFF121212),
            onSurface = Color(0xFFF5F5F5),
            surfaceVariant = Color(0xFF1F1F1F), onSurfaceVariant = Color(0xFFA8A8A8),
            outline = Color(0xFF262626)
        ),
        gradient = listOf(
            Color(0xFFFEDA75), Color(0xFFFA7E1E), Color(0xFFD62976),
            Color(0xFF962FBF), Color(0xFF4F5BD5)
        )
    ),
    // X — black-and-white minimalism with the #1D9BF0 blue as the only accent:
    // day buttons are X black; at night (lights-out black) they invert to
    // white with black text, exactly like X's own dark UI.
    AppTheme.X_TWITTER to BrandIdentity(
        light = IdentityColors(
            primary = Color(0xFF0F1419), onPrimary = Color.White,
            secondary = Color(0xFF1D9BF0),
            background = Color(0xFFFFFFFF), surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF0F1419),
            surfaceVariant = Color(0xFFEFF3F4), onSurfaceVariant = Color(0xFF536471),
            outline = Color(0xFFCFD9DE)
        ),
        dark = IdentityColors(
            primary = Color(0xFFEFF3F4), onPrimary = Color(0xFF000000),
            secondary = Color(0xFF1D9BF0),
            background = Color(0xFF000000), surface = Color(0xFF1C1E22),
            onSurface = Color(0xFFE7E9EA),
            surfaceVariant = Color(0xFF26282C), onSurfaceVariant = Color(0xFF71767B),
            outline = Color(0xFF2F3336)
        )
    ),
    // YouTube — the red #FF0000 (lifted to #FF4E45 at night for legibility
    // on YT's #0F0F0F dark, the same lift YouTube itself applies).
    AppTheme.YOUTUBE to BrandIdentity(
        light = IdentityColors(
            primary = Color(0xFFFF0000), onPrimary = Color.White,
            secondary = Color(0xFF606060),
            background = Color(0xFFFFFFFF), surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF0F0F0F),
            surfaceVariant = Color(0xFFF2F2F2), onSurfaceVariant = Color(0xFF606060),
            outline = Color(0xFFE5E5E5)
        ),
        dark = IdentityColors(
            primary = Color(0xFFFF4E45), onPrimary = Color.White,
            secondary = Color(0xFFAAAAAA),
            background = Color(0xFF0F0F0F), surface = Color(0xFF212121),
            onSurface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFF272727), onSurfaceVariant = Color(0xFFAAAAAA),
            outline = Color(0xFF303030)
        )
    )
)

// Typography lives in Type.kt (Tajawal, the v3 Expressive scale) and the
// shape scale in Shape.kt — both shared by every identity.

// ---------------------------------------------------------------- Locals

/** The active visual identity — a few components read it for gradient accents. */
val LocalAppTheme = staticCompositionLocalOf { AppTheme.APPLE }

/** The resolved light/dark boolean (after ThemeMode is applied) — used by theme previews. */
val LocalDarkTheme = staticCompositionLocalOf { false }

/**
 * THE scheme builder: one identity palette → a full Material3 scheme.
 * Containers are blends of the identity's own colors (primary washed toward
 * the surface), so every identity — present or future — gets coherent
 * container/on-container pairs from its nine recorded colors alone.
 */
private fun schemeFor(theme: AppTheme, dark: Boolean): ColorScheme {
    val identity = BrandIdentities.getValue(theme)
    val c = if (dark) identity.dark else identity.light
    val primaryContainer = mixColors(c.primary, c.surface, if (dark) 0.62f else 0.86f)
    val onPrimaryContainer = mixColors(c.primary, c.onSurface, if (dark) 0.22f else 0.55f)
    val error = if (dark) Color(0xFFFF6961) else Color(0xFFC62828)
    val onError = if (dark) Color(0xFF330A08) else Color.White
    val errorContainer = mixColors(error, c.surface, if (dark) 0.68f else 0.88f)
    val onErrorContainer = mixColors(error, c.onSurface, if (dark) 0.25f else 0.45f)
    // v3 tonal tiers: a five-step ladder derived ONLY from the identity's
    // own background/surface/surfaceVariant, so every identity gets the
    // spec's surface → containerLow → container → containerHigh layering
    // without a single hand-tuned color. Light identities sit their world
    // on a tinted background with white at the top of the ladder; dark
    // identities climb from the background toward the panel color.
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
    // Inverse roles power the deliberately dark elements (floating bars,
    // balance heroes, the drawer brand block): the identity's own ink and
    // paper, swapped.
    val inverseSurface = c.onSurface
    val inverseOnSurface = c.surface
    val inversePrimary = mixColors(c.primary, c.surface, if (dark) 0.25f else 0.15f)
    return if (dark) {
        darkColorScheme(
            primary = c.primary,
            onPrimary = c.onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = c.secondary,
            onSecondary = c.background,
            secondaryContainer = c.surfaceVariant,
            onSecondaryContainer = c.onSurface,
            tertiary = c.secondary,
            onTertiary = c.background,
            tertiaryContainer = c.surfaceVariant,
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
            outlineVariant = c.surfaceVariant,
            scrim = Color.Black,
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
            onSecondary = Color.White,
            secondaryContainer = c.surfaceVariant,
            onSecondaryContainer = c.onSurface,
            tertiary = c.secondary,
            onTertiary = Color.White,
            tertiaryContainer = c.surfaceVariant,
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
            outlineVariant = mixColors(c.outline, c.surface, 0.4f),
            scrim = Color.Black,
            error = error,
            onError = onError,
            errorContainer = errorContainer,
            onErrorContainer = onErrorContainer
        )
    }
}

@Composable
fun StorePosTheme(
    appTheme: AppTheme = AppTheme.APPLE,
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
