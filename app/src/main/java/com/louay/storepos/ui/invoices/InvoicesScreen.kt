package com.louay.storepos.ui.invoices

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.louay.storepos.ui.components.KindBadge
import com.louay.storepos.ui.components.MoneyChip
import com.louay.storepos.ui.components.LargeTitle
import com.louay.storepos.ui.components.MoneyText
import com.louay.storepos.ui.components.SearchPill
import com.louay.storepos.ui.components.SegmentedGroup
import com.louay.storepos.ui.components.StatTile
import com.louay.storepos.ui.components.WarmCard
import com.louay.storepos.ui.components.Spacing
import com.louay.storepos.util.Currency
import com.louay.storepos.util.DisplayUnit
import com.louay.storepos.util.Numbers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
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

    data class Purchase(val purchase: PurchaseInvoiceEntity, val remaining: Double) : InvoiceListEntry {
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
     * or party name); a sale's remaining is the shared customer-ledger
     * figure (v1.8.1), a purchase's remaining is the shared supplier-
     * ledger figure (DB v11) — neither is the stored sale/purchase-time
     * snapshot.
     */
    /** Both ledgers' per-invoice remaining maps, paired for the 5-flow combine below. */
    private val remainingMaps = combine(
        salesRepository.observeInvoiceRemaining(),
        purchaseRepository.observePurchaseRemaining()
    ) { salesRemaining, purchaseRemaining -> salesRemaining to purchaseRemaining }

    /** 1.5-A1: false until the merged ledger emits once — «لا فواتير بعد» never precedes data. */
    val entriesLoaded = MutableStateFlow(false)

    val entries: StateFlow<List<InvoiceListEntry>> = combine(
        salesRepository.observeInvoices(),
        purchaseRepository.observePurchases(),
        remainingMaps,
        query,
        filter
    ) { sales, purchases, remainingPair, q, kind ->
        val (remaining, purchaseRemaining) = remainingPair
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
            .map {
                InvoiceListEntry.Purchase(
                    it, purchaseRemaining[it.id] ?: maxOf(0.0, it.total - it.paid)
                )
            }
        val merged = when (kind) {
            InvoiceKindFilter.ALL -> saleEntries + purchaseEntries
            InvoiceKindFilter.SALES -> saleEntries
            InvoiceKindFilter.PURCHASES -> purchaseEntries
        }
        merged.sortedByDescending { it.createdAt }
    }.onEach { entriesLoaded.value = true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** What customers still owe the shop (Σ positive shared-ledger balances). */
    val salesOutstanding: StateFlow<Double> = salesRepository.observeCustomerBalances()
        .map { rows -> rows.sumOf { maxOf(0.0, it.balance) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    /** What the shop still owes its suppliers (Σ positive supplier-ledger balances). */
    val supplierOwed: StateFlow<Double> = purchaseRepository.observeSupplierBalances()
        .map { rows -> rows.sumOf { maxOf(0.0, it.balance) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    /** The page's Excel action is the combined export-all, clearly labeled. */
    suspend fun exportAll(): ExportedFile = exportRepository.exportAll()
}

/**
 * «الفواتير» — ONE register for both invoice kinds (dev.5, owner's
 * information architecture). Design v4 composition («دافئ حرفي»): large
 * Baloo title, sand search pill, warm segmented group, per-segment
 * summary tiles, and WarmCard rows built on a kind-icon squircle
 * (بيع terracotta / شراء olive) + Baloo money totals + brick remaining.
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
    val displayUnit by container.settingsRepository.displayUnit
        .collectAsStateWithLifecycle(initialValue = DisplayUnit.NEW)
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val entriesLoaded by viewModel.entriesLoaded.collectAsStateWithLifecycle()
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
            LargeTitle(
                title = "الفواتير",
                subtitle = if (entriesLoaded) "${Numbers.int(entries.size)} فاتورة" else null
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
            SearchPill(
                value = query,
                onValueChange = { viewModel.query.value = it },
                placeholder = "ابحث برقم الفاتورة أو الاسم…"
            )
            SegmentedGroup(
                options = InvoiceKindFilter.entries.map { it.label },
                selectedIndex = InvoiceKindFilter.entries.indexOf(filter),
                onSelect = { viewModel.filter.value = InvoiceKindFilter.entries[it] }
            )
            // Summary tiles for the visible segment: the money still owed,
            // in the direction(s) the segment shows.
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (filter != InvoiceKindFilter.PURCHASES) {
                    StatTile(
                        label = "مستحق من الزبائن",
                        value = Currency.displayMoney(salesOutstanding, displayUnit),
                        modifier = Modifier.weight(1f),
                        tint = MaterialTheme.colorScheme.primary,
                        icon = Icons.Filled.ReceiptLong
                    )
                }
                if (filter != InvoiceKindFilter.SALES) {
                    StatTile(
                        label = "مستحق للمورّدين",
                        value = Currency.displayMoney(supplierOwed, displayUnit),
                        modifier = Modifier.weight(1f),
                        tint = MaterialTheme.colorScheme.tertiary,
                        icon = Icons.Filled.LocalShipping
                    )
                }
            }
        }

        when {
            !entriesLoaded -> Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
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
                                displayUnit = displayUnit,
                                onClick = { onOpenInvoice(entry.invoice.id) }
                            )
                            is InvoiceListEntry.Purchase -> PurchaseInvoiceRow(
                                purchase = entry.purchase,
                                remaining = entry.remaining,
                                displayUnit = displayUnit,
                                onClick = { onOpenPurchase(entry.purchase.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Kind-icon squircle (v4): sale = peach/terracotta, purchase = olive. */
@Composable
private fun KindCircle(isSale: Boolean) {
    val container = if (isSale) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.tertiaryContainer
    val content = if (isSale) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onTertiaryContainer
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(16.dp))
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
private fun SaleInvoiceRow(
    invoice: InvoiceEntity,
    remaining: Double,
    displayUnit: DisplayUnit,
    onClick: () -> Unit
) {
    WarmCard(onClick = onClick) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            KindCircle(isSale = true)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    invoice.serial,
                    style = MaterialTheme.typography.titleLarge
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
                MoneyText(
                    value = invoice.total,
                    unit = displayUnit,
                    style = MaterialTheme.typography.titleLarge
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // 1.5-A1: the kind is a WORD, not only a colour.
                    KindBadge("بيع", purchase = false)
                    if (invoice.isUsd) MoneyChip("بالدولار $")
                    if (remaining > 0.0) {
                        Text(
                            "المتبقي: ${Currency.displayMoney(remaining, displayUnit)}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            softWrap = false
                        )
                    } else {
                        Text(
                            "مدفوعة",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PurchaseInvoiceRow(
    displayUnit: DisplayUnit,
    purchase: PurchaseInvoiceEntity,
    remaining: Double,
    onClick: () -> Unit
) {
    WarmCard(onClick = onClick) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            KindCircle(isSale = false)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    purchase.serial,
                    style = MaterialTheme.typography.titleLarge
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
                MoneyText(
                    value = purchase.total,
                    unit = displayUnit,
                    style = MaterialTheme.typography.titleLarge
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // 1.5-A1: the kind is a WORD, not only a colour.
                    KindBadge("شراء", purchase = true)
                    if (purchase.isUsd) MoneyChip("بالدولار $")
                    if (remaining > 0.0) {
                        Text(
                            "المتبقي للمورّد: ${Currency.displayMoney(remaining, displayUnit)}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 1,
                            softWrap = false
                        )
                    } else {
                        Text(
                            "مدفوعة",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
            }
        }
    }
}
