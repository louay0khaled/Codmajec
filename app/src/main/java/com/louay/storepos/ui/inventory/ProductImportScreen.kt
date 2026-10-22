package com.louay.storepos.ui.inventory

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.louay.storepos.AppContainer
import com.louay.storepos.data.repo.ImportAction
import com.louay.storepos.data.repo.ImportPreview
import com.louay.storepos.data.repo.ImportResult
import com.louay.storepos.ui.components.AnimatedIconButton
import com.louay.storepos.ui.components.GradientButton
import com.louay.storepos.ui.components.PremiumCard
import com.louay.storepos.util.Numbers
import kotlinx.coroutines.launch

/** The import flow's phases — one screen, explicit states, no navigation surprises. */
private sealed interface ImportPhase {
    data object Idle : ImportPhase
    data object Parsing : ImportPhase
    data class Preview(val preview: ImportPreview) : ImportPhase
    data object Applying : ImportPhase
    data class Done(val result: ImportResult) : ImportPhase
    data class Failed(val message: String) : ImportPhase
}

private const val XLSX_MIME =
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

/**
 * استيراد المنتجات من إكسل (v1.11): pick a file → parse + plan against the
 * live catalog → per-row preview (إنشاء/تحديث/تخطٍّ مع السبب) → confirm →
 * ONE transaction. The stock of existing products is never touched unless
 * the owner explicitly enables the replacement toggle (default OFF).
 */
@Composable
fun ProductImportScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var phase by remember { mutableStateOf<ImportPhase>(ImportPhase.Idle) }
    var replaceStock by remember { mutableStateOf(false) }
    var templateBusy by remember { mutableStateOf(false) }

    val fileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            phase = ImportPhase.Parsing
            scope.launch {
                runCatching { container.productImporter.readAndPlan(uri) }
                    .onSuccess { preview ->
                        phase = if (preview.rows.isEmpty()) {
                            ImportPhase.Failed("الملف لا يحتوي على أي صف منتجات تحت العناوين")
                        } else {
                            ImportPhase.Preview(preview)
                        }
                    }
                    .onFailure { e ->
                        phase = ImportPhase.Failed(e.message ?: "تعذّرت قراءة الملف")
                    }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedIconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
            }
            Text(
                "استيراد المنتجات من إكسل",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        when (val current = phase) {
            ImportPhase.Idle -> {
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        "يستورد التطبيق ملف إكسل بنفس أعمدة تصدير المخزون عندك " +
                            "(المنتج، الفئة، الوحدة، الكمية، سعر الشراء، سعر البيع — " +
                            "وباركود اختياري). تُطابَق الأعمدة بالاسم لا بالترتيب، " +
                            "وتُقبل الأرقام العربية والمُجمّعة، ويُطابَق المنتج " +
                            "الموجود بباركوده أولًا ثم باسمه إن كان فريدًا.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        "قبل أن يُكتب أي شيء سترى معاينة بكل صف: ما سيُنشأ، ما " +
                            "سيُحدَّث، وما سيُتخطّى ولماذا. وكميات المنتجات الموجودة " +
                            "لا تُستبدل أبدًا إلا إن فعّلتَ ذلك بنفسك في المعاينة.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    GradientButton(
                        text = "اختيار ملف إكسل",
                        icon = Icons.Filled.FileUpload,
                        onClick = {
                            fileLauncher.launch(arrayOf(XLSX_MIME, "application/octet-stream"))
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            templateBusy = true
                            scope.launch {
                                runCatching { container.exportRepository.exportImportTemplate() }
                                    .onSuccess { exported ->
                                        Toast.makeText(
                                            context,
                                            "تم حفظ القالب في ${exported.downloadsLabel}",
                                            Toast.LENGTH_LONG
                                        ).show()
                                        val intent =
                                            container.exportRepository.shareIntent(exported.file)
                                        context.startActivity(
                                            android.content.Intent.createChooser(
                                                intent, "مشاركة قالب الاستيراد"
                                            )
                                        )
                                    }
                                    .onFailure {
                                        Toast.makeText(
                                            context,
                                            "فشل إنشاء القالب: ${it.message}",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                templateBusy = false
                            }
                        },
                        enabled = !templateBusy,
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) {
                        Icon(Icons.Filled.FileDownload, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text(
                            if (templateBusy) "جارٍ إنشاء القالب…" else "تنزيل قالب الاستيراد",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        "القالب فيه صف مثال واحد — احذفه ثم املأ منتجاتك بنفس الأعمدة.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            ImportPhase.Parsing, ImportPhase.Applying -> {
                Column(
                    Modifier.fillMaxSize().padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(16.dp))
                    Text(
                        if (current == ImportPhase.Parsing) "جارٍ قراءة الملف ومطابقته مع منتجاتك…"
                        else "جارٍ تنفيذ الاستيراد…"
                    )
                }
            }

            is ImportPhase.Preview -> {
                val preview = current.preview
                Column(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "معاينة الاستيراد: ${Numbers.int(preview.createCount)} جديد، " +
                                "${Numbers.int(preview.updateCount)} تحديث، " +
                                "${Numbers.int(preview.skipCount)} يُتخطّى",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "استبدال كميات الموجود",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "عند التفعيل فقط: تُستبدل كمية كل منتج موجود بكمية " +
                                        "الملف. كميات المتغيرات لا تُمسّ أبدًا.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = replaceStock,
                                onCheckedChange = { replaceStock = it }
                            )
                        }
                    }
                    LazyColumn(
                        Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(preview.rows, key = { it.parsed.rowNumber }) { row ->
                            ImportPreviewRowCard(row)
                        }
                    }
                    Column(
                        Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GradientButton(
                            text = "تأكيد الاستيراد (${Numbers.int(preview.applicableCount)} صف)",
                            onClick = {
                                phase = ImportPhase.Applying
                                scope.launch {
                                    runCatching {
                                        container.productImporter.apply(preview, replaceStock)
                                    }
                                        .onSuccess { phase = ImportPhase.Done(it) }
                                        .onFailure { e ->
                                            phase = ImportPhase.Failed(
                                                e.message ?: "فشل تنفيذ الاستيراد"
                                            )
                                        }
                                }
                            },
                            enabled = preview.applicableCount > 0,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(
                            onClick = { phase = ImportPhase.Idle },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) { Text("إلغاء") }
                    }
                }
            }

            is ImportPhase.Done -> {
                val result = current.result
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        Icons.Filled.CheckCircle, contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        "اكتمل الاستيراد",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "أُنشئ ${Numbers.int(result.created)} منتج، وحُدّث " +
                            "${Numbers.int(result.updated)}، وتُخطّي ${Numbers.int(result.skipped)}.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    if (result.categoriesCreated.isNotEmpty()) {
                        Text(
                            "فئات جديدة أُنشئت: ${result.categoriesCreated.joinToString("، ")}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        "النسخة الاحتياطية التلقائية ستلتقط هذا التغيير كالمعتاد.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    GradientButton(
                        text = "تم",
                        onClick = onBack,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            is ImportPhase.Failed -> {
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        Icons.Filled.ErrorOutline, contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        "تعذّر الاستيراد",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(current.message, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "لم يُكتب أي شيء في منتجاتك.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    GradientButton(
                        text = "حاول مجددًا",
                        onClick = { phase = ImportPhase.Idle },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = onBack,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) { Text("رجوع") }
                }
            }
        }
    }
}

/** One preview row: verdict icon + product name + the reason/note line. */
@Composable
private fun ImportPreviewRowCard(row: com.louay.storepos.data.repo.ImportPreviewRow) {
    val parsed = row.parsed
    val (icon, tint, verdict) = when (row.action) {
        ImportAction.CREATE -> Triple(
            Icons.Filled.FileUpload, MaterialTheme.colorScheme.primary, "إنشاء جديد"
        )
        ImportAction.UPDATE -> Triple(
            Icons.Filled.Update, MaterialTheme.colorScheme.primary, "تحديث"
        )
        ImportAction.SKIP -> Triple(
            Icons.Filled.SkipNext, MaterialTheme.colorScheme.error, "تخطٍّ"
        )
    }
    PremiumCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Spacer(Modifier.size(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    parsed.name ?: "صف ${Numbers.int(parsed.rowNumber)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                val detail = when (row.action) {
                    ImportAction.SKIP -> row.note
                    else -> buildString {
                        append(verdict)
                        parsed.quantity?.let { append(" — الكمية: ${Numbers.qty(it)}") }
                        parsed.sellPrice?.let { append(" — البيع: ${Numbers.money(it)} ل.س") }
                        parsed.barcode?.let { append(" — $it") }
                        if (row.note.isNotEmpty()) append(" — ${row.note}")
                    }
                }
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (row.action == ImportAction.SKIP) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            Text(
                "صف ${Numbers.int(parsed.rowNumber)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
