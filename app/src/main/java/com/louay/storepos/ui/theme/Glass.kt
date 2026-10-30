package com.louay.storepos.ui.theme

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.hazeChild
import dev.chrisbanes.haze.materials.CupertinoMaterials
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi

/**
 * Frosted-glass plumbing, built on Haze 1.1.1 (pinned — see build.gradle):
 * the app backdrop is registered once as the blur SOURCE via [Modifier.haze];
 * bars/sheets/drawer opt into being glass CHILDREN via [glassSurface], which
 * renders CupertinoMaterials.ultraThin over the live backdrop.
 *
 * v1.9: the glass COMPOSITION is universal — every one of the eight brand
 * identities renders over its own tinted backdrop and frosts its chrome the
 * same way; the identity changes only the colors the backdrop and the
 * materials derive from. On Android < 12 Haze itself degrades to
 * tint-without-blur; the translucent fallback color below keeps the look
 * coherent there too.
 */
val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }

/** Translucent surface color used when real blur is unavailable (pre-S or Haze off). */
@Composable
fun glassFallbackColor(): Color {
    val dark = LocalDarkTheme.current
    return if (dark) MaterialTheme.colorScheme.surface.copy(alpha = 0.82f)
    else MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
}

/**
 * Makes the element a frosted-glass surface: real backdrop blur clipped to
 * [shape] when a Haze state is in scope (it always is, at the app root),
 * the translucent fallback color otherwise.
 */
@OptIn(ExperimentalHazeApi::class, ExperimentalHazeMaterialsApi::class)
@Composable
fun Modifier.glassSurface(shape: Shape): Modifier {
    val state = LocalHazeState.current
    val fallback = glassFallbackColor()
    val surface = MaterialTheme.colorScheme.surface
    return if (state != null) {
        this
            .clip(shape)
            .hazeChild(
                state = state,
                shape = shape,
                style = CupertinoMaterials.ultraThin(surface)
            )
    } else {
        this.clip(shape).background(fallback, shape)
    }
}

/** True while glass treatments apply (a Haze state is in scope). */
@Composable
fun isGlassTheme(): Boolean = LocalHazeState.current != null

/**
 * The identity backdrop: a soft gradient world built from the ACTIVE
 * identity's own colors — its background washed with hints of its primary
 * and secondary; for INSTAGRAM, the signature five-stop gradient itself,
 * washed toward the background so text stays readable over it. A slow
 * 24s drift cross-fades behind all content (one alpha blend of an
 * already-composited layer — it never enters the POS scrolling path).
 * Registered as the Haze blur source; rendered once at the app root.
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
fun GlassBackdrop(state: HazeState, modifier: Modifier = Modifier) {
    val dark = LocalDarkTheme.current
    // 1.4-dev.7: the 24s drift is motion — the owner's master switch
    // freezes the backdrop to its single static gradient, no exceptions.
    val animationsOn = com.louay.storepos.ui.components.LocalAnimationsEnabled.current
    val identity = BrandIdentities.getValue(LocalAppTheme.current)
    val base = if (dark) identity.dark else identity.light
    val transition = rememberInfiniteTransition(label = "glassBackdrop")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(24000), RepeatMode.Reverse),
        label = "glassDrift"
    )
    val wash = if (dark) 0.66f else 0.55f
    val colors = identity.gradient?.map { mixColors(it, base.background, wash) }
        ?: listOf(
            base.background,
            mixColors(base.background, base.primary, 0.10f),
            mixColors(base.background, base.secondary, 0.08f),
            base.background
        )
    Box(modifier.haze(state)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(colors))
        )
        if (animationsOn) {
            Box(
                Modifier
                    .fillMaxSize()
                    .alpha(drift)
                    .background(Brush.linearGradient(colors.reversed()))
            )
        }
    }
}
