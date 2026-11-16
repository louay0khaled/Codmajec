package com.louay.storepos.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.louay.storepos.data.local.ProductWithStock
import com.louay.storepos.ui.theme.ThmanyahFamily
import com.louay.storepos.util.Currency
import com.louay.storepos.util.DisplayUnit
import com.louay.storepos.util.Numbers
import com.louay.storepos.util.RateQuote

/**
 * POS product tile as ONE shared system (Wave C, task 5).
 *
 * The single tile implementation for the POS grid — previously a private
 * function inside PosScreen. Nothing else in the app renders a product tile
 * (inventory rows and invoice lines are different components and are
 * untouched by this file).
 *
 * Layout contract, in order:
 *  1. Photo, 2. PRICE — first and largest (headlineSmall, the biggest text
 *     on the tile; money via [Currency.displayMoney], which formats through
 *     [Numbers.money]), 3. Name, 4. Secondary price line, 5. Stock status
 *     in WORDS ([StatusBadge] — «متوفر / منخفض / نافد» — never a
 *     colour-only dot, with quantity + unit beside it), 6. When in cart:
 *     the [PosTileStepper], or the variant banner for variant products
 *     (their lines live in the picker / checkout sheet, so no stepper).
 *
 * Every touch target on the tile is >= 48dp: the add button (shared
 * [AddButton], 48dp), the stepper −/+ buttons (48dp) and the tappable
 * quantity text (>= 48dp hit box). Press behaviour follows the shared
 * [PressSpec] via [WarmCard] / [AnimatedIconButton] — no local press code.
 */
@Composable
fun PosProductTile(
    product: ProductWithStock,
    rateQuote: RateQuote? = null,
    displayUnit: DisplayUnit = DisplayUnit.NEW,
    inCartQty: Double,
    onTap: () -> Unit,
    onPlus: () -> Unit,
    onMinus: () -> Unit,
    onQtyTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val inCart = inCartQty > 0.0
    // The primary price is the EFFECTIVE one (USD peg resolved at read time).
    val tilePrice = Currency.effectiveSellPrice(
        product.sellPrice, product.usdSellPrice, rateQuote?.sellOld
    )
    // Compact secondary line (new lira + USD) under the primary price.
    // A pegged product names its USD base instead of a back-computed
    // equivalent. Null when there is no usable rate — then no line renders.
    val tileSecondary = if (product.usdSellPrice != null && rateQuote != null) {
        Currency.pegSecondaryLine(tilePrice, product.usdSellPrice, displayUnit)
    } else {
        Currency.secondaryLine(tilePrice, displayUnit, rateQuote?.sellOld)
    }
    WarmCard(
        modifier = modifier,
        onClick = onTap,
        contentPadding = PaddingValues(12.dp)
    ) {
        ProductImage(
            path = product.imagePath,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.25f)
                .clip(RoundedCornerShape(20.dp)),
            placeholderIcon = Icons.Filled.Image
        )
        Spacer(Modifier.height(10.dp))
        // PRICE FIRST: the largest text on the tile, with the 1-tap add
        // action on the same row while the product is not yet in the cart.
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                Currency.displayMoney(tilePrice, displayUnit),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            if (!inCart) {
                AddButton(onClick = onTap)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            product.name,
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = ThmanyahFamily),
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        tileSecondary?.let { secondary ->
            Text(
                secondary,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Stock state is a WORD (متوفر / منخفض / نافد) — StatusBadge
            // carries the word on its tinted pill; the quantity + unit stay
            // beside it. Never a colour-only dot.
            StatusBadge(quantity = product.quantity)
            Text(
                "${Numbers.qty(product.quantity)} ${product.unit}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
            if (product.hasVariants) {
                Spacer(Modifier.weight(1f))
                Text(
                    "له متغيرات",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
            }
        }
        if (inCart && product.hasVariants) {
            // Variant lines are managed in the picker / checkout sheet, not by
            // the tile stepper (a stepper could not know which pool to move).
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "في السلة: ${Numbers.qty(inCartQty)} ${product.unit}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        } else if (inCart) {
            Spacer(Modifier.height(8.dp))
            PosTileStepper(
                quantity = inCartQty,
                unit = product.unit,
                onMinus = onMinus,
                onPlus = onPlus,
                onQtyTap = onQtyTap,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * The tile stepper: the − / quantity / + row of [PosProductTile].
 * Shared with nothing else — the checkout sheet keeps its own
 * PosQtyStepper (sand pill track, different anatomy, its own caller), so
 * the two steppers are NOT merged.
 *
 * Touch contract: both −/+ buttons are exactly 48dp, and the tappable
 * quantity number carries its own >= 48dp hit box (see
 * [TappableQuantityText]); the glyphs keep their size, the targets do not
 * shrink. Press-spring comes from [AnimatedIconButton] ([PressSpec.Icon]).
 */
@Composable
fun PosTileStepper(
    quantity: Double,
    unit: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onQtyTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.primaryContainer),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        AnimatedIconButton(
            onClick = onMinus, modifier = Modifier.size(48.dp), playClick = false
        ) {
            Icon(Icons.Filled.Remove, contentDescription = "إنقاص")
        }
        TappableQuantityText(
            quantity = quantity,
            unit = unit,
            onClick = onQtyTap,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
        AnimatedIconButton(
            onClick = onPlus, modifier = Modifier.size(48.dp), playClick = false
        ) {
            Icon(Icons.Filled.Add, contentDescription = "زيادة")
        }
    }
}
