package com.louay.storepos.ui.customers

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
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
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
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

    /**
     * Per-customer signed balances (v3 list chips) — the SAME shared-ledger
     * rows behind [customersOutstanding], keyed by customer id. Positive =
     * the customer owes the shop; negative = credit in his favour.
     */
    val customerBalances: StateFlow<Map<Long, Double>> = salesRepository.observeCustomerBalances()
        .map { rows -> rows.associate { it.customerId to it.balance } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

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

    /**
     * Delete refusals (dev.7): the repositories throw when the party has
     * invoices or a balance — surfaced to the screen as a one-shot message
     * instead of dying silently inside the launch.
     */
    private val _deleteError = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val deleteError: SharedFlow<String> = _deleteError.asSharedFlow()

    fun delete(customer: CustomerEntity) {
        viewModelScope.launch {
            runCatching { storeRepository.deleteCustomer(customer) }
                .onFailure { _deleteError.tryEmit(it.message ?: "تعذر الحذف") }
        }
    }

    fun saveSupplier(supplier: SupplierEntity) {
        viewModelScope.launch {
            if (supplier.id == 0L) purchaseRepository.addSupplier(supplier)
            else purchaseRepository.updateSupplier(supplier)
        }
    }

    fun deleteSupplier(supplier: SupplierEntity) {
        viewModelScope.launch {
            runCatching { purchaseRepository.deleteSupplier(supplier) }
                .onFailure { _deleteError.tryEmit(it.message ?: "تعذر الحذف") }
        }
    }

    suspend fun exportCustomers(): ExportedFile = exportRepository.exportCustomers()
}

/** The two segments of the people page (dev.5): customers / suppliers. */
private enum class PeopleTab(val label: String) {
    CUSTOMERS("الزبائن"),
    SUPPLIERS("الموردون")
}

// ---------------------------------------------------------------------------
// Design v3 screen-local anatomy: large title, pill search, connected-pill
// segmented group, summary strip, avatar-initial rows.
// ---------------------------------------------------------------------------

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

/** Avatar circle with the person's initials (first letters of the first two words). */
@Composable
private fun V3Avatar(name: String, supplier: Boolean = false) {
    val initials = remember(name) {
        name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            .take(2).joinToString("") { it.first().toString() }
            .ifBlank { "؟" }
    }
    val container = if (supplier) MaterialTheme.colorScheme.tertiaryContainer
    else MaterialTheme.colorScheme.primaryContainer
    val content = if (supplier) MaterialTheme.colorScheme.onTertiaryContainer
    else MaterialTheme.colorScheme.onPrimaryContainer
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(container),
        contentAlignment = Alignment.Center
    ) {
        Text(
            initials,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = content
        )
    }
}

@Composable
private fun V3PhoneLine(phone: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Filled.Phone, contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            " " + phone,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * «الزبائن والموردون» (dev.5, owner's information architecture): ONE page
 * for every person the shop deals with. Design v3 composition: large
 * title, connected segmented group, summary strip, avatar rows with
 * balance chips, one dominant pill add-action per segment.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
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
    val customerBalances by viewModel.customerBalances.collectAsStateWithLifecycle()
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

    // Delete refusals from the repositories (party has invoices/balance).
    androidx.compose.runtime.LaunchedEffect(viewModel) {
        viewModel.deleteError.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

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
                Modifier.padding(horizontal = 20.dp, vertical = Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "الزبائن والموردون",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (tab == PeopleTab.CUSTOMERS) "${Numbers.int(customers.size)} زبون"
                            else "${Numbers.int(suppliers.size)} مورّد",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (tab == PeopleTab.CUSTOMERS) {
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
                }
                V3SegmentedGroup(
                    options = PeopleTab.entries.map { it.label },
                    selectedIndex = PeopleTab.entries.indexOf(tab),
                    onSelect = { tab = PeopleTab.entries[it]; query = "" }
                )
                // Segment summary strip: the money owed in this segment's direction.
                Surface(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (tab == PeopleTab.CUSTOMERS) "إجمالي المستحق من الزبائن"
                                else "إجمالي المستحق للمورّدين",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "${Numbers.money(if (tab == PeopleTab.CUSTOMERS) customersOutstanding else suppliersOwed)} ل.س",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
                V3SearchPill(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = if (tab == PeopleTab.CUSTOMERS) "ابحث بالاسم أو الرقم…"
                    else "ابحث باسم المورّد أو رقمه…"
                )
            }

            when (tab) {
                PeopleTab.CUSTOMERS -> {
                    when {
                        customers.isEmpty() -> EmptyState(
                            icon = Icons.Filled.People,
                            title = "لا زبائن بعد",
                            modifier = Modifier.weight(1f)
                        )
                        filtered.isEmpty() -> EmptyState(
                            icon = Icons.Filled.Search,
                            title = "لا نتائج",
                            modifier = Modifier.weight(1f)
                        )
                        else -> LazyColumn(
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = Spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(filtered, key = { "customer_${it.id}" }, contentType = { "customer_row" }) { customer ->
                                Box(
                                    Modifier.animateItemPlacement(
                                        spring(dampingRatio = 0.82f, stiffness = 420f)
                                    )
                                ) {
                                    PremiumCard(onClick = { onOpenCustomer(customer.id) }) {
                                        Row(
                                            Modifier.padding(Spacing.md),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            V3Avatar(customer.name)
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text(
                                                    customer.name,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                if (customer.phone.isNotBlank()) {
                                                    V3PhoneLine(customer.phone)
                                                }
                                            }
                                            val balance = customerBalances[customer.id] ?: 0.0
                                            when {
                                                balance > 0.0 ->
                                                    MoneyChip("عليه: ${Numbers.money(balance)} ل.س", debt = true)
                                                balance < 0.0 ->
                                                    MoneyChip("له: ${Numbers.money(-balance)} ل.س", settled = true)
                                                else -> MoneyChip("خالص", settled = true)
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
                }

                PeopleTab.SUPPLIERS -> {
                    when {
                        suppliers.isEmpty() -> EmptyState(
                            icon = Icons.Filled.LocalShipping,
                            title = "لا مورّدين بعد",
                            modifier = Modifier.weight(1f)
                        )
                        filteredSuppliers.isEmpty() -> EmptyState(
                            icon = Icons.Filled.Search,
                            title = "لا نتائج",
                            modifier = Modifier.weight(1f)
                        )
                        else -> LazyColumn(
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = Spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(
                                filteredSuppliers,
                                key = { "supplier_${it.id}" },
                                contentType = { "supplier_row" }
                            ) { supplier ->
                                Box(
                                    Modifier.animateItemPlacement(
                                        spring(dampingRatio = 0.82f, stiffness = 420f)
                                    )
                                ) {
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
        }

        // ONE dominant add action, per segment — v3 pill FAB.
        when (tab) {
            PeopleTab.CUSTOMERS -> ExtendedFloatingActionButton(
                onClick = { editing = null; showDialog = true },
                icon = { Icon(Icons.Filled.PersonAdd, contentDescription = null) },
                text = { Text("إضافة زبون") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
            )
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
                    .padding(20.dp)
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
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            V3Avatar(supplier.name, supplier = true)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    supplier.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (supplier.phone.isNotBlank()) {
                    V3PhoneLine(supplier.phone)
                }
            }
            if (balance > 0.0) {
                MoneyChip("مستحق له: ${Numbers.money(balance)} ل.س", debt = true)
            } else {
                MoneyChip("لا مستحقات", settled = true)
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
