package com.louay.storepos.ui.purchases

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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.louay.storepos.AppContainer
import com.louay.storepos.data.local.PurchaseWithItems
import com.louay.storepos.data.session.ThermalPrinterSettings
import com.louay.storepos.ui.components.EmptyState
import com.louay.storepos.ui.components.MoneyChip
import com.louay.storepos.ui.components.PremiumCard
import com.louay.storepos.ui.components.SectionHeader
import com.louay.storepos.ui.components.Spacing
import com.louay.storepos.util.Currency
import com.louay.storepos.util.Numbers
import com.louay.storepos.util.PurchasePdfGenerator
import com.louay.storepos.util.SoundEvent
import com.louay.storepos.util.ThermalPrinter
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Purchase invoice detail (v1.2-dev.4) — the mirror of the sales
 * InvoiceScreen: header card (serial / supplier / items / totals), the USD
 * currency block on USD-issued purchases only, and the same action set
 * (framework print, PDF share, thermal print, WhatsApp summary). A
 * purchase's stored remaining is its truth — there is no shared ledger on
 * the buying side, so nothing here recomputes it.
 */
@Composable
fun PurchaseDetailScreen(
    container: AppContainer,
    purchaseId: Long,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val session by container.sessionRepository.session
        .collectAsStateWithLifecycle(initialValue = null)
    val thermalSettings by container.settingsRepository.thermalPrinter
        .collectAsStateWithLifecycle(initialValue = ThermalPrinterSettings())
    val storeName = session?.storeName ?: ""
    val storePhone = session?.ownerPhone ?: ""

    val data by produceState<PurchaseWithItems?>(null, purchaseId) {
        value = container.purchaseRepository.purchaseWithItems(purchaseId)
    }
    // Owner logo for every output of this screen (PDF + thermal), like sales.
    val logoBitmap by produceState<android.graphics.Bitmap?>(null, session?.logoPath) {
        val path = session?.logoPath
        value = if (path.isNullOrBlank()) null
        else withContext(Dispatchers.IO) { container.imageStore.loadLogoBitmap(path) }
    }
    // Pre-generated share PDF, regenerated when the purchase or logo lands.
    val pdfFile by produceState<File?>(null, data, logoBitmap) {
        val loaded = data
        value = if (loaded == null) null else runCatching {
            withContext(Dispatchers.IO) {
                container.purchasePdfGenerator.generate(loaded, storeName, storePhone, logoBitmap)
            }
        }.getOrNull()
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
            }
            Text("تفاصيل فاتورة الشراء", style = MaterialTheme.typography.titleLarge)
        }

        val purchaseData = data
        if (purchaseData == null) {
            EmptyState(
                icon = Icons.Filled.ReceiptLong,
                title = "فاتورة الشراء غير موجودة",
                modifier = Modifier.weight(1f)
            )
            return@Column
        }

        val purchase = purchaseData.purchase
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            // (a) Header card: serial / date / counterparty / status.
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            purchase.serial,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            Numbers.formatDateTime(purchase.createdAt),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text("المورّد: ${purchase.supplierName}", style = MaterialTheme.typography.bodyLarge)
                    if (purchase.supplierPhone.isNotBlank()) {
                        Text("الهاتف: ${purchase.supplierPhone}", style = MaterialTheme.typography.bodyMedium)
                    }
                    MoneyChip(
                        Numbers.money(purchase.remaining) + " ل.س",
                        debt = purchase.remaining > 0,
                        settled = purchase.remaining <= 0
                    )
                }
            }

            // (b) Line-items card.
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    SectionHeader("الأصناف")
                    purchaseData.items.forEach { item ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                "${item.displayName} × ${Numbers.qty(item.quantity)} ${item.unit}",
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f)
                            )
                            Text(Numbers.money(item.lineTotal) + " ل.س", style = MaterialTheme.typography.bodyLarge)
                        }
                        Text(
                            "سعر الشراء: ${Numbers.money(item.unitCost)} ل.س",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // (c) Totals card.
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    SectionHeader("المجاميع")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("المجموع", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            Numbers.money(purchase.total) + " ل.س",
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
                        MoneyChip(Numbers.money(purchase.paid) + " ل.س")
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("المتبقي للمورّد", style = MaterialTheme.typography.bodyMedium)
                        MoneyChip(
                            Numbers.money(purchase.remaining) + " ل.س",
                            debt = purchase.remaining > 0,
                            settled = purchase.remaining <= 0
                        )
                    }
                    // Currency block, USD-issued purchases ONLY: the frozen
                    // USD total + paid equivalent + the BUY rate captured at
                    // purchase time (the rate the costs were converted at).
                    // Figures derive from this purchase's own snapshot.
                    if (purchase.isUsd) {
                        Spacer(Modifier.height(6.dp))
                        val buyRate = purchase.rateBuyOld
                        val usdTotal = purchase.totalCurrency
                            ?: buyRate?.let { rate ->
                                if (rate > 0.0) Currency.roundUsd(purchase.total / rate) else null
                            }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("الإجمالي بالدولار", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                usdTotal?.let { Currency.moneyUsd(it) } ?: "—",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("المدفوع بالدولار", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                buyRate?.let { rate ->
                                    if (rate > 0.0) Currency.moneyUsd(purchase.paid / rate) else null
                                } ?: "—",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        if (buyRate != null) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("سعر الصرف عند الشراء (شراء)", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    Numbers.money(buyRate) + " ل.س/$",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            }

            // (d) Actions: print / thermal print / share PDF / WhatsApp summary.
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    SectionHeader("إجراءات", Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.xs))
                    TextButton(
                        onClick = {
                            container.soundManager.play(SoundEvent.PRINT)
                            container.purchasePdfGenerator.print(
                                context, purchaseData, storeName, storePhone, logo = logoBitmap
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null)
                        Spacer(Modifier.padding(horizontal = 6.dp))
                        Text("طباعة الفاتورة")
                    }
                    TextButton(
                        onClick = {
                            container.soundManager.play(SoundEvent.PRINT)
                            scope.launch {
                                ThermalPrinter.printPurchase(
                                    context, thermalSettings, purchaseData, storeName, storePhone,
                                    logo = logoBitmap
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
                                val file = pdfFile ?: runCatching {
                                    withContext(Dispatchers.IO) {
                                        container.purchasePdfGenerator.generate(
                                            purchaseData, storeName, storePhone, logoBitmap
                                        )
                                    }
                                }.getOrNull()
                                if (file != null) {
                                    val intent = container.purchasePdfGenerator.shareIntent(file)
                                    context.startActivity(Intent.createChooser(intent, "مشاركة فاتورة الشراء"))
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
                    val waUri = PurchasePdfGenerator.whatsAppSummaryUri(purchaseData, storeName)
                    TextButton(
                        onClick = {
                            if (waUri != null) {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, waUri))
                                }.onFailure {
                                    Toast.makeText(context, "تعذر فتح واتساب", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                Toast.makeText(context, "لا يوجد رقم هاتف صحيح لهذا المورّد", Toast.LENGTH_SHORT).show()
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
