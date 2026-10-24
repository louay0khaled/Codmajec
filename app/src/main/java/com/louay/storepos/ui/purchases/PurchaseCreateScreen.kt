package com.louay.storepos.ui.purchases

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.louay.storepos.AppContainer
import com.louay.storepos.data.local.Currencies
import com.louay.storepos.data.local.PaymentModes
import com.louay.storepos.data.local.ProductVariantEntity
import com.louay.storepos.data.local.ProductWithStock
import com.louay.storepos.data.local.SupplierEntity
import com.louay.storepos.data.local.Units
import com.louay.storepos.data.local.CategoryEntity
import com.louay.storepos.data.repo.NewProductSpec
import com.louay.storepos.data.repo.PurchaseLine
import com.louay.storepos.ui.components.BarcodeScannerDialog
import com.louay.storepos.ui.components.Spacing
import com.louay.storepos.ui.components.animatedPress
import com.louay.storepos.util.Currency
import com.louay.storepos.util.Numbers
import com.louay.storepos.util.RateQuote
import com.louay.storepos.util.SoundEvent
import kotlinx.coroutines.launch

/** One editable purchase line on the create form (costs are ENTRY-currency text). */
private data class DraftLine(
    val key: Long,
    val productId: Long,
    val variantId: Long?,
    val productName: String,
    val variantName: String?,
    val unit: String,
    val qtyText: String,
    val costText: String,
    /** Non-null: the line defines a NEW product inline (dev.5, Part A). */
    val newProduct: NewProductSpec? = null
) {
    val displayName: String
        get() = if (variantName.isNullOrBlank()) productName else "$productName — $variantName"
    val quantity: Double get() = Numbers.parseDecimal(qtyText)
    val unitCost: Double get() = Numbers.parseDecimal(costText)
    val lineTotal: Double get() = quantity * unitCost
}

/**
 * New purchase invoice (v1.2-dev.4): supplier + restock lines + payment,
 * mirroring the sales checkout sheet's discipline. The repository's
 * contract does the rest atomically (supplier resolution, stock-in,
 * last-cost update, PUR serial).
 *
 * Currency (dev.3 contract): while the entry currency is $, line costs
 * arrive at the repository ENTERED IN USD and are stored as SYP × the
 * captured BUY rate; [paid] must reach it in SYP, so a USD paid entry is
 * converted here at the same captured buy rate. Switching the entry
 * currency CLEARS every typed cost and the paid amount — figures are
 * never converted silently behind the owner's back (the POS rule).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PurchaseCreateScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onCreated: (Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sounds = container.soundManager

    val products by container.storeRepository.observeProductsWithStock()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val variants by container.storeRepository.observeAllVariants()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val suppliers by container.purchaseRepository.observeSuppliers()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val categories by container.storeRepository.observeCategories()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    var showNewProductDialog by remember { mutableStateOf(false) }
    // Effective quote exists ONLY with the master switch on AND a fetched
    // rate — the same single gate as the POS (dev.3).
    val usdEnabled by container.settingsRepository.usdEnabled
        .collectAsStateWithLifecycle(initialValue = false)
    val lastRateQuote by container.settingsRepository.lastRateQuote
        .collectAsStateWithLifecycle(initialValue = null)
    val rateQuote: RateQuote? = if (usdEnabled) lastRateQuote else null

    var entryCurrency by remember { mutableStateOf(Currencies.SYP) }
    LaunchedEffect(rateQuote) {
        if (rateQuote == null && entryCurrency != Currencies.SYP) {
            entryCurrency = Currencies.SYP
        }
    }
    val inUsd = entryCurrency == Currencies.USD && rateQuote != null
    val buyRate = rateQuote?.buyOld

    // ---- Supplier state ----
    var selectedSupplier by remember { mutableStateOf<SupplierEntity?>(null) }
    var supplierQuery by remember { mutableStateOf("") }
    var newSupplierName by remember { mutableStateOf("") }
    var newSupplierPhone by remember { mutableStateOf("") }

    // ---- Lines state ----
    val lines = remember { mutableStateListOf<DraftLine>() }
    var nextKey by remember { mutableStateOf(1L) }
    var productQuery by remember { mutableStateOf("") }
    var pickerProduct by remember { mutableStateOf<ProductWithStock?>(null) }
    var showScanner by remember { mutableStateOf(false) }

    // ---- Payment state ----
    var paymentMode by remember { mutableStateOf(PaymentModes.FULL) }
    var paidText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    val total = lines.sumOf { it.lineTotal }
    val variantsByProduct = remember(variants) { variants.groupBy { it.productId } }

    fun stepFor(unit: String): Double = if (unit == Units.KILO) 0.5 else 1.0

    /** Entry-currency text for a product's current SYP purchase price (prefill). */
    fun costPrefill(sypPrice: Double): String =
        if (inUsd && buyRate != null && buyRate > 0.0) {
            // 4-decimal precision (dev.7 audit): cent precision (roundUsd)
            // lost up to ~70 SYP per unit when the prefill was re-accepted
            // (100,000 @ buy 14,150 = $7.0671…, not $7.07); at 4 decimals
            // the round-trip changes the stored cost by less than 1 SYP.
            Numbers.editableUsd(sypPrice / buyRate)
        } else {
            Numbers.editable(sypPrice)
        }

    fun addLine(product: ProductWithStock, variant: ProductVariantEntity?) {
        val existingIndex = lines.indexOfFirst {
            it.productId == product.id && it.variantId == variant?.id
        }
        if (existingIndex >= 0) {
            val existing = lines[existingIndex]
            val bumped = existing.quantity + stepFor(product.unit)
            lines[existingIndex] = existing.copy(qtyText = Numbers.editable(bumped))
        } else {
            val sypCost = variant?.effectivePurchasePrice(product.purchasePrice)
                ?: product.purchasePrice
            lines += DraftLine(
                key = nextKey++,
                productId = product.id,
                variantId = variant?.id,
                productName = product.name,
                variantName = variant?.name,
                unit = product.unit,
                qtyText = Numbers.editable(stepFor(product.unit)),
                costText = costPrefill(sypCost)
            )
        }
        sounds.play(SoundEvent.ADD_TO_CART)
        error = null
    }

    /** Adds (or quantity-bumps) a line defining a NEW product inline (dev.5). */
    fun addNewProductLine(spec: NewProductSpec) {
        val existingIndex = lines.indexOfFirst {
            it.newProduct != null && it.newProduct.name.trim() == spec.name.trim()
        }
        if (existingIndex >= 0) {
            val existing = lines[existingIndex]
            lines[existingIndex] = existing.copy(
                qtyText = Numbers.editable(existing.quantity + stepFor(spec.unit))
            )
        } else {
            lines += DraftLine(
                key = nextKey++,
                productId = 0,
                variantId = null,
                productName = spec.name.trim(),
                variantName = null,
                unit = spec.unit,
                qtyText = Numbers.editable(stepFor(spec.unit)),
                costText = "",
                newProduct = spec
            )
        }
        sounds.play(SoundEvent.ADD_TO_CART)
        error = null
    }

    fun onScanned(code: String) {
        // Resolution order mirrors the POS: a VARIANT barcode first, then the product's.
        val variant = variants.firstOrNull { it.barcode != null && it.barcode == code }
        if (variant != null) {
            val product = products.firstOrNull { it.id == variant.productId }
            if (product != null) {
                addLine(product, variant)
                return
            }
        }
        val product = products.firstOrNull { it.barcode != null && it.barcode == code }
        if (product == null) {
            Toast.makeText(context, "منتج غير معروف: $code", Toast.LENGTH_SHORT).show()
            return
        }
        if (product.hasVariants) {
            pickerProduct = product
            showScanner = false
            return
        }
        addLine(product, null)
    }

    val productResults = remember(products, productQuery) {
        if (productQuery.isBlank()) emptyList()
        else products.filter {
            it.name.contains(productQuery.trim(), ignoreCase = true) ||
                (it.barcode != null && it.barcode == productQuery.trim())
        }.take(8)
    }
    val supplierResults = remember(suppliers, supplierQuery) {
        if (supplierQuery.isBlank()) suppliers.take(5)
        else suppliers.filter {
            it.name.contains(supplierQuery.trim(), ignoreCase = true) ||
                it.phone.contains(supplierQuery.trim())
        }.take(5)
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
            }
            Text(
                "فاتورة شراء جديدة",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // ---------- Currency toggle (exists only with a saved quote) ----------
            if (rateQuote != null) {
                val currencies = listOf(Currencies.SYP to "ل.س", Currencies.USD to "$ دولار")
                BuySegmentedPills(
                    labels = currencies.map { it.second },
                    selectedIndex = currencies.indexOfFirst { it.first == entryCurrency }.coerceAtLeast(0),
                    onSelect = { index ->
                        val code = currencies[index].first
                        if (entryCurrency != code) {
                            entryCurrency = code
                            // Never convert typed figures silently:
                            // costs + paid restart in the new currency.
                            for (i in lines.indices) {
                                lines[i] = lines[i].copy(costText = "")
                            }
                            paidText = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                if (inUsd) {
                    Text(
                        "سعر الصرف (شراء): ${Numbers.money(buyRate ?: 0.0)} ل.س/$",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // ---------- Supplier ----------
            BuySection("المورّد") {
            val supplier = selectedSupplier
            if (supplier != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.size(8.dp))
                    Text(
                        "${supplier.name} — ${supplier.phone}",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { selectedSupplier = null },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "إزالة المورّد")
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                BuySearchField(
                    value = supplierQuery,
                    onValueChange = { supplierQuery = it },
                    placeholder = "ابحث عن مورّد مسجل…"
                )
                if (supplierResults.isNotEmpty()) {
                    Column {
                        supplierResults.forEach { result ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        selectedSupplier = result
                                        supplierQuery = ""
                                    }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(result.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        result.phone,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    Icons.Filled.LocalShipping, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                Text(
                    "مورّد جديد",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                BuyField(
                    value = newSupplierName,
                    onValueChange = { newSupplierName = it },
                    label = "اسم المورّد الجديد"
                )
                BuyField(
                    value = newSupplierPhone,
                    onValueChange = { newSupplierPhone = Numbers.sanitizePhone(it) },
                    label = "هاتف المورّد الجديد",
                    keyboardType = KeyboardType.Phone
                )
                }
            }
            }

            // ---------- Product picker ----------
            BuySection("أصناف الشراء") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BuySearchField(
                    value = productQuery,
                    onValueChange = { productQuery = it },
                    placeholder = "ابحث عن منتج للإضافة…",
                    modifier = Modifier.weight(1f)
                )
                BuyScanButton(onClick = { showScanner = true })
            }
            // dev.5 (owner's model): the purchase invoice is where products
            // are BORN — a product the shop has never carried is defined
            // right here and stocked in by this same invoice.
            BuyTonalButton(
                onClick = { showNewProductDialog = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(19.dp))
                Spacer(Modifier.size(6.dp))
                Text(
                    "منتج جديد",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            if (productResults.isNotEmpty()) {
                Column {
                    productResults.forEach { product ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    if (product.hasVariants) pickerProduct = product
                                    else addLine(product, null)
                                    productQuery = ""
                                }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(product.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "المخزون الحالي: ${Numbers.qty(product.quantity)} ${product.unit} • " +
                                        "آخر شراء: ${Numbers.money(product.purchasePrice)} ل.س",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                Icons.Filled.ShoppingCart, contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // ---------- Lines ----------
            if (lines.isEmpty()) {
                Text(
                    "لا أصناف بعد",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                lines.forEachIndexed { index, line ->
                    BuyLineCard(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    line.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                if (line.newProduct != null) {
                                    Text(
                                        "منتج جديد • بيع ${Numbers.money(line.newProduct.sellPrice)} ل.س",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = { lines.removeAt(index) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Delete, contentDescription = "حذف الصنف",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                BuyField(
                                    value = line.qtyText,
                                    onValueChange = { value ->
                                        lines[index] = line.copy(
                                            qtyText = Numbers.sanitizeDecimal(value)
                                        )
                                        error = null
                                    },
                                    label = "الكمية (${line.unit})",
                                    keyboardType = KeyboardType.Decimal,
                                    modifier = Modifier.weight(1f)
                                )
                                BuyField(
                                    value = line.costText,
                                    onValueChange = { value ->
                                        lines[index] = line.copy(
                                            costText = Numbers.sanitizeDecimal(value)
                                        )
                                        error = null
                                    },
                                    label = if (inUsd) "سعر الشراء ($)" else "سعر الشراء (ل.س)",
                                    keyboardType = KeyboardType.Decimal,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Text(
                                "مجموع الصنف: " + (
                                    if (inUsd) Currency.moneyUsd(line.lineTotal)
                                    else Numbers.money(line.lineTotal) + " ل.س"
                                    ),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
            }
            }

            // ---------- Payment ----------
            BuySection("الدفع") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val modes = listOf(
                PaymentModes.FULL to "كامل",
                PaymentModes.PARTIAL to "جزئي",
                PaymentModes.CREDIT to "آجل"
            )
            BuySegmentedPills(
                labels = modes.map { it.second },
                selectedIndex = modes.indexOfFirst { it.first == paymentMode }.coerceAtLeast(0),
                onSelect = { index -> paymentMode = modes[index].first; error = null },
                modifier = Modifier.fillMaxWidth()
            )
            if (paymentMode == PaymentModes.PARTIAL) {
                BuyField(
                    value = paidText,
                    onValueChange = { paidText = Numbers.sanitizeDecimal(it); error = null },
                    label = if (inUsd) "المبلغ المدفوع الآن ($)" else "المبلغ المدفوع الآن (ل.س)",
                    keyboardType = KeyboardType.Decimal
                )
            }
            if (paymentMode != PaymentModes.FULL) {
                val remainingEntry = when (paymentMode) {
                    PaymentModes.PARTIAL -> (total - Numbers.parseDecimal(paidText)).coerceAtLeast(0.0)
                    else -> total
                }
                Text(
                    "سيبقى للمورّد: " + (
                        if (inUsd) Currency.moneyUsd(remainingEntry)
                        else Numbers.money(remainingEntry) + " ل.س"
                        ),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.error
                )
            }
            }
            }
        }

        // Sticky action zone: the live total + the one confirm action.
        Column(
            Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            BuyFloatingBar {
                Column(Modifier.weight(1f)) {
                    Text(
                        "إجمالي الشراء",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.75f)
                    )
                    Text(
                        if (inUsd) Currency.moneyUsd(total) else Numbers.money(total) + " ل.س",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.inverseOnSurface
                    )
                    if (inUsd) {
                        Text(
                            "المعادل بالليرة: ${Numbers.money(total * (buyRate ?: 0.0))} ل.س",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.75f)
                        )
                    }
                }
                BuyPrimaryButton(
                    text = "تأكيد الشراء وترحيل المخزون",
                    icon = Icons.Filled.LocalShipping,
                    enabled = !busy && lines.isNotEmpty(),
                    onClick = {
                        // Validation happens in the ENTRY currency; the single
                        // conversion to canonical SYP happens here (paid) and
                        // in the repository (line costs), per the dev.3 contract.
                        val paidEntry = when (paymentMode) {
                            PaymentModes.FULL -> total
                            PaymentModes.PARTIAL -> Numbers.parseDecimal(paidText)
                            else -> 0.0
                        }
                        val hasSupplierIdentity = selectedSupplier != null || newSupplierName.isNotBlank()
                        error = when {
                            lines.isEmpty() -> "أضف صنفًا واحدًا على الأقل"
                            lines.any { it.quantity <= 0.0 } -> "كمية كل صنف يجب أن تكون أكبر من صفر"
                            lines.any { it.costText.isBlank() } -> "أدخل سعر شراء كل صنف"
                            paymentMode == PaymentModes.PARTIAL &&
                                (paidEntry <= 0.0 || paidEntry >= total) ->
                                "في الدفع الجزئي يجب أن يكون المدفوع أكبر من صفر وأقل من المجموع"
                            paymentMode != PaymentModes.FULL && !hasSupplierIdentity ->
                                "المبلغ المتبقي يحتاج مورّدًا — اختر مورّدًا أو اكتب اسمه"
                            else -> null
                        }
                        if (error == null) {
                            busy = true
                            val paidSyp = when (paymentMode) {
                                PaymentModes.FULL -> 0.0 // repository forces FULL = total itself
                                PaymentModes.PARTIAL ->
                                    if (inUsd) Currency.usdToSyp(paidEntry, buyRate ?: 1.0) else paidEntry
                                else -> 0.0
                            }
                            scope.launch {
                                runCatching {
                                    container.purchaseRepository.createPurchase(
                                        supplierId = selectedSupplier?.id,
                                        supplierName = selectedSupplier?.name ?: newSupplierName,
                                        supplierPhone = selectedSupplier?.phone ?: newSupplierPhone,
                                        lines = lines.map { line ->
                                            PurchaseLine(
                                                productId = line.productId,
                                                productName = line.productName,
                                                unit = line.unit,
                                                unitCost = line.unitCost,
                                                quantity = line.quantity,
                                                variantId = line.variantId,
                                                variantName = line.variantName,
                                                newProduct = line.newProduct
                                            )
                                        },
                                        paid = paidSyp,
                                        paymentMode = paymentMode,
                                        currency = if (inUsd) Currencies.USD else Currencies.SYP,
                                        rateBuyOld = if (inUsd) buyRate else null,
                                        rateSellOld = if (inUsd) rateQuote?.sellOld else null
                                    )
                                }.onSuccess { purchaseId ->
                                    busy = false
                                    sounds.play(SoundEvent.SALE_COMPLETE)
                                    onCreated(purchaseId)
                                }.onFailure { e ->
                                    busy = false
                                    sounds.play(SoundEvent.ERROR)
                                    error = "فشل تسجيل الشراء: ${e.message}"
                                }
                            }
                        }
                    },
                    modifier = Modifier.weight(1.4f)
                )
            }
        }
    }

    // Variant chooser for a variant-managed product (mirrors the POS picker).
    pickerProduct?.let { product ->
        val productVariants = variantsByProduct[product.id].orEmpty()
        AlertDialog(
            onDismissRequest = { pickerProduct = null },
            title = { Text(product.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "اختر المتغير الذي اشتريته:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    productVariants.forEach { variant ->
                        TextButton(
                            onClick = {
                                addLine(product, variant)
                                pickerProduct = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "${variant.name} — مخزونه ${Numbers.qty(variant.quantity)}",
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pickerProduct = null }) { Text("إلغاء") }
            }
        )
    }

    if (showScanner) {
        BarcodeScannerDialog(
            continuous = false,
            onCode = { code ->
                showScanner = false
                onScanned(code)
            },
            onDismiss = { showScanner = false }
        )
    }

    if (showNewProductDialog) {
        NewProductDialog(
            categories = categories,
            onDismiss = { showNewProductDialog = false },
            onConfirm = { spec ->
                showNewProductDialog = false
                addNewProductLine(spec)
            }
        )
    }
}

/**
 * Compact inline definition of a brand-new product (dev.5): name, unit,
 * sell price (always SYP — the canonical scale), optional barcode and
 * optional category. The product is created by the purchase transaction
 * itself; quantity and purchase cost are entered on the resulting line.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewProductDialog(
    categories: List<CategoryEntity>,
    onDismiss: () -> Unit,
    onConfirm: (NewProductSpec) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf(Units.PIECE) }
    var sellText by remember { mutableStateOf("") }
    var barcode by remember { mutableStateOf("") }
    var categoryId by remember { mutableStateOf<Long?>(null) }
    var categoryMenuOpen by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("منتج جديد") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                BuyField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = "اسم المنتج"
                )
                BuySegmentedPills(
                    labels = Units.ALL,
                    selectedIndex = Units.ALL.indexOf(unit).coerceAtLeast(0),
                    onSelect = { index -> unit = Units.ALL[index] },
                    modifier = Modifier.fillMaxWidth()
                )
                BuyField(
                    value = sellText,
                    onValueChange = { sellText = Numbers.sanitizeDecimal(it); error = null },
                    label = "سعر البيع (ل.س)",
                    keyboardType = KeyboardType.Decimal
                )
                BuyField(
                    value = barcode,
                    onValueChange = { barcode = it; error = null },
                    label = "الباركود (اختياري)"
                )
                if (categories.isNotEmpty()) {
                    ExposedDropdownMenuBox(
                        expanded = categoryMenuOpen,
                        onExpandedChange = { categoryMenuOpen = it },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        BuyField(
                            value = categories.firstOrNull { it.id == categoryId }?.name ?: "بدون فئة",
                            onValueChange = {},
                            readOnly = true,
                            label = "الفئة (اختياري)",
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryMenuOpen)
                            },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = categoryMenuOpen,
                            onDismissRequest = { categoryMenuOpen = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("بدون فئة") },
                                onClick = { categoryId = null; categoryMenuOpen = false }
                            )
                            categories.forEach { category ->
                                DropdownMenuItem(
                                    text = { Text(category.name) },
                                    onClick = { categoryId = category.id; categoryMenuOpen = false }
                                )
                            }
                        }
                    }
                }
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val sell = Numbers.parseDecimal(sellText)
                error = when {
                    name.isBlank() -> "اسم المنتج مطلوب"
                    sellText.isBlank() -> "أدخل سعر بيع المنتج"
                    sell < 0.0 -> "سعر البيع غير صالح"
                    else -> null
                }
                if (error == null) {
                    onConfirm(
                        NewProductSpec(
                            name = name.trim(),
                            unit = unit,
                            sellPrice = sell,
                            barcode = barcode.trim().ifBlank { null },
                            categoryId = categoryId
                        )
                    )
                }
            }) { Text("إضافة للفاتورة") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

// ---------------------------------------------------------------------------
// v3 screen-local primitives: grouped tonal sections, pill search, tonal
// inputs, segmented pills and the sticky floating action bar.
// ---------------------------------------------------------------------------

/** Small section caption in the v3 ramp (labels only, no descriptions). */
@Composable
private fun BuySectionTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold
    )
}

/** Tonal card: surfaceContainerLow, 24dp radius, hairline boundary. */
@Composable
private fun BuyTonalCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(
            1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        )
    ) { content() }
}

/** Nested line card inside a section (slightly lifted tone). */
@Composable
private fun BuyLineCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(
            1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        )
    ) { content() }
}

/** A titled form group: caption + tonal card with 18dp inner padding. */
@Composable
private fun BuySection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BuySectionTitle(title)
        BuyTonalCard(Modifier.fillMaxWidth()) {
            Column(
                Modifier.padding(18.dp),
                content = content
            )
        }
    }
}

/** Tonal filled input: surfaceContainerHigh fill, 16dp radius, no outline. */
@Composable
private fun BuyField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    readOnly: Boolean = false,
    trailingIcon: @Composable (() -> Unit)? = null
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        readOnly = readOnly,
        trailingIcon = trailingIcon,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(16.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent,
            errorContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    )
}

/** Pill search field (52dp, tonal fill, transparent indicators). */
@Composable
private fun BuySearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        singleLine = true,
        modifier = modifier.height(52.dp),
        shape = RoundedCornerShape(50),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent
        )
    )
}

/** 52dp tonal square button carrying the barcode-scan action. */
@Composable
private fun BuyScanButton(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .animatedPress(interaction, pressedScale = 0.94f),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Filled.QrCodeScanner,
            contentDescription = "مسح باركود",
            tint = MaterialTheme.colorScheme.primary
        )
    }
}

/** Segmented pills: tonal track, the selected pill fills with primary. */
@Composable
private fun BuySegmentedPills(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val interaction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary
                        else Color.Transparent
                    )
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = { onSelect(index) }
                    )
                    .animatedPress(interaction, pressedScale = 0.95f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** The one dominant action: 52dp primary pill with the shared press spring. */
@Composable
private fun BuyPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(52.dp).animatedPress(interaction, pressedScale = 0.96f),
        interactionSource = interaction,
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
            disabledContentColor = MaterialTheme.colorScheme.onPrimary
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.padding(horizontal = 4.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

/** Tonal pill button for secondary form actions. */
@Composable
private fun BuyTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        modifier = modifier.height(46.dp).animatedPress(interaction, pressedScale = 0.96f),
        interactionSource = interaction,
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
        content = { content() }
    )
}

/** Floating dark action bar (inverse surface) for the sticky action zone. */
@Composable
private fun BuyFloatingBar(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(10.dp, RoundedCornerShape(28.dp))
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.inverseSurface)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            content = { content() }
        )
    }
}
