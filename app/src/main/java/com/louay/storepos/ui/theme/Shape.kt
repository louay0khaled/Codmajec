package com.louay.storepos.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * Design v3 shape scale — «فخامة هادئة» (spec 2026-10-24): corner
 * contrast does the talking. Big containers are generously round
 * (cards 24dp), tiles sit one step in (20dp), inner elements tighten
 * (medium 16dp, small 12dp), and buttons/chips are full pills
 * (CircleShape at the call site). Sheets take 28dp top corners via the
 * shared AppSheet wrapper. No heavy shadows anywhere — depth is tonal.
 */
val StorePosShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)
