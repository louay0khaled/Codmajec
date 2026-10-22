package com.louay.storepos.ui.sales

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.louay.storepos.data.repo.ExportedFile
import com.louay.storepos.data.repo.SalesRepository
import com.louay.storepos.ui.components.EmptyState
import com.louay.storepos.ui.components.PremiumCard
import com.louay.storepos.ui.theme.AccentRed
import com.louay.storepos.util.Numbers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SalesViewModel(
    salesRepository: SalesRepository,
    private val exportRepository: com.louay.storepos.data.repo.ExportRepository
) : ViewModel() {

    val query = MutableStateFlow("")

    val invoices: StateFlow<List<InvoiceEntity>> = combine(
        salesRepository.observeInvoices(), query
    ) { all, q ->
        if (q.isBlank()) all
        else all.filter {
            it.serial.contains(q.trim(), ignoreCase = true) ||
                it.customerName.contains(q.trim(), ignoreCase = true)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Truthful remaining per invoice id (shared ledger model, v1.8.1). */
    val remainingByInvoice: StateFlow<Map<Long, Double>> =
        salesRepository.observeInvoiceRemaining()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    suspend fun exportSales(): ExportedFile = exportRepository.exportSales()
}

@Composable
fun SalesScreen(
    container: AppContainer,
    onOpenInvoice: (Long) -> Unit
) {
    val viewModel: SalesViewModel = viewModel(factory = viewModelFactory {
        initializer { SalesViewModel(container.salesRepository, container.exportRepository) }
    })
    val invoices by viewModel.invoices.collectAsStateWithLifecycle()
    val remainingByInvoice by viewModel.remainingByInvoice.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exporting by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { viewModel.query.value = it },
                placeholder = { Text("ابحث برقم الفاتورة أو اسم الزبون…") },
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
                        runCatching { viewModel.exportSales() }
                            .onSuccess { exported ->
                                Toast.makeText(
                                    context,
                                    "تم حفظ ملف الإكسل في ${exported.downloadsLabel}",
                                    Toast.LENGTH_LONG
                                ).show()
                                val intent = container.exportRepository.shareIntent(exported.file)
                                context.startActivity(Intent.createChooser(intent, "مشاركة ملف المبيعات"))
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
            invoices.isEmpty() && query.isBlank() -> EmptyState(
                icon = Icons.Filled.ReceiptLong,
                title = "لا مبيعات بعد",
                hint = "ستظهر هنا كل فواتير البيع الصادرة من نقطة البيع.",
                modifier = Modifier.weight(1f)
            )
            invoices.isEmpty() -> EmptyState(
                icon = Icons.Filled.SearchOff,
                title = "لا نتائج مطابقة",
                hint = "جرّب رقم فاتورة أو اسم زبون مختلفًا.",
                modifier = Modifier.weight(1f)
            )
            else -> LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(invoices, key = { it.id }, contentType = { "invoice_row" }) { invoice ->
                    InvoiceRow(
                        invoice,
                        remaining = remainingByInvoice[invoice.id] ?: invoice.remaining
                    ) { onOpenInvoice(invoice.id) }
                }
            }
        }
    }
}

@Composable
private fun InvoiceRow(invoice: InvoiceEntity, remaining: Double, onClick: () -> Unit) {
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
                Text(invoice.serial, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AmountChip("المدفوع: ${Numbers.money(invoice.paid)}")
                // v1.8.1: the remaining chip is the shared-ledger figure
                // (returns + later payments applied), not the invoice's
                // sale-time snapshot — a settled invoice reads مسددة here
                // even when its stored snapshot still shows a remainder.
                if (remaining > 0.0) {
                    AmountChip("المتبقي: ${Numbers.money(remaining)}", debt = true)
                } else {
                    AmountChip("مسددة بالكامل")
                }
            }
        }
    }
}

@Composable
private fun AmountChip(text: String, debt: Boolean = false) {
    val color = if (debt) AccentRed else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.10f))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.SemiBold)
    }
}
