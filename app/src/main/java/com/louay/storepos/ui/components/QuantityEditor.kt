package com.louay.storepos.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.louay.storepos.util.Numbers

/**
 * Shared manual quantity entry (v1.7) — THE one implementation reused by every
 * stepper in the app (POS cart/tile, returns, …). Tapping a quantity number
 * opens this dialog; +/− steppers remain untouched beside it.
 *
 * Semantics mirror the steppers exactly: the confirmed value is CLAMPED to
 * [0, maxQuantity] (stock caps in POS/returns; ≥ 0 when [maxQuantity] is
 * null), never an error dead-end. [decimal] follows the unit's step rules:
 * true for kilo (fractional quantities), false for piece/box (whole numbers).
 * Digits are English only, like every number in the app.
 */
@Composable
fun QuantityEditorDialog(
    initial: Double,
    unit: String,
    maxQuantity: Double?,
    decimal: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit
) {
    var text by remember {
        mutableStateOf(if (initial == 0.0) "" else Numbers.editable(initial))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إدخال الكمية") },
        text = {
            Column {
                if (maxQuantity != null) {
                    Text(
                        "المتاح: ${Numbers.qty(maxQuantity)} $unit",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                }
                PremiumTextField(
                    value = text,
                    onValueChange = { raw ->
                        text = if (decimal) Numbers.sanitizeDecimal(raw)
                        else Numbers.sanitizeInteger(raw)
                    },
                    label = "الكمية ($unit)",
                    keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val parsed = if (text.isBlank()) 0.0 else Numbers.parseDecimal(text)
                val clamped = parsed.coerceAtLeast(0.0).let {
                    if (maxQuantity != null) it.coerceAtMost(maxQuantity) else it
                }
                onConfirm(clamped)
            }) { Text("تأكيد") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

/**
 * The tappable quantity number sitting between a stepper's − and + buttons.
 * Visually identical to the static text it replaces (same style/padding),
 * with a clip + ripple so the tap target reads as interactive.
 * 1.5-A1: the HIT box is at least 48dp tall (the number alone measured
 * ~30dp) — the glyphs keep their size, the tap target does not shrink.
 */
@Composable
fun TappableQuantityText(
    quantity: Double,
    unit: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.labelLarge,
    color: Color = Color.Unspecified
) {
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "${Numbers.qty(quantity)} $unit",
            style = style,
            color = color,
            fontWeight = FontWeight.Bold
        )
    }
}
