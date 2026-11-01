package com.louay.storepos.ui.customers

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.MoneyOff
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
import androidx.compose.material3.Text
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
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
import com.louay.storepos.data.local.PurchaseInvoiceEntity
import com.louay.storepos.data.local.SupplierBalanceRow
import com.louay.storepos.data.local.SupplierEntity
import com.louay.storepos.data.local.SupplierPaymentEntity
import com.louay.storepos.data.repo.ExportRepository
import com.louay.storepos.data.repo.ExportedFile
import com.louay.storepos.data.repo.PurchaseRepository
import com.louay.storepos.data.repo.SalesRepository
import com.louay.storepos.data.repo.StoreRepository
import com.louay.storepos.data.repo.SupplierLedger
import com.louay.storepos.ui.components.CustomerFormDialog
import com.louay.storepos.ui.components.EmptyState
import com.louay.storepos.ui.components.MoneyText
import com.louay.storepos.ui.components.PremiumTextField
import com.louay.storepos.ui.components.SearchPill
import com.louay.storepos.ui.components.SegmentedGroup
import com.louay.storepos.ui.components.Spacing
import com.louay.storepos.ui.components.WarmCard
import com.louay.storepos.ui.theme.BalooFamily
import com.louay.storepos.util.CrashTrap
import com.louay.storepos.util.Currency
import com.louay.storepos.util.DisplayUnit
import com.louay.storepos.util.Numbers
import com.louay.storepos.util.SoundEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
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
    // 1.5-A1: loading ≠ empty + distinct error states for both segments.
    val customersLoaded = MutableStateFlow(false)
    val customersError = MutableStateFlow<String?>(null)
    val suppliersLoaded = MutableStateFlow(false)
    val suppliersError = MutableStateFlow<String?>(null)

    val customers = storeRepository.observeCustomers()
        .onEach {
            customersLoaded.value = true
            customersError.value = null
        }
        .catch { e ->
            if (e is CancellationException) throw e
            CrashTrap.recordNonFatal(e, "customers_list")
            customersError.value = "تعذّر تحميل الزبائن"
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
        .onEach {
            suppliersLoaded.value = true
            suppliersError.value = null
        }
        .catch { e ->
            if (e is CancellationException) throw e
            CrashTrap.recordNonFatal(e, "suppliers_list")
            suppliersError.value = "تعذّر تحميل المورّدين"
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * Per-supplier SIGNED balances from the shared supplier ledger
     * (DB v11) — the same rows behind the segment summary. Positive =
     * the shop owes the supplier; negative = an advance in the shop's
     * favour, exactly like [customerBalances].
     */
    val supplierBalances: StateFlow<List<SupplierBalanceRow>> =
        purchaseRepository.observeSupplierBalances()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // ---- Supplier account streams + settlement (DB v11) ----
    fun supplierLedger(supplierId: Long): Flow<SupplierLedger> =
        purchaseRepository.observeSupplierLedger(supplierId)

    fun supplierPayments(supplierId: Long): Flow<List<SupplierPaymentEntity>> =
        purchaseRepository.observeSupplierPayments(supplierId)

    fun supplierPurchases(supplierId: Long): Flow<List<PurchaseInvoiceEntity>> =
        purchaseRepository.observePurchasesBySupplier(supplierId)

    fun recordSupplierPayment(supplierId: Long, amount: Double) {
        viewModelScope.launch { purchaseRepository.recordSupplierPayment(supplierId, amount) }
    }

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
// Design v4 screen-local anatomy («دافئ حرفي»): sand avatar with Baloo
// initials, a kind chip (زبون peach / مورّد olive) and a sand-circle icon
// action. Search + segmented control come from the shared v4 contract.
// ---------------------------------------------------------------------------

/** Avatar circle with the person's initials (first letters of the first two words). */
@Composable
private fun WarmAvatar(name: String, supplier: Boolean = false) {
    val initials = remember(name) {
        name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            .take(2).joinToString("") { it.first().toString() }
            .ifBlank { "؟" }
    }
    val container = if (supplier) MaterialTheme.colorScheme.tertiaryContainer
    else MaterialTheme.colorScheme.surfaceContainer
    val content = if (supplier) MaterialTheme.colorScheme.onTertiaryContainer
    else MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(container),
        contentAlignment = Alignment.Center
    ) {
        Text(
            initials,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = BalooFamily,
                fontWeight = FontWeight.Bold
            ),
            color = content
        )
    }
}

/** Kind chip on people rows: زبون wears peach, مورّد wears olive. */
@Composable
private fun KindChip(supplier: Boolean) {
    val container = if (supplier) MaterialTheme.colorScheme.tertiaryContainer
    else MaterialTheme.colorScheme.primaryContainer
    val content = if (supplier) MaterialTheme.colorScheme.onTertiaryContainer
    else MaterialTheme.colorScheme.onPrimaryContainer
    Box(
        modifier = Modifier
            .height(com.louay.storepos.ui.components.ChipTokens.HeightCompact)
            .clip(com.louay.storepos.ui.components.ChipTokens.Shape)
            .background(container)
            .padding(horizontal = com.louay.storepos.ui.components.ChipTokens.HorizontalPaddingCompact),
        contentAlignment = Alignment.Center
    ) {
        Text(
            if (supplier) "مورّد" else "زبون",
            style = com.louay.storepos.ui.components.ChipTextStyle,
            fontWeight = FontWeight.Bold,
            color = content,
            maxLines = 1,
            softWrap = false
        )
    }
}

/** Sand-circle icon action (v4): 44dp sand disc, brown icon. */
@Composable
private fun SandIconAction(
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainer),
        contentAlignment = Alignment.Center
    ) {
        IconButton(onClick = onClick, modifier = Modifier.size(44.dp)) { content() }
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
 * for every person the shop deals with. Design v4 composition («دافئ
 * حرفي»): large Baloo title, sand search pill, warm segmented group,
 * paper summary card, WarmCard avatar rows with Baloo money balances,
 * one dominant amber pill add-action per segment.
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
    val displayUnit by container.settingsRepository.displayUnit
        .collectAsStateWithLifecycle(initialValue = DisplayUnit.NEW)
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val customersLoaded by viewModel.customersLoaded.collectAsStateWithLifecycle()
    val customersError by viewModel.customersError.collectAsStateWithLifecycle()
    val suppliersLoaded by viewModel.suppliersLoaded.collectAsStateWithLifecycle()
    val suppliersError by viewModel.suppliersError.collectAsStateWithLifecycle()
    val customersOutstanding by viewModel.customersOutstanding.collectAsStateWithLifecycle()
    val customerBalances by viewModel.customerBalances.collectAsStateWithLifecycle()
    val suppliers by viewModel.suppliers.collectAsStateWithLifecycle()
    val supplierBalances by viewModel.supplierBalances.collectAsStateWithLifecycle()
    val balanceBySupplier = remember(supplierBalances) {
        supplierBalances.associate { it.supplierId to it.balance }
    }
    // Σ of the POSITIVE side only: one supplier's advance never offsets
    // another's payable (the customer segment's rule, mirrored).
    val suppliersOwed = remember(supplierBalances) {
        supplierBalances.sumOf { maxOf(0.0, it.balance) }
    }

    var tab by remember { mutableStateOf(PeopleTab.CUSTOMERS) }
    var query by remember { mutableStateOf("") }
    // 1.5-B: the ~290dp header collapses with scroll — the title row +
    // search stay pinned, while the segmented control + summary card
    // fold away once the list moves, and return on scroll-up. Both
    // segments share one list state; switching tabs scrolls back to top.
    val peopleListState = rememberLazyListState()
    val peopleHeaderCollapsed by remember {
        derivedStateOf {
            peopleListState.firstVisibleItemIndex > 0 ||
                peopleListState.firstVisibleItemScrollOffset > 0
        }
    }
    var editing by remember { mutableStateOf<CustomerEntity?>(null) }
    var showDialog by remember { mutableStateOf(false) }
    var editingSupplier by remember { mutableStateOf<SupplierEntity?>(null) }
    var showSupplierDialog by remember { mutableStateOf(false) }
    // Supplier account + settlement (DB v11): the account dialog is the
    // suppliers' equivalent of the customer detail screen.
    var accountSupplier by remember { mutableStateOf<SupplierEntity?>(null) }
    var settleSupplier by remember { mutableStateOf<SupplierEntity?>(null) }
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
                Modifier.padding(horizontal = 20.dp, vertical = Spacing.sm)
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
                            SandIconAction(onClick = {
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
                Spacer(Modifier.height(Spacing.md))
                // 1.5-B: collapsible block — segmented control + summary card.
                AnimatedVisibility(
                    visible = !peopleHeaderCollapsed,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                SegmentedGroup(
                    options = PeopleTab.entries.map { it.label },
                    selectedIndex = PeopleTab.entries.indexOf(tab),
                    onSelect = {
                        tab = PeopleTab.entries[it]
                        query = ""
                        scope.launch { peopleListState.scrollToItem(0) }
                    }
                )
                // Segment summary card: the money owed in this segment's direction.
                WarmCard(Modifier.fillMaxWidth()) {
                    Text(
                        if (tab == PeopleTab.CUSTOMERS) "إجمالي المستحق من الزبائن"
                        else "إجمالي المستحق للمورّدين",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    MoneyText(
                        value = if (tab == PeopleTab.CUSTOMERS) customersOutstanding else suppliersOwed,
                        unit = displayUnit,
                        style = MaterialTheme.typography.headlineSmall
                    )
                }
                } // collapsible Column
                } // AnimatedVisibility
                Spacer(Modifier.height(Spacing.md))
                SearchPill(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = if (tab == PeopleTab.CUSTOMERS) "ابحث بالاسم أو الرقم…"
                    else "ابحث باسم المورّد أو رقمه…"
                )
            }

            when (tab) {
                PeopleTab.CUSTOMERS -> {
                    when {
                        customersError != null -> EmptyState(
                            icon = Icons.Filled.ErrorOutline,
                            title = "تعذّر تحميل الزبائن",
                            hint = "حدث خطأ أثناء القراءة — أعد فتح الشاشة، وإذا تكرّر فأعد تشغيل التطبيق",
                            modifier = Modifier.weight(1f)
                        )
                        !customersLoaded -> Box(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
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
                            state = peopleListState,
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
                                    WarmCard(onClick = { onOpenCustomer(customer.id) }) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            WarmAvatar(customer.name)
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Text(
                                                        customer.name,
                                                        style = MaterialTheme.typography.titleMedium.copy(
                                                            fontFamily = BalooFamily,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    )
                                                    KindChip(supplier = false)
                                                }
                                                if (customer.phone.isNotBlank()) {
                                                    V3PhoneLine(customer.phone)
                                                }
                                            }
                                            val balance = customerBalances[customer.id] ?: 0.0
                                            when {
                                                balance > 0.0 -> Column(horizontalAlignment = Alignment.End) {
                                                    Text(
                                                        "عليه",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.error
                                                    )
                                                    MoneyText(
                                                        value = balance,
                        unit = displayUnit,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        color = MaterialTheme.colorScheme.error
                                                    )
                                                }
                                                balance < 0.0 -> Column(horizontalAlignment = Alignment.End) {
                                                    Text(
                                                        "له",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.tertiary
                                                    )
                                                    MoneyText(
                                                        value = -balance,
                        unit = displayUnit,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        color = MaterialTheme.colorScheme.tertiary
                                                    )
                                                }
                                                else -> Text(
                                                    "خالص",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.tertiary
                                                )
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
                        suppliersError != null -> EmptyState(
                            icon = Icons.Filled.ErrorOutline,
                            title = "تعذّر تحميل المورّدين",
                            hint = "حدث خطأ أثناء القراءة — أعد فتح الشاشة، وإذا تكرّر فأعد تشغيل التطبيق",
                            modifier = Modifier.weight(1f)
                        )
                        !suppliersLoaded -> Box(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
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
                            state = peopleListState,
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
                                        displayUnit = displayUnit,
                                        onEdit = { editingSupplier = supplier; showSupplierDialog = true },
                                        onOpen = { accountSupplier = supplier }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // ONE dominant add action, per segment — v4 amber pill FAB.
        when (tab) {
            PeopleTab.CUSTOMERS -> ExtendedFloatingActionButton(
                onClick = { editing = null; showDialog = true },
                icon = { Icon(Icons.Filled.PersonAdd, contentDescription = null) },
                text = { Text("إضافة زبون") },
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
                shape = CircleShape,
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
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
                shape = CircleShape,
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

    accountSupplier?.let { supplier ->
        SupplierAccountDialog(
            viewModel = viewModel,
            supplier = supplier,
            displayUnit = displayUnit,
            onDismiss = { accountSupplier = null },
            onSettle = { settleSupplier = supplier }
        )
    }

    settleSupplier?.let { supplier ->
        SupplierSettleDialog(
            supplierName = supplier.name,
            outstanding = maxOf(0.0, balanceBySupplier[supplier.id] ?: 0.0),
            displayUnit = displayUnit,
            onDismiss = { settleSupplier = null },
            onConfirm = { amount ->
                viewModel.recordSupplierPayment(supplier.id, amount)
                container.soundManager.play(SoundEvent.PAYMENT)
                settleSupplier = null
            }
        )
    }
}

@Composable
private fun SupplierRow(
    supplier: SupplierEntity,
    balance: Double,
    displayUnit: DisplayUnit,
    onEdit: () -> Unit,
    onOpen: () -> Unit
) {
    WarmCard(onClick = onOpen) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            WarmAvatar(supplier.name, supplier = true)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        supplier.name,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = BalooFamily,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    KindChip(supplier = true)
                }
                if (supplier.phone.isNotBlank()) {
                    V3PhoneLine(supplier.phone)
                }
            }
            when {
                balance > 0.0 -> Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "مستحق له",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    MoneyText(
                        value = balance,
                        unit = displayUnit,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                // Overpaid supplier (DB v11): the signed ledger balance is
                // shown truthfully as an advance in the shop's favour —
                // the mirror of the customer row's «له» credit branch.
                balance < 0.0 -> Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "لنا عنده",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    MoneyText(
                        value = -balance,
                        unit = displayUnit,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                else -> Text(
                    "لا مستحقات",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = "تعديل")
            }
        }
    }
}

/**
 * «تسديد دفعة» for a supplier (DB v11) — the field-for-field twin of the
 * customer settlement dialog in CustomerDetailScreen: SYP amount only
 * (the customer dialog has no currency switching, so neither does this),
 * validated against the supplier's live outstanding. Shared by the
 * suppliers segment and the purchase detail screen — a settlement is
 * supplier-level money in both places, like the customer's.
 */
@Composable
fun SupplierSettleDialog(
    supplierName: String,
    outstanding: Double,
    displayUnit: DisplayUnit,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit
) {
    var amountText by remember { mutableStateOf("") }
    var payError by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.MoneyOff, contentDescription = null) },
        title = { Text("تسديد دفعة") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("المورّد: $supplierName")
                Text("المستحق الحالي: ${Currency.displayMoney(outstanding, displayUnit)}")
                // 1.5-A1: the settlement's scope is stated, not implied —
                // a supplier payment distributes over his OLDEST invoices
                // first (FIFO), exactly like the ledger does.
                Text(
                    "تُوزَّع الدفعة على فواتير المورّد الأقدم أولًا",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PremiumTextField(
                    value = amountText,
                    onValueChange = { amountText = Numbers.sanitizeDecimal(it); payError = null },
                    label = "مبلغ الدفعة (${Currency.displayUnitLabel(displayUnit)})",
                    keyboardType = KeyboardType.Decimal
                )
                // 1.5-A1: one-tap full settlement.
                TextButton(onClick = {
                    amountText = Numbers.editable(Currency.toDisplay(outstanding, displayUnit))
                    payError = null
                }) { Text("تسديد كامل") }
                payError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            // 1.5-A1: the money action is a FILLED button, not a text link.
            Button(
                onClick = {
                    // v1.3: the field is denominated in the display unit —
                    // convert back to canonical OLD before validating/storing.
                    val amount = Currency.fromDisplay(Numbers.parseDecimal(amountText), displayUnit)
                    when {
                        amount <= 0.0 -> payError = "أدخل مبلغًا صحيحًا أكبر من صفر"
                        amount > outstanding + 0.001 -> payError = "المبلغ أكبر من المستحق الحالي"
                        else -> onConfirm(amount)
                    }
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) { Text("تسجيل الدفعة") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

/**
 * Supplier account dialog (DB v11) — the suppliers' equivalent of the
 * customer detail screen, in dialog form (suppliers have no detail
 * screen): ledger summary, purchase history with truthful per-invoice
 * remaining, and the settlements history. All figures come from the
 * shared [SupplierLedger], never from stored per-invoice remaining.
 */
@Composable
private fun SupplierAccountDialog(
    viewModel: CustomersViewModel,
    supplier: SupplierEntity,
    displayUnit: DisplayUnit,
    onDismiss: () -> Unit,
    onSettle: () -> Unit
) {
    val ledger by remember(supplier.id) { viewModel.supplierLedger(supplier.id) }
        .collectAsStateWithLifecycle(initialValue = null)
    val payments by remember(supplier.id) { viewModel.supplierPayments(supplier.id) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val purchases by remember(supplier.id) { viewModel.supplierPurchases(supplier.id) }
        .collectAsStateWithLifecycle(initialValue = emptyList())

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text(supplier.name) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val current = ledger
                if (current != null) {
                    AccountFigureRow("إجمالي المشتريات", Currency.displayMoney(current.totalPurchases, displayUnit))
                    AccountFigureRow("المدفوع عند الشراء", Currency.displayMoney(current.paidAtPurchase, displayUnit))
                    AccountFigureRow("تسديدات لاحقة", Currency.displayMoney(current.settlements, displayUnit))
                    if (current.creditAmount > 0.0) {
                        AccountFigureRow(
                            "رصيد لنا عند المورّد",
                            Currency.displayMoney(current.creditAmount, displayUnit)
                        )
                    } else {
                        AccountFigureRow(
                            "المستحق الحالي",
                            Currency.displayMoney(current.outstanding, displayUnit)
                        )
                    }
                }
                if (purchases.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "فواتير الشراء",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    purchases.forEach { purchase ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(purchase.serial, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    Numbers.formatDate(purchase.createdAt),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    Currency.displayMoney(purchase.total, displayUnit),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "المتبقي ${Currency.displayMoney(current?.remainingFor(purchase.id) ?: 0.0, displayUnit)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                if (payments.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "سجل الدفعات",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    payments.forEach { payment ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    payment.note.ifBlank { "دفعة" },
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    Numbers.formatDateTime(payment.createdAt),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                Currency.displayMoney(payment.amount, displayUnit),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                if (purchases.isEmpty() && payments.isEmpty()) {
                    Text(
                        "لا فواتير ولا دفعات بعد",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onSettle,
                enabled = (ledger?.outstanding ?: 0.0) > 0.0
            ) { Text("تسديد دفعة") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إغلاق") }
        }
    )
}

/** One label/value line of the supplier account summary. */
@Composable
private fun AccountFigureRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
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
        shape = RoundedCornerShape(28.dp),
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
