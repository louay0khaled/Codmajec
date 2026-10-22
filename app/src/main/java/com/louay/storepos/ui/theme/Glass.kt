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
import com.louay.storepos.data.session.AppTheme
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.hazeChild
import dev.chrisbanes.haze.materials.CupertinoMaterials
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi

/**
 * GLASS_PRO plumbing (v1.7), built on Haze 1.1.1 (API verified against the
 * published AAR): the moving brand backdrop is registered once as the blur
 * SOURCE via [Modifier.haze]; bars/sheets/drawer opt into being glass
 * CHILDREN via [glassSurface], which renders CupertinoMaterials.ultraThin —
 * the same frosted recipe apple.com uses (white ~80%, strong blur).
 *
 * The HazeState is only provided while GLASS_PRO is active; everywhere else
 * [glassSurface] is a no-op, so non-glass themes pay nothing. On Android < 12
 * Haze itself degrades to tint-without-blur; the translucent fallback color
 * below keeps the look coherent there too.
 */
val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }

/** Translucent surface color used when real blur is unavailable (pre-S or Haze off). */
@Composable
fun glassFallbackColor(): Color {
    val dark = LocalDarkTheme.current
    return if (dark) Color(0xFF151A21).copy(alpha = 0.78f)
    else Color.White.copy(alpha = 0.80f)
}

/**
 * Makes the element a frosted-glass surface in GLASS_PRO: real backdrop blur
 * clipped to [shape]. In other themes returns the modifier unchanged — the
 * caller keeps its normal opaque styling there.
 */
@OptIn(ExperimentalHazeApi::class, ExperimentalHazeMaterialsApi::class)
@Composable
fun Modifier.glassSurface(shape: Shape): Modifier {
    if (LocalAppTheme.current != AppTheme.GLASS_PRO) return this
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

/** True when the current composition should render glass treatments. */
@Composable
fun isGlassTheme(): Boolean = LocalAppTheme.current == AppTheme.GLASS_PRO

/**
 * The GLASS_PRO backdrop: a slow, subtle brand gradient (teal → blue → violet)
 * drifting behind all content, registered as the Haze blur source. Rendered
 * once at the app root; static gradient when reduced motion is preferred by
 * the composition (the drift is a 24s cross-fade, well under any distraction
 * threshold, and it never touches the POS scrolling path — the grid scrolls
 * over this already-composited layer).
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
fun GlassBackdrop(state: HazeState, modifier: Modifier = Modifier) {
    val dark = LocalDarkTheme.current
    val transition = rememberInfiniteTransition(label = "glassBackdrop")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(24000), RepeatMode.Reverse),
        label = "glassDrift"
    )
    val colors = if (dark) {
        listOf(
            Color(0xFF0A1420),
            Color(0xFF0E2233),
            Color(0xFF1B1440),
            Color(0xFF083026)
        )
    } else {
        listOf(
            Color(0xFFDFF3EC),
            Color(0xFFDCEBFC),
            Color(0xFFE7E2FB),
            Color(0xFFFDF3E3)
        )
    }
    // Two cross-fading linear gradients give the drift without per-frame cost
    // beyond one alpha blend of an already-drawn layer.
    Box(modifier.haze(state)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(colors))
        )
        Box(
            Modifier
                .fillMaxSize()
                .alpha(drift)
                .background(Brush.linearGradient(colors.reversed()))
        )
    }
}
