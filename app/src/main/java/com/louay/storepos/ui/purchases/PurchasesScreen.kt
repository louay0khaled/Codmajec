package com.louay.storepos.ui.purchases

import android.content.Intent
import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.louay.storepos.data.local.PurchaseInvoiceEntity
import com.louay.storepos.data.local.SupplierBalanceRow
import com.louay.storepos.data.local.SupplierEntity
import com.louay.storepos.data.repo.ExportedFile
import com.louay.storepos.data.repo.ExportRepository
import com.louay.storepos.data.repo.PurchaseRepository
import com.louay.storepos.ui.components.EmptyState
import com.louay.storepos.ui.components.MoneyChip
import com.louay.storepos.ui.components.PremiumCard
import com.louay.storepos.ui.components.PremiumTextField
import com.louay.storepos.util.Numbers
import com.louay.storepos.util.SoundEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PurchasesViewModel(
    private val purchaseRepository: PurchaseRepository,
    private val exportRepository: ExportRepository
) : ViewModel() {

    val query = MutableStateFlow("")

    /** Purchase register, newest first, filtered by serial or supplier name. */
    val purchases: StateFlow<List<PurchaseInvoiceEntity>> = combine(
        purchaseRepository.observePurchases(), query
    ) { all, q ->
        if (q.isBlank()) all
        else all.filter {
            it.serial.contains(q.trim(), ignoreCase = true) ||
                it.supplierName.contains(q.trim(), ignoreCase = true)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val suppliers: StateFlow<List<SupplierEntity>> = purchaseRepository.observeSuppliers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Outstanding per supplier (SQL aggregate — what the shop owes each). */
    val balances: StateFlow<List<SupplierBalanceRow>> =
        purchaseRepository.observeSupplierBalances()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun saveSupplier(supplier: SupplierEntity) {
        viewModelScope.launch {
            if (supplier.id == 0L) purchaseRepository.addSupplier(supplier)
            else purchaseRepository.updateSupplier(supplier)
        }
    }

    fun deleteSupplier(supplier: SupplierEntity) {
        viewModelScope.launch { purchaseRepository.deleteSupplier(supplier) }
    }

    suspend fun exportPurchases(): ExportedFile = exportRepository.exportPurchases()
}

/** The two segments of the purchases section (spec: suppliers live INSIDE purchases). */
private enum class PurchasesTab(val label: String) {
    INVOICES("فواتير الشراء"),
    SUPPLIERS("المورّدون")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PurchasesScreen(
    container: AppContainer,
    onOpenPurchase: (Long) -> Unit,
    onCreatePurchase: () -> Unit
) {
    val viewModel: PurchasesViewModel = viewModel(factory = viewModelFactory {
        initializer { PurchasesViewModel(container.purchaseRepository, container.exportRepository) }
    })
    val purchases by viewModel.purchases.collectAsStateWithLifecycle()
    val suppliers by viewModel.suppliers.collectAsStateWithLifecycle()
    val balances by viewModel.balances.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val balanceBySupplier = remember(balances) { balances.associate { it.supplierId to it.balance } }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var tab by remember { mutableStateOf(PurchasesTab.INVOICES) }
    var exporting by remember { mutableStateOf(false) }
    var editingSupplier by remember { mutableStateOf<SupplierEntity?>(null) }
    var showSupplierDialog by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // Segment switch: invoices / suppliers (one section, two faces).
            SingleChoiceSegmentedButtonRow(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                PurchasesTab.entries.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = tab == option,
                        onClick = { tab = option },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index, count = PurchasesTab.entries.size
                        )
                    ) { Text(option.label) }
                }
            }

            when (tab) {
                PurchasesTab.INVOICES -> {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { viewModel.query.value = it },
                            placeholder = { Text("ابحث برقم الفاتورة أو اسم المورّد…") },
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
                                    runCatching { viewModel.exportPurchases() }
                                        .onSuccess { exported ->
                                            Toast.makeText(
                                                context,
                                                "تم حفظ ملف الإكسل في ${exported.downloadsLabel}",
                                                Toast.LENGTH_LONG
                                            ).show()
                                            val intent = container.exportRepository.shareIntent(exported.file)
                                            context.startActivity(
                                                Intent.createChooser(intent, "مشاركة ملف المشتريات")
                                            )
                                        }
                                        .onFailure {
                                            Toast.makeText(
                                                context, "فشل التصدير: ${it.message}",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    exporting = false
                                }
                            }) {
                                Icon(Icons.Filled.FileDownload, contentDescription = "تصدير إكسل")
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    when {
                        purchases.isEmpty() && query.isBlank() -> EmptyState(
                            icon = Icons.Filled.ReceiptLong,
                            title = "لا فواتير شراء بعد",
                            hint = "سجّل أول عملية استيراد بضاعة من زر «فاتورة شراء جديدة».",
                            modifier = Modifier.weight(1f)
                        )
                        purchases.isEmpty() -> EmptyState(
                            icon = Icons.Filled.SearchOff,
                            title = "لا نتائج مطابقة",
                            hint = "جرّب رقم فاتورة أو اسم مورّد مختلفًا.",
                            modifier = Modifier.weight(1f)
                        )
                        else -> LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(purchases, key = { "purchase_${it.id}" }, contentType = { "purchase_row" }) { purchase ->
                                PurchaseRow(purchase) { onOpenPurchase(purchase.id) }
                            }
                        }
                    }
                }

                PurchasesTab.SUPPLIERS -> {
                    if (suppliers.isEmpty()) {
                        EmptyState(
                            icon = Icons.Filled.LocalShipping,
                            title = "لا مورّدين بعد",
                            hint = "أضف مورّديك لتتبع ما تستحقه عليك المحل لكل واحد منهم.",
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(suppliers, key = { "supplier_${it.id}" }, contentType = { "supplier_row" }) { supplier ->
                                SupplierRow(
                                    supplier = supplier,
                                    balance = balanceBySupplier[supplier.id] ?: 0.0,
                                    onEdit = { editingSupplier = supplier; showSupplierDialog = true }
                                )
                            }
                        }
                    }
                }
            }
        }

        // ONE dominant primary action per segment (overhaul rule).
        ExtendedFloatingActionButton(
            onClick = {
                container.soundManager.play(SoundEvent.CLICK)
                when (tab) {
                    PurchasesTab.INVOICES -> onCreatePurchase()
                    PurchasesTab.SUPPLIERS -> {
                        editingSupplier = null
                        showSupplierDialog = true
                    }
                }
            },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = {
                Text(
                    when (tab) {
                        PurchasesTab.INVOICES -> "فاتورة شراء جديدة"
                        PurchasesTab.SUPPLIERS -> "إضافة مورّد"
                    }
                )
            },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        )
    }

    if (showSupplierDialog) {
        SupplierFormDialog(
            initial = editingSupplier,
            onDismiss = { showSupplierDialog = false },
            onSave = { supplier ->
                viewModel.saveSupplier(supplier)
                showSupplierDialog = false
            },
            onDelete = editingSupplier?.let { supplier ->
                {
                    container.soundManager.play(SoundEvent.DELETE)
                    viewModel.deleteSupplier(supplier)
                    showSupplierDialog = false
                }
            }
        )
    }
}

@Composable
private fun PurchaseRow(purchase: PurchaseInvoiceEntity, onClick: () -> Unit) {
    PremiumCard(onClick = onClick) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(purchase.serial, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyChip("المدفوع: ${Numbers.money(purchase.paid)}")
                if (purchase.remaining > 0.0) {
                    MoneyChip("المتبقي للمورّد: ${Numbers.money(purchase.remaining)}", debt = true)
                } else {
                    MoneyChip("مسددة بالكامل", settled = true)
                }
                if (purchase.isUsd) {
                    MoneyChip("بالدولار $")
                }
            }
        }
    }
}

@Composable
private fun SupplierRow(supplier: SupplierEntity, balance: Double, onEdit: () -> Unit) {
    PremiumCard {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    supplier.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (supplier.phone.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Phone, contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            " " + supplier.phone,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (balance > 0.0) {
                    MoneyChip("مستحق له: ${Numbers.money(balance)} ل.س", debt = true)
                } else {
                    MoneyChip("لا مستحقات", settled = true)
                }
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = "تعديل")
            }
        }
    }
}

/**
 * Add/edit supplier dialog — the exact mirror of the shared
 * CustomerFormDialog (name required, phone optional-but-validated, delete
 * offered on edit). Kept local to purchases because the supplier rules
 * differ in one place: a purchase can type a NEW supplier inline at
 * creation, so this registry dialog never forces a phone.
 */
@Composable
fun SupplierFormDialog(
    initial: SupplierEntity?,
    onDismiss: () -> Unit,
    onSave: (SupplierEntity) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var phone by remember { mutableStateOf(initial?.phone ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "إضافة مورّد" else "تعديل مورّد") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PremiumTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = "اسم المورّد"
                )
                PremiumTextField(
                    value = phone,
                    onValueChange = { phone = Numbers.sanitizePhone(it); error = null },
                    label = "رقم الهاتف",
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone
                )
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("حذف هذا المورّد", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when {
                    name.isBlank() -> error = "اسم المورّد مطلوب"
                    phone.isNotBlank() && !Numbers.isValidPhone(phone) ->
                        error = "أدخل رقم هاتف صحيح (7 إلى 15 رقمًا)"
                    else -> onSave(
                        SupplierEntity(
                            id = initial?.id ?: 0,
                            name = name.trim(),
                            phone = phone,
                            createdAt = initial?.createdAt ?: System.currentTimeMillis()
                        )
                    )
                }
            }) { Text("حفظ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
