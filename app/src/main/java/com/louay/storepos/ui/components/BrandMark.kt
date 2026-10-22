package com.louay.storepos.ui.components

import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * The StorePOS brand mark: a hand-authored storefront glyph (24dp viewBox) drawn only
 * from basic path commands (M/L/H/V/A/Z) — trapezoid awning with a three-scallop fringe,
 * a plain shop body, an EvenOdd door cutout, and a thin ground base. Same geometry as the
 * launcher foreground (res/drawable/ic_launcher_foreground.xml) so the app icon and the
 * in-app mark are one identity. Fill is solid black; [Icon] applies the requested tint.
 */
val BrandStorefront: ImageVector by lazy(LazyThreadSafetyMode.NONE) {
    ImageVector.Builder(
        name = "BrandStorefront",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.EvenOdd
        ) {
            // Awning: trapezoid with a three-scallop fringe along its bottom edge.
            moveTo(3f, 9f)
            lineTo(4.6f, 4f)
            horizontalLineTo(19.4f)
            lineTo(21f, 9f)
            lineTo(16.5f, 9f)
            arcTo(1.5f, 1.5f, 0f, false, true, -3f, 0f)
            arcTo(1.5f, 1.5f, 0f, false, true, -3f, 0f)
            arcTo(1.5f, 1.5f, 0f, false, true, -3f, 0f)
            close()
            // Body.
            moveTo(5f, 11.2f)
            verticalLineTo(20f)
            horizontalLineTo(19f)
            verticalLineTo(11.2f)
            close()
            // Door (EvenOdd hole in the body).
            moveTo(10.2f, 20f)
            verticalLineTo(14.8f)
            horizontalLineTo(13.8f)
            verticalLineTo(20f)
            close()
            // Ground base.
            moveTo(2.5f, 20.35f)
            horizontalLineTo(21.5f)
            verticalLineTo(21.35f)
            horizontalLineTo(2.5f)
            close()
        }
    }.build()
}

/** Renders the [BrandStorefront] mark; size comes from [modifier] (e.g. Modifier.size(34.dp)). */
@Composable
fun BrandMark(
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current
) {
    Icon(
        imageVector = BrandStorefront,
        contentDescription = null,
        modifier = modifier,
        tint = tint
    )
}
