package com.louay.storepos.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.louay.storepos.data.repo.SalesRepository
import com.louay.storepos.data.repo.StoreRepository
import com.louay.storepos.data.session.SessionRepository
import com.louay.storepos.ui.components.ShimmerBox
import com.louay.storepos.ui.components.StatCard
import com.louay.storepos.ui.theme.AccentAmber
import com.louay.storepos.ui.theme.AccentGreen
import com.louay.storepos.ui.theme.AccentRed
import com.louay.storepos.ui.theme.PrimaryTeal
import com.louay.storepos.util.Numbers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class DashboardStats(
    val productCount: Int,
    val inventoryValue: Double,
    val customerCount: Int,
    val outstandingDebts: Double
)

class DashboardViewModel(
    storeRepository: StoreRepository,
    salesRepository: SalesRepository,
    sessionRepository: SessionRepository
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
}

@Composable
fun DashboardScreen(container: AppContainer) {
    val viewModel: DashboardViewModel = viewModel(factory = viewModelFactory {
        initializer {
            DashboardViewModel(
                container.storeRepository,
                container.salesRepository,
                container.sessionRepository
            )
        }
    })
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle(initialValue = null)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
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
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    title = "قيمة المخزون (ل.س)",
                    value = Numbers.money(s.inventoryValue),
                    icon = Icons.Filled.MonetizationOn,
                    chipColor = AccentGreen,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                StatCard(
                    title = "عدد الزبائن",
                    value = Numbers.int(s.customerCount),
                    icon = Icons.Filled.People,
                    chipColor = AccentAmber,
                    modifier = Modifier.weight(1f)
                )
                StatCard(
                    title = "الديون المعلّقة (ل.س)",
                    value = Numbers.money(s.outstandingDebts),
                    icon = Icons.Filled.AccountBalanceWallet,
                    chipColor = AccentRed,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
