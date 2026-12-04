package com.louay.storepos.ui.shift

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.louay.storepos.AppContainer
import com.louay.storepos.data.local.PeriodFigures
import com.louay.storepos.data.session.ShiftState
import com.louay.storepos.data.session.ThermalPrinterSettings
import com.louay.storepos.ui.components.DangerButton
import com.louay.storepos.ui.components.PrimaryButton
import com.louay.storepos.ui.components.SandButton
import com.louay.storepos.ui.theme.LocalSemanticColors
import com.louay.storepos.ui.theme.luxuryGlassSurface
import com.louay.storepos.ui.theme.ApplyWindowBlurEffect
import com.louay.storepos.ui.theme.ThmanyahFamily
import com.louay.storepos.util.Currency
import com.louay.storepos.util.DisplayUnit
import com.louay.storepos.util.Numbers
import com.louay.storepos.util.ThermalPrinter
import com.louay.storepos.util.ZReportData
import kotlinx.coroutines.launch

/**
 * Full Shift / Z-Report cash-drawer dialog (v2.1):
 * - Closed state: enter opening float & cashier name to open a new shift.
 * - Open state: live sales/cash/returns since shift start, expected cash in
 *   drawer, actual counted cash input, live variance badge (مطابق / فائض / عجز),
 *   1-tap 58/80mm thermal Z-Report printing, and clean shift closeout.
 */
@Composable
fun ShiftCloseoutDialog(
    container: AppContainer,
    onDismiss: () -> Unit
) {
    val shift by container.settingsRepository.shiftState
        .collectAsStateWithLifecycle(initialValue = ShiftState())
    val displayUnit by container.settingsRepository.displayUnit
        .collectAsStateWithLifecycle(initialValue = DisplayUnit.OLD)
    val printerSettings by container.settingsRepository.thermalPrinter
        .collectAsStateWithLifecycle(initialValue = ThermalPrinterSettings())
    val session by container.sessionRepository.session
        .collectAsStateWithLifecycle(initialValue = null)

    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val semantic = LocalSemanticColors.current

    var openingFloatText by remember { mutableStateOf("0") }
    var cashierNameText by remember { mutableStateOf("") }
    var actualCountText by remember { mutableStateOf("") }
    var printing by remember { mutableStateOf(false) }

    val now = remember(shift.isOpen, shift.openedAt) { System.currentTimeMillis() + 60_000L }
    val shiftFigures by remember(shift.isOpen, shift.openedAt) {
        container.salesRepository.observePeriodFigures(
            from = if (shift.isOpen && shift.openedAt > 0L) shift.openedAt else now,
            to = now + 86_400_000L
        )
    }.collectAsStateWithLifecycle(initialValue = PeriodFigures(0.0, 0, 0.0, 0.0, 0.0))

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ApplyWindowBlurEffect(blurRadiusPx = 44)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .widthIn(max = 520.dp)
                .luxuryGlassSurface(RoundedCornerShape(22.dp), elevated = true),
            shape = RoundedCornerShape(22.dp),
            color = androidx.compose.ui.graphics.Color.Transparent,
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.PointOfSale,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.size(10.dp))
                    Text(
                        if (shift.isOpen) "إغلاق الوردية (Z-Report)" else "فتح وردية صندوق جديدة",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "إغلاق")
                    }
                }

                if (!shift.isOpen) {
                    Text(
                        "سجّل عهدة البداية الموجودة في درج الصندوق لمتابعة الجرد النقدي وكشف أي فائض أو عجز عند نهاية الوردية.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = openingFloatText,
                        onValueChange = { openingFloatText = Numbers.sanitizeDecimal(it) },
                        label = { Text("عهدة البداية (${Currency.displayUnitLabel(displayUnit)})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = cashierNameText,
                        onValueChange = { cashierNameText = it },
                        label = { Text("اسم الكاشير (اختياري)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    PrimaryButton(
                        text = "فتح الوردية الآن",
                        icon = Icons.Filled.LockOpen,
                        onClick = {
                            val displayVal = Numbers.parseDecimal(openingFloatText)
                            val sypVal = Currency.fromDisplay(displayVal, displayUnit)
                            scope.launch {
                                container.settingsRepository.openShift(
                                    openingFloatSyp = sypVal,
                                    cashierName = cashierNameText.ifBlank { "المدير" }
                                )
                                Toast.makeText(context, "تم فتح الوردية بنجاح", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    val expectedCashSyp = shift.openingFloatSyp + shiftFigures.paymentsCollected
                    val actualEntered = actualCountText.isNotBlank()
                    val actualCashSyp = if (actualEntered) {
                        Currency.fromDisplay(Numbers.parseDecimal(actualCountText), displayUnit)
                    } else {
                        expectedCashSyp
                    }
                    val varianceSyp = actualCashSyp - expectedCashSyp

                    // Shift metadata banner
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ShiftMetricRow("الكاشير", shift.cashierName.ifBlank { "المدير" })
                        ShiftMetricRow("وقت الفتح", Numbers.formatDateTime(shift.openedAt))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        ShiftMetricRow("عدد الفواتير", Numbers.int(shiftFigures.invoiceCount))
                        ShiftMetricRow("إجمالي المبيعات", Currency.displayMoney(shiftFigures.revenue, displayUnit))
                        ShiftMetricRow("المقبوضات النقدية", Currency.displayMoney(shiftFigures.paymentsCollected, displayUnit))
                        ShiftMetricRow("المرتجعات", Currency.displayMoney(shiftFigures.returnsTotal, displayUnit))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        ShiftMetricRow("عهدة البداية", Currency.displayMoney(shift.openingFloatSyp, displayUnit))
                        ShiftMetricRow(
                            label = "المتوقع في الصندوق",
                            value = Currency.displayMoney(expectedCashSyp, displayUnit),
                            bold = true
                        )
                    }

                    OutlinedTextField(
                        value = actualCountText,
                        onValueChange = { actualCountText = Numbers.sanitizeDecimal(it) },
                        label = { Text("الجرد الفعلي في الصندوق (${Currency.displayUnitLabel(displayUnit)})") },
                        placeholder = { Text(Currency.displayNumber(expectedCashSyp, displayUnit)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (actualEntered) {
                        val isMatch = kotlin.math.abs(varianceSyp) < 0.5
                        val isSurplus = varianceSyp >= 0.5
                        val badgeColor = when {
                            isMatch -> semantic.success
                            isSurplus -> MaterialTheme.colorScheme.primary
                            else -> semantic.danger
                        }
                        val badgeText = when {
                            isMatch -> "الصندوق مطابق 100%"
                            isSurplus -> "فائض: +${Currency.displayMoney(varianceSyp, displayUnit)}"
                            else -> "عجز: -${Currency.displayMoney(-varianceSyp, displayUnit)}"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(badgeColor.copy(alpha = 0.14f))
                                .border(1.dp, badgeColor.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                if (isMatch) Icons.Filled.CheckCircle else Icons.Filled.WarningAmber,
                                contentDescription = null,
                                tint = badgeColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                badgeText,
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = ThmanyahFamily),
                                fontWeight = FontWeight.Bold,
                                color = badgeColor
                            )
                        }
                    }

                    SandButton(
                        text = if (printing) "جاري الطباعة…" else "طباعة تقرير Z حرارياً",
                        icon = Icons.Filled.Print,
                        enabled = !printing,
                        onClick = {
                            if (!printerSettings.configured) {
                                Toast.makeText(
                                    context,
                                    "اختر طابعة بلوتوث من الإعدادات أولاً",
                                    Toast.LENGTH_LONG
                                ).show()
                                return@SandButton
                            }
                            printing = true
                            val report = ZReportData(
                                storeName = session?.storeName?.ifBlank { "متجري" } ?: "متجري",
                                cashierName = shift.cashierName.ifBlank { "المدير" },
                                openedAt = shift.openedAt,
                                closedAt = System.currentTimeMillis(),
                                invoiceCount = shiftFigures.invoiceCount,
                                totalSalesSyp = shiftFigures.revenue,
                                cashCollectedSyp = shiftFigures.paymentsCollected,
                                returnsTotalSyp = shiftFigures.returnsTotal,
                                openingFloatSyp = shift.openingFloatSyp,
                                expectedCashSyp = expectedCashSyp,
                                actualCashSyp = actualCashSyp,
                                varianceSyp = varianceSyp
                            )
                            scope.launch {
                                val res = ThermalPrinter.printZReport(
                                    context = context,
                                    settings = printerSettings,
                                    report = report,
                                    displayUnit = displayUnit
                                )
                                printing = false
                                Toast.makeText(
                                    context,
                                    if (res.isSuccess) "تمت طباعة تقرير Z بنجاح"
                                    else (res.exceptionOrNull()?.message ?: "فشلت الطباعة"),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    DangerButton(
                        text = "إغلاق الوردية وتصفير الجرد",
                        icon = Icons.Filled.Lock,
                        onClick = {
                            scope.launch {
                                container.settingsRepository.closeShift()
                                Toast.makeText(context, "تم إغلاق الوردية بنجاح", Toast.LENGTH_SHORT).show()
                                onDismiss()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun ShiftMetricRow(label: String, value: String, bold: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = if (bold) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            value,
            style = (if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium)
                .copy(fontFamily = ThmanyahFamily),
            fontWeight = FontWeight.Bold,
            color = if (bold) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}

/**
 * 4-digit PIN dialog for Multi-Staff Cashier Mode (v2.1):
 * - When [settingUpPin] is true: asks owner to define a 4-digit Manager PIN
 *   before locking the app into restricted Cashier Mode.
 * - Otherwise: verifies the Manager PIN to unlock Manager Mode.
 */
@Composable
fun CashierModePinDialog(
    settingUpPin: Boolean,
    expectedPin: String,
    onUnlockManager: () -> Unit,
    onSetupPinAndEnterCashier: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var pinInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        ApplyWindowBlurEffect(blurRadiusPx = 44)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .luxuryGlassSurface(RoundedCornerShape(22.dp), elevated = true),
            shape = RoundedCornerShape(22.dp),
            color = androidx.compose.ui.graphics.Color.Transparent,
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        if (settingUpPin) Icons.Filled.Lock else Icons.Filled.LockOpen,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        if (settingUpPin) "تعيين رمز المدير (PIN)" else "العودة لوضع المدير",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    if (settingUpPin) {
                        "أدخل رمزاً من 4 أرقام لحماية الأرباح، أسعار التكلفة، والإعدادات قبل تسليم الجهاز للكاشير."
                    } else {
                        "أدخل رمز المدير المكوّن من 4 أرقام لإلغاء وضع الكاشير واستعادة كافة الصلاحيات."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = {
                        pinInput = Numbers.sanitizeInteger(it).take(4)
                        errorMsg = null
                    },
                    label = { Text("الرمز السري (4 أرقام)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                errorMsg?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SandButton(
                        text = "إلغاء",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    )
                    PrimaryButton(
                        text = if (settingUpPin) "حفظ وتفعيل" else "تأكيد",
                        onClick = {
                            if (settingUpPin) {
                                if (pinInput.length < 4) {
                                    errorMsg = "أدخل 4 أرقام على الأقل"
                                } else {
                                    onSetupPinAndEnterCashier(pinInput)
                                }
                            } else {
                                if (pinInput == expectedPin) {
                                    onUnlockManager()
                                } else {
                                    errorMsg = "الرمز غير صحيح — حاول مجدداً"
                                    pinInput = ""
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
