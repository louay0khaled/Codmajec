package com.louay.storepos.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt

/**
 * Forced 3:4 product-photo cropper (v1.7) — no external dependency.
 *
 * The fixed portrait frame (3:4) sits centered on a black stage; the image
 * underneath is drawn with ContentScale.Crop (so at zoom 1 it exactly covers
 * the frame) and can be panned / pinch-zoomed (1×–4×). Confirm maps the frame
 * back into bitmap coordinates and cuts that exact rect out:
 *   total scale s = coverScale × zoom, crop size = frame ÷ s,
 *   crop center = bitmap center − pan ÷ s.
 * The result is therefore always exactly 3:4 (within 1px rounding) with no
 * distortion — the source was EXIF-normalized before reaching this dialog.
 */
@Composable
fun ImageCropDialog(
    bitmap: Bitmap,
    onConfirm: (Bitmap) -> Unit,
    onDismiss: () -> Unit
) {
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var frameSize by remember { mutableStateOf(IntSize.Zero) }

    // Cover scale: how much the raw bitmap is scaled to fill the frame at zoom 1.
    val coverScale = if (frameSize.width > 0 && bitmap.width > 0) {
        maxOf(
            frameSize.width.toFloat() / bitmap.width,
            frameSize.height.toFloat() / bitmap.height
        )
    } else 1f

    fun clampPan(candidate: Offset, z: Float): Offset {
        if (frameSize.width == 0) return candidate
        val s = coverScale * z
        val maxX = ((bitmap.width * s - frameSize.width) / 2f).coerceAtLeast(0f)
        val maxY = ((bitmap.height * s - frameSize.height) / 2f).coerceAtLeast(0f)
        return Offset(
            candidate.x.coerceIn(-maxX, maxX),
            candidate.y.coerceIn(-maxY, maxY)
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "قصّ الصورة (3:4)",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    "اسحب الصورة لتحريكها، وقرّب إصبعين للتكبير — كل صور المنتجات بمقاس 3:4.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.75f)
                )
                Spacer(Modifier.height(16.dp))

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    val frameWidth = minOf(maxWidth * 0.94f, maxHeight * 0.72f)
                    Box(
                        modifier = Modifier
                            .width(frameWidth)
                            .aspectRatio(3f / 4f)
                            .onSizeChanged { frameSize = it }
                            .clip(RectangleShape)
                            .border(2.dp, Color.White)
                            .pointerInput(bitmap, frameSize) {
                                detectTransformGestures { _, gesturePan, gestureZoom, _ ->
                                    zoom = (zoom * gestureZoom).coerceIn(1f, 4f)
                                    pan = clampPan(pan + gesturePan, zoom)
                                }
                            }
                    ) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = zoom
                                    scaleY = zoom
                                    translationX = pan.x
                                    translationY = pan.y
                                }
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("إلغاء", color = Color.White)
                    }
                    Button(
                        onClick = {
                            val s = coverScale * zoom
                            if (s <= 0f || frameSize.width == 0) {
                                onDismiss()
                                return@Button
                            }
                            val cropW = (frameSize.width / s).roundToInt()
                                .coerceIn(1, bitmap.width)
                            val cropH = (frameSize.height / s).roundToInt()
                                .coerceIn(1, bitmap.height)
                            val left = ((bitmap.width - cropW) / 2f - pan.x / s).roundToInt()
                                .coerceIn(0, bitmap.width - cropW)
                            val top = ((bitmap.height - cropH) / 2f - pan.y / s).roundToInt()
                                .coerceIn(0, bitmap.height - cropH)
                            val cropped = runCatching {
                                Bitmap.createBitmap(bitmap, left, top, cropW, cropH)
                            }.getOrNull()
                            if (cropped != null) onConfirm(cropped) else onDismiss()
                        },
                        modifier = Modifier.weight(2f)
                    ) {
                        Text("تأكيد القص")
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
