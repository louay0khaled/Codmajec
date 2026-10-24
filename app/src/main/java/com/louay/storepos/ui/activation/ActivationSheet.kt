package com.louay.storepos.ui.activation

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.louay.storepos.data.session.LicenseManager
import com.louay.storepos.data.session.LicenseStatus
import com.louay.storepos.data.session.VerifyResult
import com.louay.storepos.ui.components.AppSheet
import com.louay.storepos.ui.components.PrimaryButton
import com.louay.storepos.ui.components.SandButton
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * The activation bottom sheet (POS gate + Settings both open this). Purely
 * functional lines: status, the identity the code binds to, the code field,
 * and one action. Verification is offline via [LicenseManager].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivationSheet(
    manager: LicenseManager,
    onDismissRequest: () -> Unit,
    onActivated: () -> Unit
) {
    AppSheet(onDismissRequest = onDismissRequest) {
        ActivationContent(manager = manager, onActivated = onActivated)
    }
}

@Composable
fun ActivationContent(
    manager: LicenseManager,
    onActivated: () -> Unit,
    modifier: Modifier = Modifier
) {
    val status by manager.state.collectAsStateWithLifecycle()
    val profile by manager.profile.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val profileIncomplete = profile.storeName.isBlank() || profile.ownerPhone.isBlank()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("تفعيل الاشتراك", style = MaterialTheme.typography.titleLarge)
        Text(
            licenseStatusLabel(status),
            style = MaterialTheme.typography.bodyLarge,
            color = if (status is LicenseStatus.Expired) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurface
        )
        if (profileIncomplete) {
            Text(
                "أكمل اسم المحل والرقم في الإعدادات",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
        } else {
            Text(
                "${profile.storeName} — ${profile.ownerPhone}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        // The code is Latin/digits: the field runs LTR even inside the RTL UI.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            TextField(
                value = code,
                onValueChange = { typed ->
                    code = typed.uppercase()
                        .filter { it.isLetterOrDigit() || it == '-' }
                        .take(19)
                    error = null
                },
                placeholder = { Text("XXXX-XXXX-XXXX-XXXX") },
                singleLine = true,
                isError = error != null,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Ascii,
                    capitalization = KeyboardCapitalization.Characters
                ),
                textStyle = MaterialTheme.typography.titleMedium.copy(letterSpacing = 2.sp),
                shape = RoundedCornerShape(20.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    errorContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                    errorIndicatorColor = MaterialTheme.colorScheme.error,
                    cursorColor = MaterialTheme.colorScheme.primary,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                    focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
        error?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
        PrimaryButton(
            text = "تفعيل",
            enabled = !busy && code.isNotBlank(),
            onClick = {
                busy = true
                scope.launch {
                    when (val result = manager.verify(code)) {
                        VerifyResult.SUCCESS -> onActivated()
                        VerifyResult.WRONG -> error = "كود غير صحيح"
                        VerifyResult.ALREADY_USED -> error = "هذا الكود مُفعَّل مسبقاً"
                        is VerifyResult.LOCKED ->
                            error = "محاولات كثيرة — أعد المحاولة بعد ${result.minutesLeft} دقيقة"
                        VerifyResult.NO_PROFILE ->
                            error = "أكمل اسم المحل والرقم في الإعدادات"
                    }
                    busy = false
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
        // The button composes the WhatsApp request FOR the buyer, carrying
        // the store name and phone EXACTLY as stored in the profile — the
        // code is generated from those exact strings, so a retyped name
        // would break it.
        SandButton(
            text = "طلب كود التفعيل — واتساب 0992705838",
            onClick = {
                if (profileIncomplete) {
                    error = "أكمل اسم المحل والرقم في الإعدادات"
                } else {
                    val message = "طلب كود تفعيل متجري POS\n" +
                        "اسم المحل: ${profile.storeName}\n" +
                        "الرقم: ${profile.ownerPhone}"
                    val intent = Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://wa.me/963992705838?text=" + Uri.encode(message))
                    )
                    runCatching { context.startActivity(intent) }
                        .onFailure { error = "تعذّر فتح واتساب" }
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
    }
}

/** The one functional status line — shared by the sheet, the POS strip and Settings. */
fun licenseStatusLabel(status: LicenseStatus): String = when (status) {
    is LicenseStatus.Active ->
        "الاشتراك مفعّل — حتى " + LocalDate.ofEpochDay(status.untilDay).format(ISO_DAY)
    is LicenseStatus.Trial -> "فترة تجريبية — متبقي ${daysLeftLabel(status.daysLeft)}"
    is LicenseStatus.Expired -> if (status.wasActive) "انتهى الاشتراك" else "انتهت الفترة التجريبية"
}

/** yyyy-MM-dd with Latin digits regardless of the device locale. */
private val ISO_DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT)

private fun daysLeftLabel(daysLeft: Int): String = when (daysLeft) {
    1 -> "يوم واحد"
    2 -> "يومان"
    else -> "$daysLeft أيام"
}
