package com.louay.storepos.ui.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.louay.storepos.data.repo.StoreRepository
import com.louay.storepos.data.repo.computeLowStockEntries
import com.louay.storepos.data.session.SettingsRepository
import com.louay.storepos.ui.components.EmptyState
import com.louay.storepos.ui.components.PremiumCard
import com.louay.storepos.ui.components.StatusBadge
import com.louay.storepos.util.Numbers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class LowStockFilter(val label: String) { ALL("الكل"), LOW("منخفض"), OUT("نافد") }

class LowStockViewModel(
    storeRepository: StoreRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    val threshold: StateFlow<Double> = settingsRepository.lowStockThreshold
        .stateIn(
            viewModelScope, SharingStarted.WhileSubscribed(5000),
            SettingsRepository.DEFAULT_LOW_STOCK_THRESHOLD
        )

    /** The shared computation — identical to the drawer badge (see LowStock.kt). */
    val entries: StateFlow<List<LowStockEntry>> = combine(
        storeRepository.observeProductsWithStock(),
        storeRepository.observeAllVariants(),
        threshold
    ) { products, variants, t -> computeLowStockEntries(products, variants, t) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filter = MutableStateFlow(LowStockFilter.ALL)

    fun setThreshold(value: Double) {
        viewModelScope.launch { settingsRepository.setLowStockThreshold(value) }
    }
}

/**
 * Low-stock center (v1.6): every low/out stock pool — product or single variant —
 * with an editable alert threshold (persisted) and a tap-through to the product's
 * edit screen for restocking. The drawer badge counts this exact list.
 */
@Composable
fun LowStockScreen(
    container: AppContainer,
    onEditProduct: (Long) -> Unit
) {
    val viewModel: LowStockViewModel = viewModel(factory = viewModelFactory {
        initializer { LowStockViewModel(container.storeRepository, container.settingsRepository) }
    })
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val threshold by viewModel.threshold.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()

    val visible = remember(entries, filter) {
        when (filter) {
            LowStockFilter.ALL -> entries
            LowStockFilter.LOW -> entries.filter { !it.isOut }
            LowStockFilter.OUT -> entries.filter { it.isOut }
        }
    }

    Column(Modifier.fillMaxSize()) {
        // Threshold editor: «حد التنبيه» persisted as a settings key.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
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
                onClick = { viewModel.setThreshold((threshold - 1).coerceAtLeast(1.0)) },
                enabled = threshold > 1.0
            ) {
                Icon(Icons.Filled.Remove, contentDescription = "إنقاص الحد")
            }
            Text(
                Numbers.qty(threshold),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = { viewModel.setThreshold((threshold + 1).coerceAtMost(999.0)) }) {
                Icon(Icons.Filled.Add, contentDescription = "زيادة الحد")
            }
        }

        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LowStockFilter.entries.forEach { option ->
                FilterChip(
                    selected = filter == option,
                    onClick = { viewModel.filter.value = option },
                    label = { Text(option.label) }
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                "${Numbers.int(visible.size)} صنف",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (visible.isEmpty()) {
            EmptyState(
                icon = if (entries.isEmpty()) Icons.Filled.Inventory else Icons.Filled.WarningAmber,
                title = if (entries.isEmpty()) "لا مخزون منخفض" else "لا نتائج في هذا التصفية",
                hint = if (entries.isEmpty()) {
                    "كل الكميات فوق حد التنبيه (${Numbers.qty(threshold)}). عمل ممتاز."
                } else {
                    "جرّب تصفية مختلفة."
                },
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(visible, key = { it.listKey }, contentType = { "low_stock_row" }) { entry ->
                    PremiumCard(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onEditProduct(entry.productId) }
                    ) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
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
                            StatusBadge(entry.quantity, threshold)
                        }
                    }
                }
            }
        }
    }
}
