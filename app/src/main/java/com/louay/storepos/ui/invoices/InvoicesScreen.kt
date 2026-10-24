package com.louay.storepos.ui.invoices

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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

/**
 * «الفواتير» — ONE register for both invoice kinds (dev.5, owner's
 * information architecture). Replaces the separate sales/purchases lists:
 * filter segments [الكل | مبيعات | مشتريات], one mixed chronological list,
 * a summary strip for the visible segment (what is still owed, in each
 * direction), and the combined Excel export.
 */
@OptIn(ExperimentalMaterial3Api::class)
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
            Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm)
        ) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                InvoiceKindFilter.entries.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = filter == option,
                        onClick = { viewModel.filter.value = option },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index, count = InvoiceKindFilter.entries.size
                        )
                    ) { Text(option.label) }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { viewModel.query.value = it },
                    placeholder = { Text("ابحث برقم الفاتورة أو الاسم…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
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
            // Summary strip for the visible segment: the money still owed,
            // in the direction(s) the segment shows.
            PremiumCard(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md)
                ) {
                    if (filter != InvoiceKindFilter.PURCHASES) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "مستحق من الزبائن",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "${Numbers.money(salesOutstanding)} ل.س",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (filter != InvoiceKindFilter.SALES) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "مستحق للمورّدين",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "${Numbers.money(supplierOwed)} ل.س",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        when {
            entries.isEmpty() && query.isBlank() -> EmptyState(
                icon = Icons.Filled.ReceiptLong,
                title = "لا فواتير بعد",
                hint = "ستظهر هنا فواتير البيع والشراء معًا في سجل واحد.",
                modifier = Modifier.weight(1f)
            )
            entries.isEmpty() -> EmptyState(
                icon = Icons.Filled.SearchOff,
                title = "لا نتائج مطابقة",
                hint = "جرّب رقم فاتورة أو اسمًا مختلفًا.",
                modifier = Modifier.weight(1f)
            )
            else -> LazyColumn(
                contentPadding = PaddingValues(Spacing.md),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                modifier = Modifier.weight(1f)
            ) {
                items(entries, key = { it.stableKey }, contentType = { "invoice_entry" }) { entry ->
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

/** «بيع» / «شراء» kind badge — the two kinds read differently at a glance. */
@Composable
private fun KindBadge(isSale: Boolean) {
    val color = if (isSale) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.tertiary
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            if (isSale) Icons.Filled.PointOfSale else Icons.Filled.LocalShipping,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(13.dp)
        )
        Text(
            if (isSale) "بيع" else "شراء",
            style = MaterialTheme.typography.labelMedium,
            color = color,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SaleInvoiceRow(invoice: InvoiceEntity, remaining: Double, onClick: () -> Unit) {
    PremiumCard(onClick = onClick) {
        Column(
            Modifier.padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    KindBadge(isSale = true)
                    Text(invoice.serial, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Text(
                    Numbers.formatDateTime(invoice.createdAt),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(invoice.customerName, style = MaterialTheme.typography.bodyLarge)
                Text(
                    Numbers.money(invoice.total) + " ل.س",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                MoneyChip("المدفوع: ${Numbers.money(invoice.paid)}")
                if (remaining > 0.0) {
                    MoneyChip("المتبقي: ${Numbers.money(remaining)}", debt = true)
                } else {
                    MoneyChip("مسددة بالكامل", settled = true)
                }
                if (invoice.isUsd) MoneyChip("بالدولار $")
            }
        }
    }
}

@Composable
private fun PurchaseInvoiceRow(purchase: PurchaseInvoiceEntity, onClick: () -> Unit) {
    PremiumCard(onClick = onClick) {
        Column(
            Modifier.padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    KindBadge(isSale = false)
                    Text(purchase.serial, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Text(
                    Numbers.formatDateTime(purchase.createdAt),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(purchase.supplierName, style = MaterialTheme.typography.bodyLarge)
                Text(
                    Numbers.money(purchase.total) + " ل.س",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                MoneyChip("المدفوع: ${Numbers.money(purchase.paid)}")
                if (purchase.remaining > 0.0) {
                    MoneyChip("المتبقي للمورّد: ${Numbers.money(purchase.remaining)}", debt = true)
                } else {
                    MoneyChip("مسددة بالكامل", settled = true)
                }
                if (purchase.isUsd) MoneyChip("بالدولار $")
            }
        }
    }
}
