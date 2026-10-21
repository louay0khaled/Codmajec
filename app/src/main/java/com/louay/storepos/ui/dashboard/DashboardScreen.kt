package com.louay.storepos.ui.dashboard

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.louay.storepos.AppContainer
import com.louay.storepos.data.backup.BackupRepository
import com.louay.storepos.data.repo.SalesRepository
import com.louay.storepos.data.repo.StoreRepository
import com.louay.storepos.data.session.SessionRepository
import com.louay.storepos.ui.components.PremiumCard
import com.louay.storepos.ui.components.ShimmerBox
import com.louay.storepos.ui.components.StatCard
import com.louay.storepos.ui.components.primaryGradient
import com.louay.storepos.ui.theme.AccentAmber
import com.louay.storepos.ui.theme.AccentGreen
import com.louay.storepos.ui.theme.AccentRed
import com.louay.storepos.ui.theme.SamsungBlue
import com.louay.storepos.util.Numbers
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

class DashboardViewModel(
    storeRepository: StoreRepository,
    salesRepository: SalesRepository,
    private val sessionRepository: SessionRepository,
    private val backupRepository: BackupRepository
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

    suspend fun exportBackup(): String = backupRepository.exportToDownloads()

    suspend fun importBackup(uri: Uri) = backupRepository.importFrom(uri)

    fun logout() {
        viewModelScope.launch { sessionRepository.logout() }
    }
}

@Composable
fun DashboardScreen(
    container: AppContainer,
    onOpenCalculator: () -> Unit,
    onOpenInventory: () -> Unit
) {
    val viewModel: DashboardViewModel = viewModel(factory = viewModelFactory {
        initializer {
            DashboardViewModel(
                container.storeRepository,
                container.salesRepository,
                container.sessionRepository,
                container.backupRepository
            )
        }
    })
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle(initialValue = null)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var showImportConfirm by remember { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingImportUri = uri
            showImportConfirm = true
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            // Gradient header band with the shop identity
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                    .background(primaryGradient())
            ) {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 24.dp)) {
                    Text(
                        "مرحباً بك في متجرك",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                    Text(
                        session?.storeName?.ifBlank { "متجري" } ?: "متجري",
                        style = MaterialTheme.typography.headlineLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    if (!session?.ownerPhone.isNullOrBlank()) {
                        Text(
                            session?.ownerPhone ?: "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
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
                            chipColor = SamsungBlue,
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

                // Backup & restore
                PremiumCard(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("النسخ الاحتياطي والبيانات", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "بيانات متجرك محفوظة على هذا الجهاز فقط. صدّر نسخة احتياطية بانتظام واحتفظ بها في مكان آمن.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TextButton(onClick = {
                                scope.launch {
                                    runCatching { viewModel.exportBackup() }
                                        .onSuccess { location ->
                                            snackbar.showSnackbar("تم حفظ النسخة الاحتياطية في $location")
                                        }
                                        .onFailure { snackbar.showSnackbar("فشل التصدير: ${it.message}") }
                                }
                            }) {
                                Icon(Icons.Filled.Backup, contentDescription = null)
                                Spacer(Modifier.padding(horizontal = 4.dp))
                                Text("تصدير نسخة احتياطية")
                            }
                            TextButton(onClick = {
                                importLauncher.launch(arrayOf("application/json"))
                            }) {
                                Icon(Icons.Filled.Restore, contentDescription = null)
                                Spacer(Modifier.padding(horizontal = 4.dp))
                                Text("استيراد نسخة")
                            }
                        }
                    }
                }

                // About / account
                PremiumCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Info, contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.padding(horizontal = 6.dp))
                            Column {
                                Text("متجري POS — الإصدار 1.0", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "طُوِّر بواسطة لؤي خالد",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        TextButton(onClick = { viewModel.logout() }) {
                            Icon(Icons.Filled.Logout, contentDescription = null)
                            Spacer(Modifier.padding(horizontal = 4.dp))
                            Text("تسجيل الخروج")
                        }
                    }
                }
                Spacer(Modifier.height(72.dp)) // room for the calculator FAB
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 84.dp))
    }

    if (showImportConfirm) {
        AlertDialog(
            onDismissRequest = { showImportConfirm = false },
            title = { Text("استيراد نسخة احتياطية") },
            text = {
                Text("سيتم حذف جميع البيانات الحالية (المنتجات والزبائن والفواتير) واستبدالها بمحتوى النسخة المختارة. هل أنت متأكد؟")
            },
            confirmButton = {
                TextButton(onClick = {
                    showImportConfirm = false
                    val uri = pendingImportUri
                    if (uri != null) {
                        scope.launch {
                            runCatching { viewModel.importBackup(uri) }
                                .onSuccess { snackbar.showSnackbar("تم استيراد النسخة الاحتياطية بنجاح") }
                                .onFailure { snackbar.showSnackbar("فشل الاستيراد: ${it.message}") }
                        }
                    }
                }) { Text("نعم، استيراد وحذف الحالي") }
            },
            dismissButton = {
                TextButton(onClick = { showImportConfirm = false }) { Text("إلغاء") }
            }
        )
    }
}
