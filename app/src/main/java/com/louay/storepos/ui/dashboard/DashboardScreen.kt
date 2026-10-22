package com.louay.storepos.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.louay.storepos.AppContainer
import com.louay.storepos.data.repo.LowStockEntry
import com.louay.storepos.data.repo.SalesRepository
import com.louay.storepos.data.repo.StoreRepository
import com.louay.storepos.data.repo.computeLowStockEntries
import com.louay.storepos.data.session.AppTheme
import com.louay.storepos.data.session.SessionRepository
import com.louay.storepos.data.session.SettingsRepository
import com.louay.storepos.ui.components.PremiumCard
import com.louay.storepos.ui.components.ShimmerBox
import com.louay.storepos.ui.components.StatCard
import com.louay.storepos.ui.components.StatusBadge
import com.louay.storepos.ui.components.entranceRise
import com.louay.storepos.ui.theme.AccentAmber
import com.louay.storepos.ui.theme.AccentGreen
import com.louay.storepos.ui.theme.AccentRed
import com.louay.storepos.ui.theme.LocalAppTheme
import com.louay.storepos.ui.theme.PrimaryTeal
import com.louay.storepos.ui.theme.glassSurface
import com.louay.storepos.util.Numbers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DashboardStats(
    val productCount: Int,
    val inventoryValue: Double,
    val customerCount: Int,
    val outstandingDebts: Double
)

/** Filter for the dashboard's low-stock section (moved here with it in v1.7). */
enum class LowStockFilter(val label: String) { ALL("الكل"), LOW("منخفض"), OUT("نافد") }

class DashboardViewModel(
    storeRepository: StoreRepository,
    salesRepository: SalesRepository,
    sessionRepository: SessionRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    val stats: StateFlow<DashboardStats?> = combine(
        storeRepository.observeProductCount(),
        storeRepository.observeInventoryValue(),
        storeRepository.observeCustomerCount(),
        salesRepository.observeOutstandingTotal()
    ) { products, value, customers, outstanding ->
        DashboardStats(products, value, customers, outstanding.coerceAtLeast(0.0))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val session = sessionRepository.session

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
    onEditProduct: (Long) -> Unit
) {
    val viewModel: DashboardViewModel = viewModel(factory = viewModelFactory {
        initializer {
            DashboardViewModel(
                container.storeRepository,
                container.salesRepository,
                container.sessionRepository,
                container.settingsRepository
            )
        }
    })
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle(initialValue = null)
    val lowStockEntries by viewModel.lowStockEntries.collectAsStateWithLifecycle()
    val lowThreshold by viewModel.lowStockThreshold.collectAsStateWithLifecycle()
    val lowFilter by viewModel.lowStockFilter.collectAsStateWithLifecycle()
    val seenKeys = remember { mutableSetOf<Any>() }
    val glass = LocalAppTheme.current == AppTheme.GLASS_PRO

    val visibleLowStock = remember(lowStockEntries, lowFilter) {
        when (lowFilter) {
            LowStockFilter.ALL -> lowStockEntries
            LowStockFilter.LOW -> lowStockEntries.filter { !it.isOut }
            LowStockFilter.OUT -> lowStockEntries.filter { it.isOut }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Greeting header — a frosted glass panel in GLASS_PRO (v1.7).
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (glass) Modifier.glassSurface(RoundedCornerShape(20.dp)) else Modifier)
                .padding(if (glass) 16.dp else 0.dp)
        ) {
            Column {
                Text(
                    "مرحباً بك في متجرك",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    session?.storeName?.ifBlank { "متجري" } ?: "متجري",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                if (!session?.ownerPhone.isNullOrBlank()) {
                    Text(
                        session?.ownerPhone ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        val s = stats
        if (s == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                ShimmerBox(Modifier.weight(1f).height(128.dp))
                ShimmerBox(Modifier.weight(1f).height(128.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                ShimmerBox(Modifier.weight(1f).height(128.dp))
                ShimmerBox(Modifier.weight(1f).height(128.dp))
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                StatCard(
                    title = "إجمالي المنتجات",
                    value = Numbers.int(s.productCount),
                    icon = Icons.Filled.Inventory2,
                    chipColor = PrimaryTeal,
                    modifier = Modifier.weight(1f).entranceRise("stat_products", 0, seenKeys)
                )
                StatCard(
                    title = "قيمة المخزون (ل.س)",
                    value = Numbers.money(s.inventoryValue),
                    icon = Icons.Filled.MonetizationOn,
                    chipColor = AccentGreen,
                    modifier = Modifier.weight(1f).entranceRise("stat_value", 1, seenKeys)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                StatCard(
                    title = "عدد الزبائن",
                    value = Numbers.int(s.customerCount),
                    icon = Icons.Filled.People,
                    chipColor = AccentAmber,
                    modifier = Modifier.weight(1f).entranceRise("stat_customers", 2, seenKeys)
                )
                StatCard(
                    title = "الديون المعلّقة (ل.س)",
                    value = Numbers.money(s.outstandingDebts),
                    icon = Icons.Filled.AccountBalanceWallet,
                    chipColor = AccentRed,
                    modifier = Modifier.weight(1f).entranceRise("stat_debts", 3, seenKeys)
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
                Text(
                    "تُنبَّه عند نزول أي كمية تحت هذا الحد",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LowStockFilter.entries.forEach { option ->
                    FilterChip(
                        selected = lowFilter == option,
                        onClick = { viewModel.lowStockFilter.value = option },
                        label = { Text(option.label) }
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    "${Numbers.int(visibleLowStock.size)} صنف",
                    style = MaterialTheme.typography.labelLarge,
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
                    PremiumCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .entranceRise(entry.listKey, index, seenKeys),
                        onClick = { onEditProduct(entry.productId) }
                    ) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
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
                                    "المتبقي: ${Numbers.qty(entry.quantity)} ${entry.unit} — اضغط للتعديل والتعويض",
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
