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
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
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
import com.louay.storepos.data.local.ReturnEntity
import com.louay.storepos.data.repo.SalesRepository
import com.louay.storepos.data.repo.parseReturnItems
import com.louay.storepos.data.session.SessionRepository
import com.louay.storepos.ui.components.EmptyState
import com.louay.storepos.ui.components.MoneyChip
import com.louay.storepos.ui.components.PremiumCard
import com.louay.storepos.ui.components.SectionHeader
import com.louay.storepos.ui.components.Spacing
import com.louay.storepos.util.InvoicePdfGenerator
import com.louay.storepos.util.Numbers
import com.louay.storepos.util.ThermalPrinter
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
    val returns = MutableStateFlow<List<ReturnEntity>>(emptyList())
    val storeName = MutableStateFlow("")
    val storePhone = MutableStateFlow("")

    /**
     * Truthful remaining of THIS invoice under the shared ledger (v1.8.1):
     * for a registered customer, the ledger's FIFO figure (returns + later
     * payments applied); for a walk-in, total − paid − its returns. Null
     * until computed — the screen falls back to the sale-time snapshot.
     */
    val remaining = MutableStateFlow<Double?>(null)

    init {
        viewModelScope.launch {
            data.value = salesRepository.loadInvoice(invoiceId)
            val session = sessionRepository.session.first()
            storeName.value = session.storeName
            storePhone.value = session.ownerPhone
        }
        viewModelScope.launch {
            salesRepository.observeReturnsByInvoice(invoiceId).collect { returns.value = it }
        }
        viewModelScope.launch {
            val loaded = salesRepository.loadInvoice(invoiceId) ?: return@launch
            val customerId = loaded.invoice.customerId
            if (customerId != null) {
                salesRepository.observeCustomerLedger(customerId).collect { ledger ->
                    remaining.value = ledger.remainingFor(invoiceId)
                }
            } else {
                val invoice = loaded.invoice
                salesRepository.observeReturnsByInvoice(invoiceId).collect { rets ->
                    remaining.value = maxOf(
                        0.0,
                        invoice.total - invoice.paid - rets.sumOf { it.total.toDouble() }
                    )
                }
            }
        }
    }

    /** (Re)generates the invoice PDF with the current shop identity. Returns the file. */
    suspend fun buildPdf(logo: android.graphics.Bitmap? = null): File? = withContext(Dispatchers.IO) {
        val invoice = data.value ?: return@withContext null
        // v1.8.1: the PDF carries the same truthful remaining as the screen
        // (the live ledger figure once computed; the print / thermal /
        // WhatsApp actions read the state at tap time, so they are always
        // current even if this early cached file predates the computation).
        // v1.9: [logo] is the owner's shop logo for the header band.
        pdfGenerator.generate(invoice, storeName.value, storePhone.value, remaining.value, logo)
    }
}

@Composable
fun InvoiceScreen(
    container: AppContainer,
    invoiceId: Long,
    onBack: () -> Unit,
    onRefund: (Long) -> Unit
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
    val returns by viewModel.returns.collectAsStateWithLifecycle()
    val liveRemaining by viewModel.remaining.collectAsStateWithLifecycle()
    var pdfFile by remember { mutableStateOf<File?>(null) }
    val liveStoreName by viewModel.storeName.collectAsStateWithLifecycle()
    val liveStorePhone by viewModel.storePhone.collectAsStateWithLifecycle()
    // Owner logo (v1.9) for every output of this screen: PDF, framework
    // print, and the thermal receipt. Decoded off-thread; null = no logo.
    val session by container.sessionRepository.session
        .collectAsStateWithLifecycle(initialValue = null)
    val logoBitmap by produceState<android.graphics.Bitmap?>(null, session?.logoPath) {
        val path = session?.logoPath
        value = if (path.isNullOrBlank()) null
        else withContext(Dispatchers.IO) { container.imageStore.loadLogoBitmap(path) }
    }

    LaunchedEffect(invoiceId) {
        viewModel.data.collect { data = it }
    }
    // Keyed on the logo too: a logo decoded a beat after the invoice must
    // still land in the pre-generated share PDF.
    LaunchedEffect(data, logoBitmap) {
        if (data != null) {
            pdfFile = runCatching { viewModel.buildPdf(logoBitmap) }.getOrNull()
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.sm),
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
                modifier = Modifier.weight(1f)
            )
            return@Column
        }

        val invoice = invoiceData.invoice
        // v1.8.1: the truthful remaining from the shared ledger once
        // computed (returns and later payments applied) — the invoice's
        // stored snapshot is only the pre-computation fallback. Hoisted
        // here so the header status chip and the totals card read the
        // same figure; the expression itself is unchanged.
        val displayRemaining = liveRemaining ?: invoice.remaining
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            // (a) Header card: serial / date / counterparty / status.
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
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
                    MoneyChip(
                        Numbers.money(displayRemaining) + " ل.س",
                        debt = displayRemaining > 0,
                        settled = displayRemaining <= 0
                    )
                }
            }

            // (b) Line-items card.
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    SectionHeader("الأصناف")
                    invoiceData.items.forEach { item ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                "${item.displayName} × ${Numbers.qty(item.quantity)} ${item.unit}",
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f)
                            )
                            Text(Numbers.money(item.lineTotal) + " ل.س", style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }

            // (c) Totals card.
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    SectionHeader("المجاميع")
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("المجموع", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            Numbers.money(invoice.total) + " ل.س",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("المدفوع", style = MaterialTheme.typography.bodyMedium)
                        MoneyChip(Numbers.money(invoice.paid) + " ل.س")
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("المتبقي", style = MaterialTheme.typography.bodyMedium)
                        MoneyChip(
                            Numbers.money(displayRemaining) + " ل.س",
                            debt = displayRemaining > 0,
                            settled = displayRemaining <= 0
                        )
                    }
                    // v1.2-dev.3 — currency block, USD-issued invoices ONLY:
                    // the frozen USD total + its SYP equivalent (the canonical
                    // total above) + the rate captured at issue time. Figures
                    // derive from the invoice's own snapshot — later rates
                    // never rewrite this invoice. SYP invoices: nothing added.
                    if (invoice.isUsd) {
                        Spacer(Modifier.height(6.dp))
                        val capturedRate = invoice.rateSellOld
                        val usdTotal = invoice.totalCurrency
                            ?: com.louay.storepos.util.Currency.sypToUsd(invoice.total, capturedRate)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("الإجمالي بالدولار", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                usdTotal?.let { com.louay.storepos.util.Currency.moneyUsd(it) } ?: "—",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("المدفوع بالدولار", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                com.louay.storepos.util.Currency.sypToUsd(invoice.paid, capturedRate)
                                    ?.let { com.louay.storepos.util.Currency.moneyUsd(it) } ?: "—",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        if (capturedRate != null) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("سعر الصرف عند البيع (مبيع)", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    Numbers.money(capturedRate) + " ل.س/$",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            }

            // Refunds recorded against this invoice + net amounts
            if (returns.isNotEmpty()) {
                val returnsTotal = returns.sumOf { it.total }
                PremiumCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        SectionHeader("المرتجعات")
                        returns.forEach { ret ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    Numbers.formatDateTime(ret.createdAt),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    Numbers.money(ret.total.toDouble()) + " ل.س",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            parseReturnItems(ret.itemsJson).forEach { line ->
                                Text(
                                    "‏${line.name} × ${Numbers.qty(line.qty)} — ${Numbers.money(line.lineTotal)} ل.س",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.height(Spacing.xs))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("صافي المجموع بعد المرتجعات", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                            Text(
                                Numbers.money(invoice.total - returnsTotal.toDouble()) + " ل.س",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("المردود نقدًا للزبون", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                // v1.8.1: the persisted cash half of this
                                // invoice's returns — what was physically
                                // handed back. The rest of the returns
                                // extinguished debt or stayed as credit.
                                Numbers.money(returns.sumOf { it.cashRefunded }) + " ل.س",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }

            // (d) Actions: refund / print / share PDF / WhatsApp summary
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    SectionHeader("إجراءات", Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs))
                    TextButton(
                        onClick = { onRefund(invoiceId) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Undo, contentDescription = null)
                        Spacer(Modifier.padding(horizontal = 6.dp))
                        Text("إرجاع منتجات")
                    }
                    TextButton(
                        onClick = {
                            // Print renders live at the printer's own paper size (no A4 copy),
                            // with the screen's truthful remaining (v1.8.1 parity).
                            container.soundManager.play(com.louay.storepos.util.SoundEvent.PRINT)
                            container.pdfGenerator.print(
                                context, invoiceData, liveStoreName, liveStorePhone, liveRemaining,
                                logo = logoBitmap
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null)
                        Spacer(Modifier.padding(horizontal = 6.dp))
                        Text("طباعة الفاتورة")
                    }
                    // Thermal (ESC/POS) print — v1.6, alongside the PDF path above.
                    TextButton(
                        onClick = {
                            container.soundManager.play(com.louay.storepos.util.SoundEvent.PRINT)
                            scope.launch {
                                val settings = container.settingsRepository.thermalPrinter.first()
                                ThermalPrinter.printInvoice(
                                    context, settings, invoiceData, liveStoreName, liveStorePhone,
                                    liveRemaining, logo = logoBitmap
                                ).onSuccess {
                                    Toast.makeText(context, "تم الإرسال إلى الطابعة الحرارية", Toast.LENGTH_SHORT).show()
                                }.onFailure { e ->
                                    Toast.makeText(context, e.message ?: "فشلت الطباعة الحرارية", Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Receipt, contentDescription = null)
                        Spacer(Modifier.padding(horizontal = 6.dp))
                        Text("طباعة حرارية")
                    }
                    TextButton(
                        onClick = {
                            scope.launch {
                                val file = pdfFile ?: runCatching { viewModel.buildPdf(logoBitmap) }.getOrNull()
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
                    val waUri = InvoicePdfGenerator.whatsAppSummaryUri(invoiceData, liveStoreName, liveRemaining)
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
            Spacer(Modifier.height(Spacing.md))
        }
    }
}
