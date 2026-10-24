package com.louay.storepos.ui.dashboard

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.louay.storepos.AppContainer
import com.louay.storepos.data.local.DayRevenueRow
import com.louay.storepos.data.local.DebtorRow
import com.louay.storepos.data.local.PeriodFigures
import com.louay.storepos.data.local.PurchasePeriodFigures
import com.louay.storepos.data.local.TopProductRow
import com.louay.storepos.data.repo.LowStockEntry
import com.louay.storepos.data.repo.PurchaseRepository
import com.louay.storepos.data.repo.SalesRepository
import com.louay.storepos.data.repo.StoreRepository
import com.louay.storepos.data.repo.computeLowStockEntries
import com.louay.storepos.data.session.SessionRepository
import com.louay.storepos.data.session.SettingsRepository
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Store
import com.louay.storepos.ui.components.LocalAnimationsEnabled
import com.louay.storepos.ui.components.LogoImage
import com.louay.storepos.ui.components.ShimmerBox
import com.louay.storepos.ui.components.animatedPress
import com.louay.storepos.ui.components.primaryGradient
import com.louay.storepos.ui.components.StatusBadge
import com.louay.storepos.ui.components.entranceRise
import com.louay.storepos.ui.theme.AccentRed
import com.louay.storepos.util.Numbers
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DashboardStats(
    val productCount: Int,
    val customerCount: Int,
    /** Σ POSITIVE customer balances only (v1.8.1 shared ledger model). */
    val outstandingDebts: Double,
    /** Σ |NEGATIVE customer balances| — money the shop owes its customers. */
    val customerCredits: Double = 0.0
)

/** Filter for the dashboard's low-stock section (moved here with it in v1.7). */
enum class LowStockFilter(val label: String) { ALL("الكل"), LOW("منخفض"), OUT("نافد") }

/** The three study periods of the dashboard's economic overview (v1.8). */
enum class StudyPeriod(val label: String) { TODAY("اليوم"), WEEK("هذا الأسبوع"), MONTH("هذا الشهر") }

/** One bar of the 7-day revenue strip: Arabic weekday label + that day's revenue. */
data class DayBar(val label: String, val revenue: Double)

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(
    storeRepository: StoreRepository,
    salesRepository: SalesRepository,
    sessionRepository: SessionRepository,
    private val settingsRepository: SettingsRepository,
    purchaseRepository: PurchaseRepository
) : ViewModel() {

    // ---- Period boundaries: local day / ISO week (Monday) / calendar month.
    private data class Bounds(val from: Long, val to: Long)

    private fun startOfToday(): Calendar = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    private fun bounds(period: StudyPeriod): Bounds {
        val cal = startOfToday()
        when (period) {
            StudyPeriod.TODAY -> Unit
            StudyPeriod.WEEK -> {
                // Days since Monday (ISO week start): Mon=0 … Sun=6.
                val shift = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
                cal.add(Calendar.DAY_OF_YEAR, -shift)
            }
            StudyPeriod.MONTH -> cal.set(Calendar.DAY_OF_MONTH, 1)
        }
        val from = cal.timeInMillis
        val toCal = (cal.clone() as Calendar).apply {
            when (period) {
                StudyPeriod.TODAY -> add(Calendar.DAY_OF_YEAR, 1)
                StudyPeriod.WEEK -> add(Calendar.DAY_OF_YEAR, 7)
                StudyPeriod.MONTH -> add(Calendar.MONTH, 1)
            }
        }
        return Bounds(from, toCal.timeInMillis)
    }

    // Period bounds are derived from the CURRENT date at every emission
    // (dev.7 audit): the pre-fix bounds were frozen vals computed once at
    // ViewModel creation, so a dashboard left open across midnight studied
    // yesterday forever. A one-minute ticker re-derives them; every
    // period-driven flow below flatMapLatests on this state.
    private data class AllBounds(val today: Bounds, val week: Bounds, val month: Bounds)

    private fun allBounds() = AllBounds(
        bounds(StudyPeriod.TODAY), bounds(StudyPeriod.WEEK), bounds(StudyPeriod.MONTH)
    )

    private val boundsState = MutableStateFlow(allBounds())

    init {
        viewModelScope.launch {
            while (true) {
                delay(60_000)
                boundsState.value = allBounds()
            }
        }
    }

    // Debts vs customer credits (v1.8.1): the two signed sides of the shared
    // per-customer balances (PaymentDao.observeCustomerBalances — returns
    // deducted, lump مرتجع rows excluded, refunded cash added back). Debts
    // sum the POSITIVE balances only; credits sum the absolute NEGATIVE
    // ones. No single clamped figure anywhere.
    val stats: StateFlow<DashboardStats?> = combine(
        storeRepository.observeProductCount(),
        storeRepository.observeCustomerCount(),
        salesRepository.observeCustomerBalances()
    ) { products, customers, balances ->
        DashboardStats(
            productCount = products,
            customerCount = customers,
            outstandingDebts = balances.sumOf { maxOf(0.0, it.balance) },
            customerCredits = balances.sumOf { maxOf(0.0, -it.balance) }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val session = sessionRepository.session

    /** Figures for TODAY / WEEK / MONTH, indexed by [StudyPeriod.ordinal]. */
    val figures: StateFlow<List<PeriodFigures>?> = boundsState.flatMapLatest { b ->
        combine(
            salesRepository.observePeriodFigures(b.today.from, b.today.to),
            salesRepository.observePeriodFigures(b.week.from, b.week.to),
            salesRepository.observePeriodFigures(b.month.from, b.month.to)
        ) { today, week, month -> listOf(today, week, month) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // ---- Buying side (v1.2-dev.4): what the shop owes its suppliers, and
    // today's purchasing volume — the payables half of the hero row. ----
    /** Σ outstanding supplier balances (one SQL aggregate in the DAO). */
    val supplierPayables: StateFlow<Double> = purchaseRepository.observeSupplierBalances()
        .map { rows -> rows.sumOf { it.balance } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    /** Today's purchase count + total (DB v6 period aggregate). */
    val todayPurchases: StateFlow<PurchasePeriodFigures?> = boundsState.flatMapLatest { b ->
        purchaseRepository.observePurchasePeriodFigures(b.today.from, b.today.to)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** The period the owner is currently studying (drives both money cards). */
    val period = MutableStateFlow(StudyPeriod.TODAY)

    /** Best sellers of the current calendar month. */
    val topProducts: StateFlow<List<TopProductRow>> = boundsState.flatMapLatest { b ->
        salesRepository.observeTopProducts(b.month.from, b.month.to)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Biggest debtors across all time (shared ledger balances, v1.8.1). */
    val topDebtors: StateFlow<List<DebtorRow>> = salesRepository.observeTopDebtors()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Revenue of the last 7 local days (oldest → today), zero-filled. */
    val weekBars: StateFlow<List<DayBar>> = boundsState.flatMapLatest { b ->
        salesRepository.observeDailyRevenue(b.today.from - 6 * 86_400_000L, b.today.to)
    }.map { rows -> buildDayBars(rows) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Stock valuation (dev.7): BOTH figures sum the ONE shared pool model
    // (StockValuation) — variant pools at the variants' own prices, pegged
    // pools resolved at the current quote — identical to the Inventory
    // header and the Excel summary by construction. (The old SQL
    // aggregates stay in the DAO but are no longer consumed anywhere.)
    private val poolsWithRate = combine(
        storeRepository.observeStockPools(),
        settingsRepository.usdEnabled,
        settingsRepository.lastRateQuote
    ) { pools, usdOn, quote -> pools to (if (usdOn) quote?.sellOld else null) }

    /** Inventory value at cost (purchase prices), over the shared pools. */
    val inventoryCostValue: StateFlow<Double?> = poolsWithRate
        .map { (pools, _) -> pools.sumOf { it.costValue } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Inventory value at sell prices beside the cost — peg-aware (DB v8). */
    val inventorySaleValue: StateFlow<Double?> = poolsWithRate
        .map { (pools, rate) -> pools.sumOf { it.saleValue(rate) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private fun buildDayBars(rows: List<DayRevenueRow>): List<DayBar> {
        val byDay = rows.associate { it.day to it.revenue }
        val keyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val dayNames = mapOf(
            Calendar.SUNDAY to "الأحد",
            Calendar.MONDAY to "الاثنين",
            Calendar.TUESDAY to "الثلاثاء",
            Calendar.WEDNESDAY to "الأربعاء",
            Calendar.THURSDAY to "الخميس",
            Calendar.FRIDAY to "الجمعة",
            Calendar.SATURDAY to "السبت"
        )
        return (6 downTo 0).map { daysBack ->
            val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -daysBack) }
            DayBar(
                label = dayNames[cal.get(Calendar.DAY_OF_WEEK)] ?: "",
                revenue = byDay[keyFormat.format(cal.time)] ?: 0.0
            )
        }
    }

    // Low-stock section (v1.7 — relocated from its standalone v1.6 page by
    // owner request). SAME single source as before: computeLowStockEntries
    // over products+variants with the settings threshold; the section's count
    // chip counts exactly this list, like the old drawer badge did.
    val lowStockThreshold: StateFlow<Double> = settingsRepository.lowStockThreshold
        .stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(5000),
            SettingsRepository.DEFAULT_LOW_STOCK_THRESHOLD
        )

    val lowStockEntries: StateFlow<List<LowStockEntry>> = combine(
        storeRepository.observeProductsWithStock(),
        storeRepository.observeAllVariants(),
        lowStockThreshold
    ) { products, variants, t -> computeLowStockEntries(products, variants, t) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val lowStockFilter = MutableStateFlow(LowStockFilter.ALL)

    fun setLowStockThreshold(value: Double) {
        viewModelScope.launch { settingsRepository.setLowStockThreshold(value) }
    }
}

@Composable
fun DashboardScreen(
    container: AppContainer,
    onEditProduct: (Long) -> Unit,
    onOpenCustomer: (Long) -> Unit,
    onOpenPos: () -> Unit = {},
    onCreatePurchase: () -> Unit = {},
    onAddProduct: () -> Unit = {},
    onOpenInvoices: () -> Unit = {},
    onOpenCustomers: () -> Unit = {}
) {
    val viewModel: DashboardViewModel = viewModel(factory = viewModelFactory {
        initializer {
            DashboardViewModel(
                container.storeRepository,
                container.salesRepository,
                container.sessionRepository,
                container.settingsRepository,
                container.purchaseRepository
            )
        }
    })
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle(initialValue = null)
    val figures by viewModel.figures.collectAsStateWithLifecycle()
    val period by viewModel.period.collectAsStateWithLifecycle()
    val topProducts by viewModel.topProducts.collectAsStateWithLifecycle()
    val topDebtors by viewModel.topDebtors.collectAsStateWithLifecycle()
    val weekBars by viewModel.weekBars.collectAsStateWithLifecycle()
    val supplierPayables by viewModel.supplierPayables.collectAsStateWithLifecycle()
    val todayPurchases by viewModel.todayPurchases.collectAsStateWithLifecycle()
    val inventoryCost by viewModel.inventoryCostValue.collectAsStateWithLifecycle()
    val inventorySale by viewModel.inventorySaleValue.collectAsStateWithLifecycle()
    val lowStockEntries by viewModel.lowStockEntries.collectAsStateWithLifecycle()
    val lowThreshold by viewModel.lowStockThreshold.collectAsStateWithLifecycle()
    val lowFilter by viewModel.lowStockFilter.collectAsStateWithLifecycle()
    val seenKeys = remember { mutableSetOf<Any>() }

    val visibleLowStock = remember(lowStockEntries, lowFilter) {
        when (lowFilter) {
            LowStockFilter.ALL -> lowStockEntries
            LowStockFilter.LOW -> lowStockEntries.filter { !it.isOut }
            LowStockFilter.OUT -> lowStockEntries.filter { it.isOut }
        }
    }
    val current = figures?.getOrNull(period.ordinal)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // Shop header (v3): a quiet tonal identity row — the brand
        // gradient is reserved for the money band below alone.
        ShopHeaderBand(
            storeName = session?.storeName?.ifBlank { "متجري" } ?: "متجري",
            phone = session?.ownerPhone ?: "",
            logoPath = session?.logoPath ?: ""
        )

        // ---------------- Money band (v3) ----------------
        // TODAY's sales as THE dominant figure (display 40, ExtraBold) on
        // the identity gradient, with estimated profit + invoice count +
        // today's purchases as its supporting figures. Always TODAY — the
        // period selector below studies other windows.
        val todayFigures = figures?.getOrNull(StudyPeriod.TODAY.ordinal)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(primaryGradient())
                .padding(22.dp)
        ) {
            if (todayFigures == null) {
                ShimmerBox(Modifier.fillMaxWidth().height(84.dp))
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "مبيعات اليوم",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.82f)
                    )
                    DashMoneyDisplay(
                        value = Numbers.money(todayFigures.revenue),
                        color = Color.White
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "الربح التقديري",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.82f)
                            )
                            Text(
                                "${Numbers.money(todayFigures.estimatedProfit)} ل.س",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                "فواتير اليوم",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.82f)
                            )
                            Text(
                                Numbers.int(todayFigures.invoiceCount),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                "مشتريات اليوم",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.82f)
                            )
                            Text(
                                "${Numbers.money(todayPurchases?.purchasesTotal ?: 0.0)} ل.س",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }

        // -------- Receivables / payables row (v3) --------
        // The two debt directions side by side: what customers owe the shop
        // (shared-ledger positive side, on the INVERSE card) vs what the
        // shop owes its suppliers (Σ purchase remaining, tonal card).
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DuesCard(
                title = "ديون لي — على الزبائن",
                value = "${Numbers.money(stats?.outstandingDebts ?: 0.0)} ل.س",
                icon = Icons.Filled.People,
                inverse = true,
                modifier = Modifier.weight(1f)
            )
            DuesCard(
                title = "ديون عليّ — للمورّدين",
                value = "${Numbers.money(supplierPayables)} ل.س",
                icon = Icons.Filled.LocalShipping,
                inverse = false,
                modifier = Modifier.weight(1f)
            )
        }

        // -------- Quick actions grid (v3) --------
        // 2 rows × 3 tonal tiles: the six moves the owner makes all day,
        // one tap from the dashboard. «فاتورة بيع» and «نقطة البيع» both
        // land on the POS (a sale IS made there); «فاتورة شراء» opens the
        // purchase creator directly.
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DashSectionTitle("إجراءات سريعة")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QuickActionTile(
                    icon = Icons.Filled.PointOfSale,
                    label = "نقطة البيع",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenPos
                )
                QuickActionTile(
                    icon = Icons.Filled.ShoppingBag,
                    label = "فاتورة شراء",
                    modifier = Modifier.weight(1f),
                    onClick = onCreatePurchase
                )
                QuickActionTile(
                    icon = Icons.Filled.Add,
                    label = "منتج جديد",
                    modifier = Modifier.weight(1f),
                    onClick = onAddProduct
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QuickActionTile(
                    icon = Icons.Filled.Receipt,
                    label = "فاتورة بيع",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenPos
                )
                QuickActionTile(
                    icon = Icons.Filled.People,
                    label = "الزبائن والموردون",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenCustomers
                )
                QuickActionTile(
                    icon = Icons.Filled.ReceiptLong,
                    label = "الفواتير",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenInvoices
                )
            }
        }

        // One period selector drives the whole money study below.
        DashSegmentedPills(
            labels = StudyPeriod.entries.map { it.label },
            selectedIndex = period.ordinal,
            onSelect = { index -> viewModel.period.value = StudyPeriod.entries[index] },
            modifier = Modifier.fillMaxWidth()
        )

        // ---------------- المبيعات والربح ----------------
        StudySection(title = "المبيعات والربح") {
            if (current == null) {
                ShimmerBox(Modifier.fillMaxWidth().height(120.dp))
            } else {
                FigureRow(
                    label = "إيراد المبيعات",
                    value = "${Numbers.money(current.revenue)} ل.س",
                    valueColor = MaterialTheme.colorScheme.primary
                )
                Row(Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "عدد الفواتير",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            Numbers.int(current.invoiceCount),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            "متوسط قيمة الفاتورة",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "${Numbers.money(current.averageInvoice)} ل.س",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                FigureRow(
                    label = "الربح التقديري",
                    value = "${Numbers.money(current.estimatedProfit)} ل.س"
                )
                FigureRow(
                    label = "مرتجعات الفترة",
                    value = "${Numbers.money(current.returnsTotal)} ل.س"
                )
            }
        }

        // ---------------- إيراد آخر 7 أيام ----------------
        StudySection(title = "إيراد آخر 7 أيام") {
            WeekBarStrip(bars = weekBars)
        }

        // ---------------- النقد والديون ----------------
        StudySection(title = "النقد والديون") {
            if (current == null) {
                ShimmerBox(Modifier.fillMaxWidth().height(60.dp))
            } else {
                FigureRow(
                    label = "المقبوضات (${period.label})",
                    value = "${Numbers.money(current.paymentsCollected)} ل.س"
                )
            }
            FigureRow(
                label = "إجمالي الديون المعلّقة",
                value = "${Numbers.money(stats?.outstandingDebts ?: 0.0)} ل.س",
                valueColor = AccentRed
            )
            // v1.8.1: the other side of the ledger — credits customers hold
            // with the shop (overpayments and returns kept as credit). Shown
            // only when such money actually exists.
            val customerCredits = stats?.customerCredits ?: 0.0
            if (customerCredits > 0.0) {
                FigureRow(
                    label = "أرصدة دائنة للزبائن",
                    value = "${Numbers.money(customerCredits)} ل.س",
                    valueColor = MaterialTheme.colorScheme.primary
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Text(
                "أكبر المدينين",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            if (topDebtors.isEmpty()) {
                Text(
                    "لا ديون معلّقة",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                topDebtors.forEachIndexed { index, debtor ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onOpenCustomer(debtor.customerId) }
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        RankDisc(index + 1)
                        Text(
                            debtor.name,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "${Numbers.money(debtor.balance)} ل.س",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                            color = AccentRed
                        )
                    }
                }
            }
        }

        // ---------------- الأكثر مبيعًا ----------------
        StudySection(title = "الأكثر مبيعًا — هذا الشهر") {
            if (topProducts.isEmpty()) {
                Text(
                    "لا مبيعات هذا الشهر",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                topProducts.forEachIndexed { index, product ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        RankDisc(index + 1)
                        Column(Modifier.weight(1f)) {
                            Text(
                                product.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "الكمية المباعة: ${Numbers.qty(product.soldQty)} • الإيراد: ${Numbers.money(product.revenue)} ل.س",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // ---------------- قيمة المخزون ----------------
        StudySection(title = "قيمة المخزون") {
            val cost = inventoryCost
            val sale = inventorySale
            if (cost == null || sale == null) {
                ShimmerBox(Modifier.fillMaxWidth().height(80.dp))
            } else {
                FigureRow(
                    label = "قيمة المخزون بسعر الشراء (التكلفة)",
                    value = "${Numbers.money(cost)} ل.س"
                )
                FigureRow(
                    label = "قيمة المخزون بسعر البيع",
                    value = "${Numbers.money(sale)} ل.س",
                    valueColor = MaterialTheme.colorScheme.primary
                )
                FigureRow(
                    label = "الهامش المتوقع عند بيع الكل",
                    value = "${Numbers.money(sale - cost)} ل.س"
                )
                Text(
                    "عدد المنتجات: ${Numbers.int(stats?.productCount ?: 0)} صنف • عدد الزبائن: ${Numbers.int(stats?.customerCount ?: 0)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // ------- Low-stock section (v1.7: relocated here from its standalone
        // page at the owner's request — same computation, same rows). -------
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.WarningAmber,
                contentDescription = null,
                tint = AccentRed,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.size(8.dp))
            Text(
                "المخزون المنخفض",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            if (lowStockEntries.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        "${Numbers.int(lowStockEntries.size)} صنف",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        // Threshold editor («حد التنبيه» — persisted settings key, as in v1.6).
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "حدّ تنبيه الانخفاض",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            IconButton(
                onClick = {
                    viewModel.setLowStockThreshold((lowThreshold - 1).coerceAtLeast(1.0))
                },
                enabled = lowThreshold > 1.0
            ) {
                Icon(Icons.Filled.Remove, contentDescription = "إنقاص الحد")
            }
            Text(
                Numbers.qty(lowThreshold),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            IconButton(
                onClick = {
                    viewModel.setLowStockThreshold((lowThreshold + 1).coerceAtMost(999.0))
                }
            ) {
                Icon(Icons.Filled.Add, contentDescription = "زيادة الحد")
            }
        }

        if (lowStockEntries.isEmpty()) {
            Text(
                "كل المخزون فوق حد التنبيه",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DashSegmentedPills(
                    labels = LowStockFilter.entries.map { it.label },
                    selectedIndex = lowFilter.ordinal,
                    onSelect = { index -> viewModel.lowStockFilter.value = LowStockFilter.entries[index] },
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "${Numbers.int(visibleLowStock.size)} صنف",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (visibleLowStock.isEmpty()) {
                Text(
                    "لا نتائج في هذا التصفية",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                visibleLowStock.forEachIndexed { index, entry ->
                    DashTonalCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .entranceRise(entry.listKey, index, seenKeys),
                        onClick = { onEditProduct(entry.productId) }
                    ) {
                        Row(
                            Modifier.padding(horizontal = 18.dp, vertical = 15.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    entry.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "المتبقي: ${Numbers.qty(entry.quantity)} ${entry.unit}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusBadge(entry.quantity, lowThreshold)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/**
 * Shop header (v3): a quiet tonal identity row — logo in a tonal disc,
 * store name as the screen's large title, phone + today's date as the
 * caption (Arabic weekday + dd/MM/yyyy with ENGLISH numerals, per house
 * rule). No gradient here: the money band owns it.
 */
@Composable
private fun ShopHeaderBand(storeName: String, phone: String, logoPath: String) {
    val weekdayNames = listOf(
        "الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"
    )
    val now = Calendar.getInstance()
    val todayLabel = "${weekdayNames[now.get(Calendar.DAY_OF_WEEK) - 1]} • " +
        SimpleDateFormat("dd/MM/yyyy", Locale.US).format(now.time)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            if (logoPath.isNotBlank()) {
                LogoImage(
                    path = logoPath,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                )
            } else {
                Icon(
                    Icons.Filled.Store,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                storeName,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            val caption = listOf(phone, todayLabel).filter { it.isNotBlank() }.joinToString(" • ")
            Text(
                caption,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * One quick-action tile (v3): a tonal card with a big icon in a
 * primary-container rounded square over a short label. Whole tile taps.
 */
@Composable
private fun QuickActionTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    DashTonalCard(modifier = modifier, onClick = onClick) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(25.dp)
                )
            }
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

/** One titled group of the economic study: section title + a tonal card of rows. */
@Composable
private fun StudySection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DashSectionTitle(title)
        DashTonalCard(Modifier.fillMaxWidth()) {
            Column(
                Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content
            )
        }
    }
}

/** Label on the start side, money value (bold) on the end side. */
@Composable
private fun FigureRow(label: String, value: String, valueColor: Color? = null) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = valueColor ?: MaterialTheme.colorScheme.onSurface
        )
    }
}

/**
 * Hand-drawn 7-day revenue bars (no chart library): proportional columns
 * with fully rounded caps that GROW on entry (spring of the strip's single
 * progress value), today in full primary, earlier days faded. Values use
 * [Numbers.qty] (grouped, no forced decimals) so they stay compact.
 */
@Composable
private fun WeekBarStrip(bars: List<DayBar>) {
    if (bars.isEmpty() || bars.all { it.revenue <= 0.0 }) {
        Text(
            "لا مبيعات في آخر 7 أيام",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    val animationsOn = LocalAnimationsEnabled.current
    val progress = remember(bars) { Animatable(if (animationsOn) 0f else 1f) }
    LaunchedEffect(bars) {
        if (animationsOn) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(750, easing = FastOutSlowInEasing))
        } else {
            progress.snapTo(1f)
        }
    }
    val maxRevenue = bars.maxOf { it.revenue }.coerceAtLeast(1.0)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(154.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        bars.forEachIndexed { index, bar ->
            val isToday = index == bars.lastIndex
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    if (bar.revenue > 0.0) Numbers.qty(bar.revenue) else "",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .width(30.dp)
                        .height(
                            (106.0 * (bar.revenue / maxRevenue) * progress.value)
                                .dp.coerceAtLeast(4.dp)
                        )
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (isToday) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        )
                )
                Spacer(Modifier.height(7.dp))
                Text(
                    bar.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// v3 screen-local primitives: tonal cards, segmented pill groups, section
// titles, rank discs, dues cards and the display money figure — composed
// from MaterialTheme roles + the shared press spring.
// ---------------------------------------------------------------------------

/** Tonal card: surfaceContainerLow, 24dp radius, hairline boundary, press spring. */
@Composable
private fun DashTonalCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val colors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    )
    val elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    val border = BorderStroke(
        1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
    )
    val shape = RoundedCornerShape(24.dp)
    if (onClick != null) {
        val interaction = remember { MutableInteractionSource() }
        Card(
            modifier = modifier.animatedPress(interaction, pressedScale = 0.97f),
            shape = shape, colors = colors, elevation = elevation,
            border = border, onClick = onClick, interactionSource = interaction
        ) { content() }
    } else {
        Card(
            modifier = modifier, shape = shape, colors = colors,
            elevation = elevation, border = border
        ) { content() }
    }
}

/** Section title in the v3 ramp: 17sp Bold, standing alone (no prose). */
@Composable
private fun DashSectionTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold
    )
}

/** Segmented pill group: tonal track, selected pill fills with primary. */
@Composable
private fun DashSegmentedPills(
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
                    .height(40.dp)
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
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

/** Rank marker for ranked rows: the number in a small tonal disc. */
@Composable
private fun RankDisc(rank: Int) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center
    ) {
        Text(
            Numbers.int(rank),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

/**
 * One side of the dues row: receivables on the INVERSE (dark) card,
 * payables on a tonal card — icon in a tinted rounded square, big value,
 * short title.
 */
@Composable
private fun DuesCard(
    title: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    inverse: Boolean,
    modifier: Modifier = Modifier
) {
    val container = if (inverse) MaterialTheme.colorScheme.inverseSurface
    else MaterialTheme.colorScheme.surfaceContainerLow
    val content = if (inverse) MaterialTheme.colorScheme.inverseOnSurface
    else MaterialTheme.colorScheme.onSurface
    val caption = if (inverse) MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.72f)
    else MaterialTheme.colorScheme.onSurfaceVariant
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = container),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = if (inverse) null else BorderStroke(
            1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
        )
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (inverse) MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.14f)
                        else MaterialTheme.colorScheme.primaryContainer
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    icon, contentDescription = null,
                    tint = if (inverse) MaterialTheme.colorScheme.inverseOnSurface
                    else MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = content,
                maxLines = 1
            )
            Text(
                title,
                style = MaterialTheme.typography.labelMedium,
                color = caption,
                maxLines = 1
            )
        }
    }
}

/** The money-band figure: 40sp ExtraBold with the «ل.س» suffix sized down. */
@Composable
private fun DashMoneyDisplay(value: String, color: Color) {
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(fontSize = 40.sp, fontWeight = FontWeight.ExtraBold)) {
                append(value)
            }
            withStyle(SpanStyle(fontSize = 19.sp, fontWeight = FontWeight.Bold)) {
                append(" ل.س")
            }
        },
        color = color,
        maxLines = 1
    )
}
