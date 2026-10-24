package com.louay.storepos.ui.inventory

import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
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

/** Secondary tonal pill button (v3) — the quiet sibling of the primary button. */
@Composable
private fun V3TonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(52.dp),
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f),
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.size(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun V3StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }
    }
}

/**
 * استيراد المنتجات من إكسل (v1.11): pick a file → parse + plan against the
 * live catalog → per-row preview (إنشاء/تحديث/تخطٍّ مع السبب) → confirm →
 * ONE transaction. Design v3 skin: large title, tonal stat tiles for the
 * plan counts, verdict-icon rows, confirm in a floating inverse bar. The
 * stock of existing products is never touched unless the owner explicitly
 * enables the replacement toggle (default OFF).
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
            Spacer(Modifier.weight(1f))
        }
        Text(
            "استيراد المنتجات من إكسل",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 20.dp)
        )
        Spacer(Modifier.height(12.dp))

        when (val current = phase) {
            ImportPhase.Idle -> {
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GradientButton(
                        text = "اختيار ملف إكسل",
                        icon = Icons.Filled.FileUpload,
                        onClick = {
                            fileLauncher.launch(arrayOf(XLSX_MIME, "application/octet-stream"))
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    V3TonalButton(
                        text = if (templateBusy) "جارٍ إنشاء القالب…" else "تنزيل قالب الاستيراد",
                        icon = Icons.Filled.FileDownload,
                        enabled = !templateBusy,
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
                        modifier = Modifier.fillMaxWidth()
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
                        if (current == ImportPhase.Parsing) "جارٍ قراءة الملف…"
                        else "جارٍ تنفيذ الاستيراد…"
                    )
                }
            }

            is ImportPhase.Preview -> {
                val preview = current.preview
                Column(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            V3StatTile("جديد", Numbers.int(preview.createCount), Modifier.weight(1f))
                            V3StatTile("تحديث", Numbers.int(preview.updateCount), Modifier.weight(1f))
                            V3StatTile("يُتخطّى", Numbers.int(preview.skipCount), Modifier.weight(1f))
                        }
                        PremiumCard(Modifier.fillMaxWidth()) {
                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "استبدال كميات الموجود",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = replaceStock,
                                    onCheckedChange = { replaceStock = it }
                                )
                            }
                        }
                    }
                    LazyColumn(
                        Modifier.weight(1f).padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(preview.rows, key = { it.parsed.rowNumber }) { row ->
                            ImportPreviewRowCard(row)
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        shape = RoundedCornerShape(28.dp),
                        color = MaterialTheme.colorScheme.inverseSurface
                    ) {
                        Row(
                            Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { phase = ImportPhase.Idle },
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.14f),
                                    contentColor = MaterialTheme.colorScheme.inverseOnSurface
                                ),
                                elevation = ButtonDefaults.buttonElevation(
                                    defaultElevation = 0.dp, pressedElevation = 0.dp
                                ),
                                modifier = Modifier.height(52.dp)
                            ) { Text("إلغاء", fontWeight = FontWeight.Bold) }
                            GradientButton(
                                text = "تأكيد الاستيراد (${Numbers.int(preview.applicableCount)} صف)",
                                enabled = preview.applicableCount > 0,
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
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            is ImportPhase.Done -> {
                val result = current.result
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(88.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.CheckCircle, contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                    Text(
                        "اكتمل الاستيراد",
                        style = MaterialTheme.typography.headlineMedium,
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
                    Box(
                        modifier = Modifier
                            .size(88.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.errorContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.ErrorOutline, contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                    Text(
                        "تعذّر الاستيراد",
                        style = MaterialTheme.typography.headlineMedium,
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
                    V3TonalButton(
                        text = "رجوع",
                        onClick = onBack,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

/** One preview row: verdict icon in a tonal circle + name + the reason/note line. */
@Composable
private fun ImportPreviewRowCard(row: com.louay.storepos.data.repo.ImportPreviewRow) {
    val parsed = row.parsed
    val (icon, verdict) = when (row.action) {
        ImportAction.CREATE -> Icons.Filled.FileUpload to "إنشاء جديد"
        ImportAction.UPDATE -> Icons.Filled.Update to "تحديث"
        ImportAction.SKIP -> Icons.Filled.SkipNext to "تخطٍّ"
    }
    val iconContainer = if (row.action == ImportAction.SKIP) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val iconContent = if (row.action == ImportAction.SKIP) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }
    PremiumCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(iconContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconContent, modifier = Modifier.size(20.dp))
            }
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
