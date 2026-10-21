package com.louay.storepos.ui.invoice

import android.content.Intent
import android.widget.Toast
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.louay.storepos.data.local.InvoiceWithItems
import com.louay.storepos.data.repo.SalesRepository
import com.louay.storepos.data.session.SessionRepository
import com.louay.storepos.ui.components.EmptyState
import com.louay.storepos.ui.components.PremiumCard
import com.louay.storepos.util.InvoicePdfGenerator
import com.louay.storepos.util.Numbers
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class InvoiceViewModel(
    private val invoiceId: Long,
    private val salesRepository: SalesRepository,
    private val sessionRepository: SessionRepository,
    private val pdfGenerator: InvoicePdfGenerator
) : ViewModel() {

    val data = MutableStateFlow<InvoiceWithItems?>(null)
    val storeName = MutableStateFlow("")
    val storePhone = MutableStateFlow("")

    init {
        viewModelScope.launch {
            data.value = salesRepository.loadInvoice(invoiceId)
            val session = sessionRepository.session.first()
            storeName.value = session.storeName
            storePhone.value = session.ownerPhone
        }
    }

    /** (Re)generates the invoice PDF with the current shop identity. Returns the file. */
    suspend fun buildPdf(): File? = withContext(Dispatchers.IO) {
        val invoice = data.value ?: return@withContext null
        pdfGenerator.generate(invoice, storeName.value, storePhone.value)
    }
}

@Composable
fun InvoiceScreen(
    container: AppContainer,
    invoiceId: Long,
    onBack: () -> Unit
) {
    val viewModel: InvoiceViewModel = viewModel(factory = viewModelFactory {
        initializer {
            InvoiceViewModel(
                invoiceId,
                container.salesRepository,
                container.sessionRepository,
                container.pdfGenerator
            )
        }
    })
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<InvoiceWithItems?>(null) }
    var pdfFile by remember { mutableStateOf<File?>(null) }
    val liveStoreName by viewModel.storeName.collectAsStateWithLifecycle()

    LaunchedEffect(invoiceId) {
        viewModel.data.collect { data = it }
    }
    LaunchedEffect(data) {
        if (data != null && pdfFile == null) {
            pdfFile = runCatching { viewModel.buildPdf() }.getOrNull()
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
            }
            Text("تفاصيل الفاتورة", style = MaterialTheme.typography.titleLarge)
        }

        val invoiceData = data
        if (invoiceData == null) {
            EmptyState(
                icon = Icons.Filled.ReceiptLong,
                title = "الفاتورة غير موجودة",
                hint = "تعذر تحميل هذه الفاتورة.",
                modifier = Modifier.weight(1f)
            )
            return@Column
        }

        val invoice = invoiceData.invoice
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(invoice.serial, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(
                            Numbers.formatDateTime(invoice.createdAt),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text("الزبون: ${invoice.customerName}", style = MaterialTheme.typography.bodyLarge)
                    if (invoice.customerPhone.isNotBlank()) {
                        Text("الهاتف: ${invoice.customerPhone}", style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(6.dp))
                    invoiceData.items.forEach { item ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                "${item.productName} × ${Numbers.qty(item.quantity)} ${item.unit}",
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f)
                            )
                            Text(Numbers.money(item.lineTotal) + " ل.س", style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("المجموع", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            Numbers.money(invoice.total) + " ل.س",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("المدفوع", style = MaterialTheme.typography.bodyMedium)
                        Text(Numbers.money(invoice.paid) + " ل.س", style = MaterialTheme.typography.bodyMedium)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("المتبقي", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            Numbers.money(invoice.remaining) + " ل.س",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (invoice.remaining > 0) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Actions: print / share PDF / WhatsApp summary
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    TextButton(
                        onClick = {
                            scope.launch {
                                val file = pdfFile ?: runCatching { viewModel.buildPdf() }.getOrNull()
                                if (file != null) {
                                    container.pdfGenerator.print(context, file, invoice.serial)
                                } else {
                                    Toast.makeText(context, "تعذر إنشاء ملف PDF", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null)
                        Spacer(Modifier.padding(horizontal = 6.dp))
                        Text("طباعة الفاتورة (PDF)")
                    }
                    TextButton(
                        onClick = {
                            scope.launch {
                                val file = pdfFile ?: runCatching { viewModel.buildPdf() }.getOrNull()
                                if (file != null) {
                                    val intent = container.pdfGenerator.shareIntent(file)
                                    context.startActivity(Intent.createChooser(intent, "مشاركة الفاتورة"))
                                } else {
                                    Toast.makeText(context, "تعذر إنشاء ملف PDF", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null)
                        Spacer(Modifier.padding(horizontal = 6.dp))
                        Text("مشاركة الفاتورة PDF")
                    }
                    val waUri = InvoicePdfGenerator.whatsAppSummaryUri(invoiceData, liveStoreName)
                    TextButton(
                        onClick = {
                            if (waUri != null) {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, waUri))
                                }.onFailure {
                                    Toast.makeText(context, "تعذر فتح واتساب", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                Toast.makeText(context, "لا يوجد رقم هاتف صحيح لهذا الزبون", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Chat, contentDescription = null)
                        Spacer(Modifier.padding(horizontal = 6.dp))
                        Text("إرسال ملخص عبر واتساب")
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
