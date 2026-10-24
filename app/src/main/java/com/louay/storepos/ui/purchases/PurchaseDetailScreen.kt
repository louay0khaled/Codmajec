package com.louay.storepos.ui.purchases

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.louay.storepos.AppContainer
import com.louay.storepos.data.local.PurchaseWithItems
import com.louay.storepos.data.session.ThermalPrinterSettings
import com.louay.storepos.ui.components.EmptyState
import com.louay.storepos.ui.components.BalanceChip
import com.louay.storepos.ui.components.MoneyText
import com.louay.storepos.ui.components.WarmCard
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

/** One action of the detail action row: tonal circle icon + short label. */
@Composable
private fun V3ActionButton(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon, contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(25.dp)
            )
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/** Dashed receipt divider (v4 receipt language): a warm hairline dash row. */
@Composable
private fun ReceiptDashedDivider() {
    val color = MaterialTheme.colorScheme.outline
    Canvas(Modifier.fillMaxWidth().height(1.dp)) {
        drawLine(
            color = color,
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 7f), 0f)
        )
    }
}

/**
 * Purchase invoice detail — design v4 mirror of the sales InvoiceScreen
 * («دافئ حرفي»): ONE paper receipt WarmCard on the cream background
 * (Baloo serial + status chip, supplier, lines with unit costs, dashed
 * dividers, totals with a Baloo grand total, USD snapshot block on
 * USD-issued purchases), actions as a row of sand-circle icon buttons
 * (print / thermal / PDF / WhatsApp). A purchase's stored remaining is
 * its truth — no shared ledger on the buying side, nothing recomputes it.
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

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
            }
            Text(
                "تفاصيل فاتورة الشراء",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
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
                .padding(horizontal = 20.dp, vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            // ===== Receipt card: header + lines + totals in ONE card =====
            WarmCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(20.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            purchase.serial,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        if (purchase.remaining > 0.0) {
                            BalanceChip("المتبقي للمورّد: ${Numbers.money(purchase.remaining)} ل.س", debt = true)
                        } else {
                            BalanceChip("مدفوعة", settled = true)
                        }
                    }
                    Text(
                        purchase.supplierName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        Text(
                            Numbers.formatDateTime(purchase.createdAt),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (purchase.supplierPhone.isNotBlank()) {
                            Text(
                                purchase.supplierPhone,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    ReceiptDashedDivider()
                    purchaseData.items.forEach { item ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                "${item.displayName} × ${Numbers.qty(item.quantity)} ${item.unit}",
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                Numbers.money(item.lineTotal) + " ل.س",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            "سعر الشراء: ${Numbers.money(item.unitCost)} ل.س",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    ReceiptDashedDivider()
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("المدفوع", style = MaterialTheme.typography.bodyMedium)
                        MoneyText(
                            value = purchase.paid,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("المتبقي للمورّد", style = MaterialTheme.typography.bodyMedium)
                        MoneyText(
                            value = purchase.remaining,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (purchase.remaining > 0) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.tertiary
                        )
                    }
                    // Currency block, USD-issued purchases ONLY: the frozen
                    // USD total + paid equivalent + the BUY rate captured at
                    // purchase time (the rate the costs were converted at).
                    // Figures derive from this purchase's own snapshot.
                    if (purchase.isUsd) {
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
                    ReceiptDashedDivider()
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "المجموع",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        MoneyText(
                            value = purchase.total,
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // ===== Action row: print / thermal / PDF / WhatsApp =====
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                V3ActionButton(
                    icon = Icons.Filled.Print,
                    label = "طباعة",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        container.soundManager.play(SoundEvent.PRINT)
                        container.purchasePdfGenerator.print(
                            context, purchaseData, storeName, storePhone, logo = logoBitmap
                        )
                    }
                )
                V3ActionButton(
                    icon = Icons.Filled.Receipt,
                    label = "حرارية",
                    modifier = Modifier.weight(1f),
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
                    }
                )
                V3ActionButton(
                    icon = Icons.Filled.Share,
                    label = "PDF",
                    modifier = Modifier.weight(1f),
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
                    }
                )
                val waUri = PurchasePdfGenerator.whatsAppSummaryUri(purchaseData, storeName)
                V3ActionButton(
                    icon = Icons.Filled.Chat,
                    label = "واتساب",
                    modifier = Modifier.weight(1f),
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
                    }
                )
            }
            Spacer(Modifier.height(Spacing.md))
        }
    }
}
