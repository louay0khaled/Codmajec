package com.louay.storepos.ui.settings

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.louay.storepos.AppContainer
import com.louay.storepos.data.session.AppTheme
import com.louay.storepos.data.session.ThemeMode
import com.louay.storepos.ui.theme.ThemeOptionCard
import com.louay.storepos.ui.components.BrandMark
import com.louay.storepos.ui.components.GradientButton
import com.louay.storepos.ui.components.LogoImage
import com.louay.storepos.ui.components.PremiumCard
import com.louay.storepos.ui.components.rememberAppVersionName
import com.louay.storepos.ui.components.PremiumTextField
import com.louay.storepos.util.BiometricAuth
import com.louay.storepos.util.ImageStore
import com.louay.storepos.util.Numbers
import com.louay.storepos.util.ShopShortcut
import kotlinx.coroutines.launch
import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.material3.Switch
import androidx.core.content.ContextCompat
import com.louay.storepos.data.session.ThermalPrinterSettings
import com.louay.storepos.util.ThermalPrinter

private enum class PinAction { SET, CHANGE, REMOVE }

@Composable
fun SettingsScreen(container: AppContainer) {
    val session by container.sessionRepository.session
        .collectAsStateWithLifecycle(initialValue = null)
    val themeMode by container.settingsRepository.themeMode
        .collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
    val appTheme by container.settingsRepository.appTheme
        .collectAsStateWithLifecycle(initialValue = AppTheme.APPLE)
    val securityEnabled by container.settingsRepository.securityEnabled
        .collectAsStateWithLifecycle(initialValue = false)
    val biometricEnabled by container.settingsRepository.biometricEnabled
        .collectAsStateWithLifecycle(initialValue = false)
    val lastCloudBackupAt by container.settingsRepository.lastCloudBackupAt
        .collectAsStateWithLifecycle(initialValue = 0L)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val appVersion = rememberAppVersionName()
    var exportingAll by remember { mutableStateOf(false) }
    var sendingCloudBackup by remember { mutableStateOf(false) }

    var storeName by remember { mutableStateOf("") }
    var ownerPhone by remember { mutableStateOf("") }
    var profileLoaded by remember { mutableStateOf(false) }
    var profileError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(session) {
        val s = session
        if (s != null && !profileLoaded) {
            storeName = s.storeName
            ownerPhone = s.ownerPhone
            profileLoaded = true
        }
    }

    var pinAction by remember { mutableStateOf<PinAction?>(null) }
    // Set when the security switch was flipped ON with no PIN yet: after the
    // owner completes the create-PIN dialog, the switch turns itself on.
    var enableSecurityAfterPinSet by remember { mutableStateOf(false) }

    // ---- Home-screen shortcut (v1.9.2) ----
    // Best-effort refresh of the pinned shortcut after name/logo changes,
    // and the pin action itself. All silent-on-failure (see ShopShortcut).
    var pinningShortcut by remember { mutableStateOf(false) }
    fun shortcutLogoBitmap(logoPath: String): android.graphics.Bitmap? =
        if (logoPath.isBlank()) null
        else ImageStore.decodeSampled(logoPath, 192)
    fun refreshShopShortcut(name: String, logoPath: String) {
        scope.launch {
            val bmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { shortcutLogoBitmap(logoPath) }.getOrNull()
            }
            ShopShortcut.update(context, name, bmp)
        }
    }
    fun pinShopShortcut() {
        val name = session?.storeName.orEmpty()
        val logoPath = session?.logoPath.orEmpty()
        pinningShortcut = true
        scope.launch {
            val bmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { shortcutLogoBitmap(logoPath) }.getOrNull()
            }
            val accepted = ShopShortcut.requestPin(context, name, bmp)
            snackbar.showSnackbar(
                if (accepted) "إذا ظهرت نافذة من النظام، أكّد تثبيت الاختصار"
                else "تعذّر طلب التثبيت — مشغّل الشاشة لا يدعمه"
            )
            pinningShortcut = false
        }
    }

    // ---- Owner logo (v1.9) ----
    var logoBusy by remember { mutableStateOf(false) }
    val logoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            logoBusy = true
            scope.launch {
                runCatching {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        container.imageStore.importLogo(uri)
                    }
                }.onSuccess { path ->
                    container.sessionRepository.setLogoPath(path)
                    refreshShopShortcut(session?.storeName.orEmpty(), path)
                    snackbar.showSnackbar("تم حفظ شعار المحل")
                }.onFailure {
                    snackbar.showSnackbar("تعذّر استيراد الشعار: ${it.message}")
                }
                logoBusy = false
            }
        }
    }

    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }
    var showImportConfirm by remember { mutableStateOf(false) }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingImportUri = uri
            showImportConfirm = true
        }
    }

    val current = session
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // ---- بيانات المحل ----
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("بيانات المحل", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "تظهر هذه البيانات في ترويسة كل فاتورة.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    PremiumTextField(
                        value = storeName,
                        onValueChange = { storeName = it; profileError = null },
                        label = "اسم المحل التجاري",
                        leadingIcon = Icons.Filled.Storefront
                    )
                    PremiumTextField(
                        value = ownerPhone,
                        onValueChange = { ownerPhone = Numbers.sanitizePhone(it); profileError = null },
                        label = "رقم هاتف صاحب المحل",
                        leadingIcon = Icons.Filled.Phone,
                        keyboardType = KeyboardType.Phone
                    )
                    profileError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    }
                    GradientButton(
                        text = "حفظ",
                        onClick = {
                            when {
                                storeName.isBlank() -> profileError = "أدخل اسم المحل التجاري"
                                !Numbers.isValidPhone(ownerPhone) ->
                                    profileError = "أدخل رقم هاتف صحيح (7 إلى 15 رقمًا)"
                                else -> scope.launch {
                                    container.sessionRepository.updateProfile(storeName.trim(), ownerPhone)
                                    refreshShopShortcut(storeName.trim(), current?.logoPath.orEmpty())
                                    snackbar.showSnackbar("تم حفظ بيانات المحل")
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // ---- شعار المحل (v1.9) ----
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("شعار المحل", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "يظهر شعارك في قائمة التنقّل وأعلى فواتير PDF والإيصالات الحرارية وملفات الإكسل، " +
                            "ويسافر مع النسخة الاحتياطية. الصور الشفافة مدعومة.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val logoPath = current?.logoPath.orEmpty()
                    if (logoPath.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LogoImage(
                                path = logoPath,
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            )
                            Spacer(Modifier.padding(horizontal = 8.dp))
                            Column {
                                TextButton(
                                    enabled = !logoBusy,
                                    onClick = { logoLauncher.launch("image/*") }
                                ) { Text("تغيير الشعار") }
                                TextButton(
                                    enabled = !logoBusy,
                                    onClick = {
                                        scope.launch {
                                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                runCatching { java.io.File(logoPath).delete() }
                                            }
                                            container.sessionRepository.setLogoPath("")
                                            refreshShopShortcut(session?.storeName.orEmpty(), "")
                                            snackbar.showSnackbar("تمت إزالة الشعار")
                                        }
                                    }
                                ) {
                                    Text("إزالة الشعار", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    } else {
                        GradientButton(
                            text = if (logoBusy) "جارٍ الاستيراد…" else "اختيار شعار من المعرض",
                            onClick = { logoLauncher.launch("image/*") },
                            enabled = !logoBusy,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // ---- اختصار الشاشة الرئيسية (v1.9.2) ----
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "اختصار باسم محلك على الشاشة الرئيسية",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "ثبّت اختصارًا على شاشتك الرئيسية باسم محلك وشعاره — لمسة واحدة وتفتح تطبيقك. " +
                            "وعند تغيير الاسم أو الشعار لاحقًا يُحدَّث الاختصار المثبّت تلقائيًا.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val logoPath = current?.logoPath.orEmpty()
                        if (logoPath.isNotBlank()) {
                            LogoImage(
                                path = logoPath,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                                    .background(androidx.compose.ui.graphics.Color(0xFF0C0C0F)),
                                contentAlignment = Alignment.Center
                            ) {
                                BrandMark(
                                    modifier = Modifier.size(34.dp),
                                    tint = androidx.compose.ui.graphics.Color(0xFFD4AF37)
                                )
                            }
                        }
                        Spacer(Modifier.padding(horizontal = 8.dp))
                        Column {
                            Text(
                                current?.storeName?.takeIf { it.isNotBlank() } ?: "متجري POS",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "هكذا سيظهر الاختصار على شاشتك",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (ShopShortcut.isSupported(context)) {
                        GradientButton(
                            text = if (pinningShortcut) "جارٍ الطلب…" else "تثبيت الاختصار",
                            onClick = { pinShopShortcut() },
                            enabled = !pinningShortcut,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text(
                            "مشغّل الشاشة الرئيسية (Launcher) في هاتفك لا يدعم تثبيت الاختصارات.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Text(
                        "ملاحظة: اسم التطبيق وأيقونته داخل درج التطبيقات يبقيان بهوية «متجري POS» — " +
                            "أندرويد لا يسمح لأي تطبيق بتغيير اسمه أو أيقونته بعد التثبيت، والاختصار هو الطريق المتاح.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // ---- الأمان (v1.9: مفتاح رئيسي + بصمة؛ v1.9.2: القفل عند الإغلاق فقط) ----
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("الأمان", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("قفل التطبيق", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "عند التفعيل يقفل التطبيق عند إغلاقه نهائيًا فقط (إزالته من التطبيقات الحديثة)، " +
                                    "ويبقى مفتوحًا ما دام يعمل في الخلفية — ولا يفتح عند الإغلاق إلا برقمك السري أو بصمتك.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = securityEnabled,
                            onCheckedChange = { wantOn ->
                                if (wantOn && current?.pin.isNullOrEmpty()) {
                                    // Security needs a PIN first: route through
                                    // the create-PIN flow, then switch on.
                                    enableSecurityAfterPinSet = true
                                    pinAction = PinAction.SET
                                } else {
                                    scope.launch {
                                        container.settingsRepository.setSecurityEnabled(wantOn)
                                    }
                                }
                            }
                        )
                    }
                    if (securityEnabled && BiometricAuth.canAuthenticate(context)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("الدخول بالبصمة", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "افتح القفل ببصمة هاتفك بدل الرقم السري",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = biometricEnabled,
                                onCheckedChange = { wantBio ->
                                    scope.launch {
                                        container.settingsRepository.setBiometricEnabled(wantBio)
                                    }
                                }
                            )
                        }
                    }
                    if (current?.pin.isNullOrEmpty()) {
                        Text(
                            "لا يوجد رقم سري حاليًا — التطبيق يفتح مباشرة.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = { pinAction = PinAction.SET }) {
                            Icon(Icons.Filled.Lock, contentDescription = null)
                            Spacer(Modifier.padding(horizontal = 4.dp))
                            Text("تعيين رقم سري")
                        }
                    } else {
                        Text(
                            if (securityEnabled) "الرقم السري مفعّل — يُطلب عند كل دخول."
                            else "القفل متوقّف حاليًا — الرقم السري محفوظ ويُستخدم فور تفعيل القفل.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row {
                            TextButton(onClick = { pinAction = PinAction.CHANGE }) {
                                Icon(Icons.Filled.Lock, contentDescription = null)
                                Spacer(Modifier.padding(horizontal = 4.dp))
                                Text("تغيير الرقم السري")
                            }
                            TextButton(onClick = { pinAction = PinAction.REMOVE }) {
                                Text("إزالة الرقم السري", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }

            // ---- المظهر ----
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("المظهر", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    ThemeMode.entries.forEach { mode ->
                        val label = when (mode) {
                            ThemeMode.LIGHT -> "فاتح"
                            ThemeMode.DARK -> "داكن"
                            ThemeMode.SYSTEM -> "حسب النظام"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    scope.launch { container.settingsRepository.setThemeMode(mode) }
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = themeMode == mode,
                                onClick = {
                                    scope.launch { container.settingsRepository.setThemeMode(mode) }
                                }
                            )
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }

            // ---- الثيمات (v1.7) ----
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("الثيمات", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "اختر مظهر التطبيق — يُطبَّق فورًا دون إعادة تشغيل.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AppTheme.entries.forEach { theme ->
                        ThemeOptionCard(
                            theme = theme,
                            selected = appTheme == theme,
                            onSelect = {
                                scope.launch { container.settingsRepository.setAppTheme(theme) }
                            },
                            compact = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // ---- النسخ الاحتياطي ----
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("النسخ الاحتياطي", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "بيانات متجرك محفوظة على هذا الجهاز فقط. صدّر نسخة احتياطية بانتظام واحتفظ بها في مكان آمن.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TextButton(onClick = {
                            scope.launch {
                                runCatching { container.backupRepository.exportToDownloads() }
                                    .onSuccess { location ->
                                        snackbar.showSnackbar("تم حفظ النسخة الاحتياطية في $location")
                                    }
                                    .onFailure { snackbar.showSnackbar("فشل التصدير: ${it.message}") }
                            }
                        }) {
                            Icon(Icons.Filled.Backup, contentDescription = null)
                            Spacer(Modifier.padding(horizontal = 4.dp))
                            Text("تصدير نسخة احتياطية")
                        }
                        TextButton(onClick = { importLauncher.launch(arrayOf("application/json")) }) {
                            Icon(Icons.Filled.Restore, contentDescription = null)
                            Spacer(Modifier.padding(horizontal = 4.dp))
                            Text("استيراد نسخة")
                        }
                    }
                }
            }

            // ---- النسخة الاحتياطية السحابية (بالمشاركة) ----
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "النسخة الاحتياطية السحابية",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "النسخة تبقى عندك: أرسلها إلى تيليجرامك «الرسائل المحفوظة» أو Google Drive؛ " +
                            "التطبيق نفسه لا يتصل بالإنترنت أبدًا. وعند الحاجة للاستعادة: نزّل الملف على " +
                            "الجهاز ثم اختر «استيراد نسخة» من بطاقة النسخ الاحتياطي أعلاه.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (lastCloudBackupAt <= 0L) {
                        Text(
                            "آخر إرسال: لم تُرسَل بعد",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else {
                        Text(
                            "آخر إرسال: ${Numbers.formatDateTime(lastCloudBackupAt)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        val ageMs = System.currentTimeMillis() - lastCloudBackupAt
                        if (ageMs > 7L * 24 * 60 * 60 * 1000) {
                            Text(
                                "مرّ أكثر من 7 أيام على آخر نسخة سحابية — أرسل نسخة جديدة الآن.",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = com.louay.storepos.ui.theme.AccentAmber
                            )
                        }
                    }
                    if (sendingCloudBackup) {
                        Box(
                            Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    } else {
                        GradientButton(
                            text = "إرسال نسخة احتياطية",
                            icon = Icons.Filled.CloudUpload,
                            onClick = {
                                sendingCloudBackup = true
                                scope.launch {
                                    runCatching {
                                        val file = container.backupRepository.createShareBackupFile()
                                        container.settingsRepository.setLastCloudBackupAt(
                                            System.currentTimeMillis()
                                        )
                                        context.startActivity(
                                            Intent.createChooser(
                                                container.backupRepository.shareIntent(file),
                                                "إرسال النسخة الاحتياطية إلى…"
                                            )
                                        )
                                    }.onFailure {
                                        snackbar.showSnackbar("فشل تجهيز النسخة: ${it.message}")
                                    }
                                    sendingCloudBackup = false
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // ---- التصدير الشامل ----
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("التصدير الشامل", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "ملف إكسل واحد يضم كل الأقسام: ملخص عام، المخزون، الزبائن ومدفوعاتهم وديونهم، والمبيعات وبنودها.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (exportingAll) {
                        Box(
                            Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    } else {
                        GradientButton(
                            text = "إنشاء ملف إكسل شامل لكل الأقسام",
                            icon = Icons.Filled.FileDownload,
                            onClick = {
                                exportingAll = true
                                scope.launch {
                                    runCatching { container.exportRepository.exportAll() }
                                        .onSuccess { exported ->
                                            Toast.makeText(
                                                context,
                                                "تم حفظ الملف في ${exported.downloadsLabel}",
                                                Toast.LENGTH_LONG
                                            ).show()
                                            val intent = container.exportRepository.shareIntent(exported.file)
                                            context.startActivity(
                                                Intent.createChooser(intent, "مشاركة ملف الإكسل الشامل")
                                            )
                                        }
                                        .onFailure {
                                            Toast.makeText(
                                                context,
                                                "فشل التصدير: ${it.message}",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    exportingAll = false
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // ---- الطابعة الحرارية (بلوتوث ESC/POS) — v1.6 ----
            val thermal by container.settingsRepository.thermalPrinter
                .collectAsStateWithLifecycle(initialValue = ThermalPrinterSettings())
            var showPrinterPicker by remember { mutableStateOf(false) }
            var testingPrinter by remember { mutableStateOf(false) }
            fun persistThermal(updated: ThermalPrinterSettings) {
                scope.launch { container.settingsRepository.setThermalPrinter(updated) }
            }
            val btPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) {
                    showPrinterPicker = true
                } else {
                    Toast.makeText(
                        context,
                        "يلزم منح إذن البلوتوث لاختيار الطابعة الحرارية",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
            fun openPrinterPicker() {
                if (Build.VERSION.SDK_INT >= 31 &&
                    ContextCompat.checkSelfPermission(
                        context, Manifest.permission.BLUETOOTH_CONNECT
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                } else {
                    showPrinterPicker = true
                }
            }
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("الطابعة الحرارية (بلوتوث)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "اطبع الإيصالات على طابعة حرارية مقترنة بالبلوتوث (ESC/POS) — بالإضافة إلى طباعة PDF الحالية.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                thermal.name ?: "لم يتم اختيار طابعة بعد",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold
                            )
                            thermal.mac?.let {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        TextButton(onClick = { openPrinterPicker() }) {
                            Text(if (thermal.configured) "تغيير الطابعة" else "اختيار الطابعة")
                        }
                    }
                    Text("عرض الورق", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row {
                        listOf(
                            "58 مم" to ThermalPrinterSettings.WIDTH_58MM,
                            "80 مم" to ThermalPrinterSettings.WIDTH_80MM
                        ).forEach { (label, dots) ->
                            Row(
                                modifier = Modifier
                                    .clickable { persistThermal(thermal.copy(widthDots = dots)) }
                                    .padding(vertical = 4.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = thermal.widthDots == dots,
                                    onClick = { persistThermal(thermal.copy(widthDots = dots)) }
                                )
                                Text(label, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("طباعة تلقائية بعد البيع", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "تُطبع الفاتورة حراريًا فور إتمام البيع",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = thermal.autoPrint,
                            onCheckedChange = { persistThermal(thermal.copy(autoPrint = it)) }
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("فتح درج الكاش عند الطباعة", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "يرسل نبضة فتح الدرج مع كل طباعة",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = thermal.drawerPulse,
                            onCheckedChange = { persistThermal(thermal.copy(drawerPulse = it)) }
                        )
                    }
                    TextButton(
                        enabled = thermal.configured && !testingPrinter,
                        onClick = {
                            testingPrinter = true
                            scope.launch {
                                ThermalPrinter.printTest(
                                    context, thermal, session?.storeName ?: "متجري"
                                ).onSuccess {
                                    Toast.makeText(context, "تم إرسال صفحة الاختبار", Toast.LENGTH_SHORT).show()
                                }.onFailure { e ->
                                    Toast.makeText(
                                        context,
                                        e.message ?: "فشلت الطباعة التجريبية",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                                testingPrinter = false
                            }
                        }
                    ) {
                        Text(if (testingPrinter) "جارٍ الطباعة…" else "طباعة تجريبية")
                    }
                    if (!thermal.configured) {
                        Text(
                            "اختر طابعة مقترنة أولًا لتفعيل الطباعة التجريبية والتلقائية.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (showPrinterPicker) {
                val devices = remember(showPrinterPicker) {
                    runCatching {
                        @Suppress("DEPRECATION")
                        BluetoothAdapter.getDefaultAdapter()?.bondedDevices?.toList().orEmpty()
                    }.getOrDefault(emptyList())
                }
                AlertDialog(
                    onDismissRequest = { showPrinterPicker = false },
                    title = { Text("اختر الطابعة المقترنة") },
                    text = {
                        Column {
                            if (devices.isEmpty()) {
                                Text(
                                    "لا توجد أجهزة بلوتوث مقترنة. اقرن الطابعة من إعدادات البلوتوث في الهاتف أولًا ثم عُد إلى هنا.",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            devices.forEach { device ->
                                val deviceName = runCatching { device.name }.getOrNull()
                                    ?: "جهاز بلوتوث"
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            persistThermal(
                                                thermal.copy(mac = device.address, name = deviceName)
                                            )
                                            showPrinterPicker = false
                                        }
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(deviceName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                                        Text(
                                            device.address,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            if (thermal.configured) {
                                TextButton(onClick = {
                                    persistThermal(thermal.copy(mac = null, name = null))
                                    showPrinterPicker = false
                                }) {
                                    Text("إلغاء اختيار الطابعة", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    },
                    confirmButton = {},
                    dismissButton = {
                        TextButton(onClick = { showPrinterPicker = false }) { Text("إغلاق") }
                    }
                )
            }

            // ---- حول + خروج ----
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Info, contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.padding(horizontal = 6.dp))
                        Column {
                            Text("متجري POS — الإصدار $appVersion", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "طُوِّر بواسطة لؤي خالد",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = { scope.launch { container.sessionRepository.logout() } },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.padding(horizontal = 6.dp))
                Text("تسجيل الخروج", color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(8.dp))
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp))
    }

    pinAction?.let { action ->
        PinDialog(
            action = action,
            currentPin = current?.pin ?: "",
            onDismiss = {
                pinAction = null
                enableSecurityAfterPinSet = false
            },
            onApply = { newPin ->
                pinAction = null
                val enableAfter = enableSecurityAfterPinSet
                enableSecurityAfterPinSet = false
                scope.launch {
                    container.sessionRepository.setPin(newPin)
                    when {
                        // PIN removed while the lock was on: the lock cannot
                        // outlive its PIN — switch security off with it
                        // (setSecurityEnabled also clears the biometric flag).
                        newPin.isEmpty() -> {
                            if (securityEnabled) {
                                container.settingsRepository.setSecurityEnabled(false)
                            }
                            snackbar.showSnackbar("تمت إزالة الرقم السري")
                        }
                        // The switch was flipped on with no PIN: now that one
                        // exists, complete the owner's original intent.
                        enableAfter -> {
                            container.settingsRepository.setSecurityEnabled(true)
                            snackbar.showSnackbar("تم حفظ الرقم السري وتفعيل قفل التطبيق")
                        }
                        else -> snackbar.showSnackbar("تم حفظ الرقم السري")
                    }
                }
            }
        )
    }

    if (showImportConfirm) {
        AlertDialog(
            onDismissRequest = { showImportConfirm = false },
            title = { Text("استيراد نسخة احتياطية") },
            text = {
                Text("سيتم حذف جميع البيانات الحالية (المنتجات والزبائن والفواتير) واستبدالها بمحتوى النسخة المختارة. هل أنت متأكد؟")
            },
            confirmButton = {
                TextButton(onClick = {
                    showImportConfirm = false
                    val uri = pendingImportUri
                    if (uri != null) {
                        scope.launch {
                            runCatching { container.backupRepository.importFrom(uri) }
                                .onSuccess { snackbar.showSnackbar("تم استيراد النسخة الاحتياطية بنجاح") }
                                .onFailure { snackbar.showSnackbar("فشل الاستيراد: ${it.message}") }
                        }
                    }
                }) { Text("نعم، استيراد وحذف الحالي") }
            },
            dismissButton = {
                TextButton(onClick = { showImportConfirm = false }) { Text("إلغاء") }
            }
        )
    }
}

@Composable
private fun PinDialog(
    action: PinAction,
    currentPin: String,
    onDismiss: () -> Unit,
    onApply: (String) -> Unit
) {
    var currentText by remember { mutableStateOf("") }
    var newText by remember { mutableStateOf("") }
    var confirmText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val title = when (action) {
        PinAction.SET -> "تعيين رقم سري"
        PinAction.CHANGE -> "تغيير الرقم السري"
        PinAction.REMOVE -> "إزالة الرقم السري"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (action != PinAction.SET) {
                    PremiumTextField(
                        value = currentText,
                        onValueChange = { currentText = Numbers.sanitizeInteger(it).take(6); error = null },
                        label = "الرقم السري الحالي",
                        leadingIcon = Icons.Filled.Lock,
                        keyboardType = KeyboardType.NumberPassword,
                        isPassword = true
                    )
                }
                if (action != PinAction.REMOVE) {
                    PremiumTextField(
                        value = newText,
                        onValueChange = { newText = Numbers.sanitizeInteger(it).take(6); error = null },
                        label = "الرقم السري الجديد (4 إلى 6 أرقام)",
                        leadingIcon = Icons.Filled.Lock,
                        keyboardType = KeyboardType.NumberPassword,
                        isPassword = true
                    )
                    PremiumTextField(
                        value = confirmText,
                        onValueChange = { confirmText = Numbers.sanitizeInteger(it).take(6); error = null },
                        label = "تأكيد الرقم السري الجديد",
                        leadingIcon = Icons.Filled.Lock,
                        keyboardType = KeyboardType.NumberPassword,
                        isPassword = true
                    )
                }
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when {
                    action != PinAction.SET && currentText != currentPin ->
                        error = "الرقم السري الحالي غير صحيح"
                    action != PinAction.REMOVE && newText.length !in 4..6 ->
                        error = "الرقم السري يجب أن يكون من 4 إلى 6 أرقام"
                    action != PinAction.REMOVE && newText != confirmText ->
                        error = "تأكيد الرقم السري لا يطابق الجديد"
                    else -> onApply(if (action == PinAction.REMOVE) "" else newText)
                }
            }) { Text(if (action == PinAction.REMOVE) "إزالة" else "حفظ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}
