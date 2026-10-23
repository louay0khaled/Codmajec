package com.louay.storepos.ui.customers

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
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.louay.storepos.AppContainer
import com.louay.storepos.data.local.CustomerEntity
import com.louay.storepos.data.local.SupplierBalanceRow
import com.louay.storepos.data.local.SupplierEntity
import com.louay.storepos.data.repo.ExportRepository
import com.louay.storepos.data.repo.ExportedFile
import com.louay.storepos.data.repo.PurchaseRepository
import com.louay.storepos.data.repo.SalesRepository
import com.louay.storepos.data.repo.StoreRepository
import com.louay.storepos.ui.components.CustomerFormDialog
import com.louay.storepos.ui.components.EmptyState
import com.louay.storepos.ui.components.MoneyChip
import com.louay.storepos.ui.components.PremiumCard
import com.louay.storepos.ui.components.PremiumTextField
import com.louay.storepos.ui.components.Spacing
import com.louay.storepos.util.CrashTrap
import com.louay.storepos.util.Numbers
import com.louay.storepos.util.SoundEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CustomersViewModel(
    private val storeRepository: StoreRepository,
    private val exportRepository: ExportRepository,
    salesRepository: SalesRepository,
    private val purchaseRepository: PurchaseRepository
) : ViewModel() {
    // Hardened with the crash trap: a DAO throw degrades to an empty list + recorded
    // evidence instead of an uncaught flow exception killing the process.
    val customers = storeRepository.observeCustomers()
        .catch { e ->
            if (e is CancellationException) throw e
            CrashTrap.recordNonFatal(e, "customers_list")
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Segment summary (customers): Σ positive shared-ledger balances. */
    val customersOutstanding: StateFlow<Double> = salesRepository.observeCustomerBalances()
        .map { rows -> rows.sumOf { maxOf(0.0, it.balance) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    // ---- Suppliers (moved here in dev.5 — they live WITH the customers) ----
    val suppliers: StateFlow<List<SupplierEntity>> = purchaseRepository.observeSuppliers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val supplierBalances: StateFlow<List<SupplierBalanceRow>> =
        purchaseRepository.observeSupplierBalances()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun save(customer: CustomerEntity) {
        viewModelScope.launch {
            if (customer.id == 0L) storeRepository.addCustomer(customer)
            else storeRepository.updateCustomer(customer)
        }
    }

    fun delete(customer: CustomerEntity) {
        viewModelScope.launch { storeRepository.deleteCustomer(customer) }
    }

    fun saveSupplier(supplier: SupplierEntity) {
        viewModelScope.launch {
            if (supplier.id == 0L) purchaseRepository.addSupplier(supplier)
            else purchaseRepository.updateSupplier(supplier)
        }
    }

    fun deleteSupplier(supplier: SupplierEntity) {
        viewModelScope.launch { purchaseRepository.deleteSupplier(supplier) }
    }

    suspend fun exportCustomers(): ExportedFile = exportRepository.exportCustomers()
}

/** The two segments of the people page (dev.5): customers / suppliers. */
private enum class PeopleTab(val label: String) {
    CUSTOMERS("الزبائن"),
    SUPPLIERS("الموردون")
}

/**
 * «الزبائن والموردون» (dev.5, owner's information architecture): ONE page
 * for every person the shop deals with — customers on one segment,
 * suppliers (moved from the purchases section, behavior unchanged) on
 * the other. Each segment carries its own summary strip and its own
 * dominant add action.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomersScreen(
    container: AppContainer,
    onOpenCustomer: (Long) -> Unit
) {
    val viewModel: CustomersViewModel = viewModel(factory = viewModelFactory {
        initializer {
            CustomersViewModel(
                container.storeRepository,
                container.exportRepository,
                container.salesRepository,
                container.purchaseRepository
            )
        }
    })
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val customersOutstanding by viewModel.customersOutstanding.collectAsStateWithLifecycle()
    val suppliers by viewModel.suppliers.collectAsStateWithLifecycle()
    val supplierBalances by viewModel.supplierBalances.collectAsStateWithLifecycle()
    val balanceBySupplier = remember(supplierBalances) {
        supplierBalances.associate { it.supplierId to it.balance }
    }
    val suppliersOwed = remember(supplierBalances) { supplierBalances.sumOf { it.balance } }

    var tab by remember { mutableStateOf(PeopleTab.CUSTOMERS) }
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<CustomerEntity?>(null) }
    var showDialog by remember { mutableStateOf(false) }
    var editingSupplier by remember { mutableStateOf<SupplierEntity?>(null) }
    var showSupplierDialog by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val filtered = remember(customers, query) {
        if (query.isBlank()) customers
        else customers.filter {
            it.name.contains(query.trim(), ignoreCase = true) || it.phone.contains(query.trim())
        }
    }
    val filteredSuppliers = remember(suppliers, query) {
        if (query.isBlank()) suppliers
        else suppliers.filter {
            it.name.contains(query.trim(), ignoreCase = true) || it.phone.contains(query.trim())
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    PeopleTab.entries.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = tab == option,
                            onClick = { tab = option; query = "" },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index, count = PeopleTab.entries.size
                            )
                        ) { Text(option.label) }
                    }
                }
                // Segment summary strip: the money owed in this segment's direction.
                PremiumCard(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (tab == PeopleTab.CUSTOMERS) "إجمالي المستحق من الزبائن"
                                else "إجمالي المستحق للمورّدين",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "${Numbers.money(if (tab == PeopleTab.CUSTOMERS) customersOutstanding else suppliersOwed)} ل.س",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            if (tab == PeopleTab.CUSTOMERS) "${Numbers.int(customers.size)} زبون"
                            else "${Numbers.int(suppliers.size)} مورّد",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            when (tab) {
                PeopleTab.CUSTOMERS -> {
                    Row(
                        modifier = Modifier.padding(horizontal = Spacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                    ) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text("ابحث بالاسم أو الرقم…") },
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
                                    runCatching { viewModel.exportCustomers() }
                                        .onSuccess { exported ->
                                            Toast.makeText(
                                                context,
                                                "تم حفظ ملف الإكسل في ${exported.downloadsLabel}",
                                                Toast.LENGTH_LONG
                                            ).show()
                                            val intent = container.exportRepository.shareIntent(exported.file)
                                            context.startActivity(Intent.createChooser(intent, "مشاركة ملف الزبائن"))
                                        }
                                        .onFailure {
                                            Toast.makeText(context, "فشل التصدير: ${it.message}", Toast.LENGTH_LONG).show()
                                        }
                                    exporting = false
                                }
                            }) {
                                Icon(Icons.Filled.FileDownload, contentDescription = "تصدير إكسل")
                            }
                        }
                    }
                    when {
                        customers.isEmpty() -> EmptyState(
                            icon = Icons.Filled.People,
                            title = "لا زبائن بعد",
                            hint = "أضف زبائنك الدائمين لتتبع ديونهم وفواتيرهم بسهولة.",
                            modifier = Modifier.weight(1f)
                        )
                        filtered.isEmpty() -> EmptyState(
                            icon = Icons.Filled.Search,
                            title = "لا نتائج",
                            hint = "لا يوجد زبون يطابق هذا البحث.",
                            modifier = Modifier.weight(1f)
                        )
                        else -> LazyColumn(
                            contentPadding = PaddingValues(Spacing.md),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(filtered, key = { "customer_${it.id}" }, contentType = { "customer_row" }) { customer ->
                                PremiumCard(onClick = { onOpenCustomer(customer.id) }) {
                                    Row(
                                        Modifier.padding(Spacing.md),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                customer.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    Icons.Filled.Phone, contentDescription = null,
                                                    modifier = Modifier.height(14.dp),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    " " + customer.phone,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        IconButton(onClick = { editing = customer; showDialog = true }) {
                                            Icon(Icons.Filled.Edit, contentDescription = "تعديل")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                PeopleTab.SUPPLIERS -> {
                    Row(
                        modifier = Modifier.padding(horizontal = Spacing.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text("ابحث باسم المورّد أو رقمه…") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    when {
                        suppliers.isEmpty() -> EmptyState(
                            icon = Icons.Filled.LocalShipping,
                            title = "لا مورّدين بعد",
                            hint = "أضف مورّديك لتتبع ما يستحقه عليك المحل لكل واحد منهم.",
                            modifier = Modifier.weight(1f)
                        )
                        filteredSuppliers.isEmpty() -> EmptyState(
                            icon = Icons.Filled.Search,
                            title = "لا نتائج",
                            hint = "لا يوجد مورّد يطابق هذا البحث.",
                            modifier = Modifier.weight(1f)
                        )
                        else -> LazyColumn(
                            contentPadding = PaddingValues(Spacing.md),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(
                                filteredSuppliers,
                                key = { "supplier_${it.id}" },
                                contentType = { "supplier_row" }
                            ) { supplier ->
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

        // ONE dominant add action, per segment.
        when (tab) {
            PeopleTab.CUSTOMERS -> FloatingActionButton(
                onClick = { editing = null; showDialog = true },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(Spacing.md)
            ) {
                Icon(Icons.Filled.PersonAdd, contentDescription = "إضافة زبون")
            }
            PeopleTab.SUPPLIERS -> ExtendedFloatingActionButton(
                onClick = {
                    container.soundManager.play(SoundEvent.CLICK)
                    editingSupplier = null
                    showSupplierDialog = true
                },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("إضافة مورّد") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(Spacing.md)
            )
        }
    }

    if (showDialog) {
        CustomerFormDialog(
            initial = editing,
            onDismiss = { showDialog = false },
            onSave = { customer ->
                viewModel.save(customer)
                showDialog = false
            },
            onDelete = editing?.let { customer ->
                {
                    container.soundManager.play(SoundEvent.DELETE)
                    viewModel.delete(customer)
                    showDialog = false
                }
            }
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
private fun SupplierRow(supplier: SupplierEntity, balance: Double, onEdit: () -> Unit) {
    PremiumCard {
        Row(
            Modifier.padding(Spacing.md),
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
 * Add/edit supplier dialog — moved here WITH the suppliers segment in
 * dev.5 (identical behavior to its dev.4 purchases home): name required,
 * phone optional-but-validated, delete offered on edit. A purchase can
 * also type a NEW supplier inline at creation, so this registry dialog
 * never forces a phone.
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
                    keyboardType = KeyboardType.Phone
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
