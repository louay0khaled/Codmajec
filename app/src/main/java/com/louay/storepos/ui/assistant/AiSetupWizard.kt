package com.louay.storepos.ui.assistant

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.louay.storepos.ui.components.PrimaryButton

/** The official free key-creation page (Google AI Studio). */
private const val AI_STUDIO_URL = "https://aistudio.google.com/"

/** The six owner-guide steps (guide file 2026-10-30, condensed verbatim). */
private val WIZARD_STEPS = listOf(
    "افتح Google AI Studio" to
        "اضغط الزر أسفل الشرح لفتح الموقع الرسمي، وسجّل الدخول بحساب Google الخاص بك " +
        "(نفس حساب هاتفك غالبًا).",
    "افتح صفحة المفاتيح" to
        "من القائمة اختر «Get API key» (الحصول على مفتاح).",
    "أنشئ مفتاحًا جديدًا" to
        "اضغط «Create API key» ثم «Create API key in new project» وانتظر ثواني.",
    "انسخ المفتاح" to
        "سيظهر مفتاح طويل يبدأ بـ AIza… انسخه كاملًا — لا تشاركه مع أي شخص.",
    "الصقه هنا في التطبيق" to
        "ارجع إلى الإعدادات ← المساعد الذكي، والصق المفتاح في حقل «مفتاح Gemini API» " +
        "ثم اضغط «حفظ المفتاح».",
    "اختبر وفعّل" to
        "اضغط «اختبار الاتصال» — عند النجاح فعّل «المساعد الذكي» وافتحه من القائمة الجانبية."
)

/**
 * The in-app setup wizard (spec §7: the settings key section MUST carry
 * the full AI Studio instructions, not just a link). A scrollable
 * dialog — per the Phase-2 dialog rules it never clips its actions on
 * small-height/landscape screens — with the 6 guide steps, the two
 * safety lines, and a button opening aistudio.google.com.
 */
@Composable
fun AiSetupWizardDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "إنشاء مفتاح Gemini المجاني",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    "المفتاح مجاني تمامًا ويكفيك لعمل المحل اليومي، وتنشئه مرة واحدة " +
                        "من موقع Google الرسمي:",
                    style = MaterialTheme.typography.bodyMedium
                )
                WIZARD_STEPS.forEachIndexed { index, (title, body) ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "${index + 1}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Spacer(Modifier.size(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                title,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                body,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                // The two safety lines from the owner guide — never omit.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.size(6.dp))
                            Text(
                                "تنبيهات أمان",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Text(
                            "1) إنشاء المفتاح مجاني: أي صفحة تطلب بطاقة بنكية فأنت في المكان الخطأ — أغلقها وارجع.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            "2) المفتاح كلمة سرّ: لا ترسله لأحد ولا تصوّره. التطبيق لا يطلبه منك خارج حقل الإعدادات أبدًا.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
                PrimaryButton(
                    text = "فتح Google AI Studio",
                    icon = Icons.Filled.OpenInBrowser,
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(AI_STUDIO_URL))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "بعد إنشاء المفتاح ونسخه، ارجع هنا وألصقه في حقل المفتاح بإعدادات المساعد.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("فهمت") }
        }
    )
}
