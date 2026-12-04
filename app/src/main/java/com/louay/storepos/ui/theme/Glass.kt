package com.louay.storepos.ui.theme

import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider

/**
 * The identity backdrop: a soft gradient world built from the ACTIVE
 * identity's own colors — its background washed with hints of its primary
 * and secondary. A slow 24s drift cross-fades behind all content (one
 * alpha blend of an already-composited layer — it never enters the POS
 * scrolling path). Rendered once at the app root.
 */
@Composable
fun GlassBackdrop(modifier: Modifier = Modifier) {
    val dark = LocalDarkTheme.current
    // 1.4-dev.7: the 24s drift is motion — the owner's master switch
    // freezes the backdrop to its single static gradient, no exceptions.
    val animationsOn = com.louay.storepos.ui.designsystem.LocalAnimationsEnabled.current
    val identity = BrandIdentities.getValue(LocalAppTheme.current)
    val base = if (dark) identity.dark else identity.light
    val transition = rememberInfiniteTransition(label = "glassBackdrop")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(24000), RepeatMode.Reverse),
        label = "glassDrift"
    )
    val colors = listOf(
        base.background,
        mixColors(base.background, base.primary, 0.10f),
        mixColors(base.background, base.secondary, 0.08f),
        base.background
    )
    Box(modifier) {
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

/**
 * GPU-accelerated backdrop blur (Android 12+ / API 31+ RenderEffect).
 * Safely no-ops on Android 8-11 or when [radius] <= 0dp so scrolling and
 * older devices stay 100% jank-free (v2.2 Luxury Frosted Glass).
 */
fun Modifier.conditionalBlur(radius: Dp): Modifier =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && radius > 0.dp) {
        this.blur(radius)
    } else {
        this
    }

/**
 * Multi-layer frosted glass surface with diagonal specular sheen and a
 * luminous 1dp top-edge catchlight border (v2.2 Luxury Frosted Glass).
 * Adapts automatically between obsidian dark glass and alabaster light glass.
 */
fun Modifier.luxuryGlassSurface(
    shape: Shape,
    elevated: Boolean = false
): Modifier = composed {
    val dark = LocalDarkTheme.current
    val surface = MaterialTheme.colorScheme.surface
    val primary = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.outlineVariant

    val baseAlpha = when {
        dark && elevated -> 0.86f
        dark -> 0.90f
        elevated -> 0.92f
        else -> 0.95f
    }

    val sheenBrush = if (dark) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = if (elevated) 0.10f else 0.06f),
                primary.copy(alpha = if (elevated) 0.04f else 0.02f),
                Color.Transparent
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = if (elevated) 0.72f else 0.50f),
                Color.Transparent
            )
        )
    }

    val rimBrush = if (dark) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = if (elevated) 0.24f else 0.15f),
                primary.copy(alpha = if (elevated) 0.16f else 0.09f),
                outline.copy(alpha = 0.45f)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.92f),
                outline.copy(alpha = 0.65f)
            )
        )
    }

    this
        .clip(shape)
        .background(surface.copy(alpha = baseAlpha))
        .background(sheenBrush)
        .border(1.dp, rimBrush, shape)
}

/**
 * Enables native OS-level live Gaussian blur behind Dialog & ModalBottomSheet
 * windows on Android 12+ (API 31+) via WindowManager.FLAG_BLUR_BEHIND.
 * Falls back gracefully to standard dimmed scrim on Android 8-11 (v2.2).
 */
@Composable
fun ApplyWindowBlurEffect(blurRadiusPx: Int = 38) {
    val view = LocalView.current
    DisposableEffect(view, blurRadiusPx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val window = (view.parent as? DialogWindowProvider)?.window
                if (window != null) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    val lp = window.attributes
                    lp.blurBehindRadius = blurRadiusPx
                    window.attributes = lp
                }
            }
        }
        onDispose { }
    }
}
