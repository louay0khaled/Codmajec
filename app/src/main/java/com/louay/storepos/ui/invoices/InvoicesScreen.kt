package com.louay.storepos.ui.invoices

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.louay.storepos.AppContainer
import com.louay.storepos.data.local.InvoiceEntity
import com.louay.storepos.data.local.PurchaseInvoiceEntity
import com.louay.storepos.data.repo.ExportRepository
import com.louay.storepos.data.repo.ExportedFile
import com.louay.storepos.data.repo.PurchaseRepository
import com.louay.storepos.data.repo.SalesRepository
import com.louay.storepos.ui.components.EmptyState
import com.louay.storepos.ui.components.MoneyChip
import com.louay.storepos.ui.components.PremiumCard
import com.louay.storepos.ui.components.Spacing
import com.louay.storepos.util.Numbers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The three faces of the unified invoices register (dev.5). */
enum class InvoiceKindFilter(val label: String) {
    ALL("الكل"), SALES("مبيعات"), PURCHASES("مشتريات")
}

/** One row of the mixed register: a sale OR a purchase, in one timeline. */
sealed interface InvoiceListEntry {
    val createdAt: Long
    val stableKey: String

    data class Sale(val invoice: InvoiceEntity, val remaining: Double) : InvoiceListEntry {
        override val createdAt: Long get() = invoice.createdAt
        override val stableKey: String get() = "sale_${invoice.id}"
    }

    data class Purchase(val purchase: PurchaseInvoiceEntity) : InvoiceListEntry {
        override val createdAt: Long get() = purchase.createdAt
        override val stableKey: String get() = "purchase_${purchase.id}"
    }
}

class InvoicesViewModel(
    salesRepository: SalesRepository,
    purchaseRepository: PurchaseRepository,
    private val exportRepository: ExportRepository
) : ViewModel() {

    val query = MutableStateFlow("")
    val filter = MutableStateFlow(InvoiceKindFilter.ALL)

    /**
     * The unified register: sales and purchases merged into ONE
     * chronological list (newest first). Search spans both kinds (serial
     * or party name); a sale's remaining is the shared-ledger figure
     * (v1.8.1), a purchase's remaining is its stored truth.
     */
    val entries: StateFlow<List<InvoiceListEntry>> = combine(
        salesRepository.observeInvoices(),
        purchaseRepository.observePurchases(),
        salesRepository.observeInvoiceRemaining(),
        query,
        filter
    ) { sales, purchases, remaining, q, kind ->
        val term = q.trim()
        val saleEntries = sales
            .filter {
                term.isBlank() || it.serial.contains(term, ignoreCase = true) ||
                    it.customerName.contains(term, ignoreCase = true)
            }
            .map { InvoiceListEntry.Sale(it, remaining[it.id] ?: it.remaining) }
        val purchaseEntries = purchases
            .filter {
                term.isBlank() || it.serial.contains(term, ignoreCase = true) ||
                    it.supplierName.contains(term, ignoreCase = true)
            }
            .map { InvoiceListEntry.Purchase(it) }
        val merged = when (kind) {
            InvoiceKindFilter.ALL -> saleEntries + purchaseEntries
            InvoiceKindFilter.SALES -> saleEntries
            InvoiceKindFilter.PURCHASES -> purchaseEntries
        }
        merged.sortedByDescending { it.createdAt }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** What customers still owe the shop (Σ positive shared-ledger balances). */
    val salesOutstanding: StateFlow<Double> = salesRepository.observeCustomerBalances()
        .map { rows -> rows.sumOf { maxOf(0.0, it.balance) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    /** What the shop still owes its suppliers (Σ purchase remaining). */
    val supplierOwed: StateFlow<Double> = purchaseRepository.observeSupplierBalances()
        .map { rows -> rows.sumOf { it.balance } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    /** The page's Excel action is the combined export-all, clearly labeled. */
    suspend fun exportAll(): ExportedFile = exportRepository.exportAll()
}

// ---------------------------------------------------------------------------
// Design v3 screen-local anatomy (quiet luxury): in-content large title,
// pill search, connected-pill segmented group, tonal stat tiles. Composed
// against MaterialTheme roles so the v3 type/color foundations flow in.
// ---------------------------------------------------------------------------

@Composable
private fun V3LargeTitle(
    title: String,
    subtitle: String?,
    trailing: @Composable () -> Unit
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        trailing()
    }
}

@Composable
private fun V3SearchPill(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.Search, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    Box {
                        if (value.isEmpty()) {
                            Text(
                                placeholder,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        inner()
                    }
                }
            )
        }
    }
}

@Composable
private fun V3SegmentedGroup(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                        .clickable { onSelect(index) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun V3StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }
    }
}

/**
 * «الفواتير» — ONE register for both invoice kinds (dev.5, owner's
 * information architecture). Design v3 composition: large in-content
 * title, pill search, connected segmented group, per-segment summary
 * tiles, and rows built on a tonal kind-icon circle + display total +
 * balance chip.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun InvoicesScreen(
    container: AppContainer,
    onOpenInvoice: (Long) -> Unit,
    onOpenPurchase: (Long) -> Unit
) {
    val viewModel: InvoicesViewModel = viewModel(factory = viewModelFactory {
        initializer {
            InvoicesViewModel(
                container.salesRepository,
                container.purchaseRepository,
                container.exportRepository
            )
        }
    })
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val salesOutstanding by viewModel.salesOutstanding.collectAsStateWithLifecycle()
    val supplierOwed by viewModel.supplierOwed.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exporting by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.padding(horizontal = 20.dp, vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            V3LargeTitle(
                title = "الفواتير",
                subtitle = "${Numbers.int(entries.size)} فاتورة"
            ) {
                if (exporting) {
                    CircularProgressIndicator(Modifier.size(28.dp))
                } else {
                    IconButton(onClick = {
                        exporting = true
                        scope.launch {
                            runCatching { viewModel.exportAll() }
                                .onSuccess { exported ->
                                    Toast.makeText(
                                        context,
                                        "تم حفظ التصدير الشامل في ${exported.downloadsLabel}",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    val intent = container.exportRepository.shareIntent(exported.file)
                                    context.startActivity(
                                        Intent.createChooser(intent, "مشاركة التصدير الشامل")
                                    )
                                }
                                .onFailure {
                                    Toast.makeText(context, "فشل التصدير: ${it.message}", Toast.LENGTH_LONG).show()
                                }
                            exporting = false
                        }
                    }) {
                        Icon(Icons.Filled.FileDownload, contentDescription = "تصدير الكل (إكسل)")
                    }
                }
            }
            V3SearchPill(
                value = query,
                onValueChange = { viewModel.query.value = it },
                placeholder = "ابحث برقم الفاتورة أو الاسم…"
            )
            V3SegmentedGroup(
                options = InvoiceKindFilter.entries.map { it.label },
                selectedIndex = InvoiceKindFilter.entries.indexOf(filter),
                onSelect = { viewModel.filter.value = InvoiceKindFilter.entries[it] }
            )
            // Summary tiles for the visible segment: the money still owed,
            // in the direction(s) the segment shows.
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (filter != InvoiceKindFilter.PURCHASES) {
                    V3StatTile(
                        label = "مستحق من الزبائن",
                        value = "${Numbers.money(salesOutstanding)} ل.س",
                        modifier = Modifier.weight(1f)
                    )
                }
                if (filter != InvoiceKindFilter.SALES) {
                    V3StatTile(
                        label = "مستحق للمورّدين",
                        value = "${Numbers.money(supplierOwed)} ل.س",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        when {
            entries.isEmpty() && query.isBlank() -> EmptyState(
                icon = Icons.Filled.ReceiptLong,
                title = "لا فواتير بعد",
                modifier = Modifier.weight(1f)
            )
            entries.isEmpty() -> EmptyState(
                icon = Icons.Filled.SearchOff,
                title = "لا نتائج مطابقة",
                modifier = Modifier.weight(1f)
            )
            else -> LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(entries, key = { it.stableKey }, contentType = { "invoice_entry" }) { entry ->
                    Box(
                        Modifier.animateItemPlacement(
                            spring(dampingRatio = 0.82f, stiffness = 420f)
                        )
                    ) {
                        when (entry) {
                            is InvoiceListEntry.Sale -> SaleInvoiceRow(
                                invoice = entry.invoice,
                                remaining = entry.remaining,
                                onClick = { onOpenInvoice(entry.invoice.id) }
                            )
                            is InvoiceListEntry.Purchase -> PurchaseInvoiceRow(
                                purchase = entry.purchase,
                                onClick = { onOpenPurchase(entry.purchase.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Tonal kind-icon circle: sale = primary tint, purchase = tertiary tint. */
@Composable
private fun KindCircle(isSale: Boolean) {
    val container = if (isSale) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.tertiaryContainer
    val content = if (isSale) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onTertiaryContainer
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(container),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            if (isSale) Icons.Filled.PointOfSale else Icons.Filled.LocalShipping,
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
private fun SaleInvoiceRow(invoice: InvoiceEntity, remaining: Double, onClick: () -> Unit) {
    PremiumCard(onClick = onClick) {
        Row(
            Modifier.padding(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            KindCircle(isSale = true)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    invoice.serial,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    invoice.customerName,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1
                )
                Text(
                    Numbers.formatDateTime(invoice.createdAt),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    Numbers.money(invoice.total) + " ل.س",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (invoice.isUsd) MoneyChip("بالدولار $")
                    if (remaining > 0.0) {
                        MoneyChip("المتبقي: ${Numbers.money(remaining)}", debt = true)
                    } else {
                        MoneyChip("مدفوعة", settled = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun PurchaseInvoiceRow(purchase: PurchaseInvoiceEntity, onClick: () -> Unit) {
    PremiumCard(onClick = onClick) {
        Row(
            Modifier.padding(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            KindCircle(isSale = false)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    purchase.serial,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    purchase.supplierName,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1
                )
                Text(
                    Numbers.formatDateTime(purchase.createdAt),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    Numbers.money(purchase.total) + " ل.س",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (purchase.isUsd) MoneyChip("بالدولار $")
                    if (purchase.remaining > 0.0) {
                        MoneyChip("المتبقي للمورّد: ${Numbers.money(purchase.remaining)}", debt = true)
                    } else {
                        MoneyChip("مدفوعة", settled = true)
                    }
                }
            }
        }
    }
}
