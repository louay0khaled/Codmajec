package com.louay.storepos.ui.settings

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.louay.storepos.AppContainer
import com.louay.storepos.data.session.AppTheme
import com.louay.storepos.data.session.SettingsRepository
import com.louay.storepos.data.session.ThemeMode
import com.louay.storepos.data.session.ThermalPrinterSettings
import com.louay.storepos.ui.components.AnimatedIconButton
import com.louay.storepos.ui.components.BrandMark
import com.louay.storepos.ui.components.GradientButton
import com.louay.storepos.ui.components.LogoImage
import com.louay.storepos.ui.components.PremiumCard
import com.louay.storepos.ui.components.PremiumTextField
import com.louay.storepos.ui.components.SectionHeader
import com.louay.storepos.ui.components.Spacing
import com.louay.storepos.ui.components.rememberAppVersionName
import com.louay.storepos.ui.theme.ThemeOptionCard
import com.louay.storepos.ui.theme.displayName
import com.louay.storepos.util.BiometricAuth
import com.louay.storepos.util.ImageStore
import com.louay.storepos.util.Numbers
import com.louay.storepos.util.RateQuote
import com.louay.storepos.util.ShopShortcut
import com.louay.storepos.util.ThermalPrinter
import kotlinx.coroutines.launch

private enum class PinAction { SET, CHANGE, REMOVE }

/**
 * USD rate-fetch test state (v1.2, Phase-0 prototype): idle shows the
 * last persisted quote (if any); failure carries the fetcher's Arabic
 * reason verbatim — failures are shown, never swallowed.
 */
private sealed interface RateFetchUiState {
    data object Idle : RateFetchUiState
    data object Loading : RateFetchUiState
    data class Success(val quote: RateQuote) : RateFetchUiState
    data class Failure(val reason: String) : RateFetchUiState
}

/**
 * Settings, reorganized (commercial v1.1.1, owner: the page was «عشوائية
 * جدًا وغير منتظمة»). The screen is now calm, ordered sections —
 * المحل، المظهر، الأمان، الأصوات، النسخ الاحتياطي، الطابعة، سعر الصرف
 * (بطاقة اختبار جلب الدولار، أُضيفت في v1.2 Phase-0)، حول التطبيق —
 * each introduced by a [SectionHeader] and built from the same
 * PremiumCards as before. EVERY control from the old flat page survives
 * in its new home; the ONLY removal is the v1.5 cloud-share backup card
 * (Telegram/Drive share-sheet), superseded by the automatic folder backup
 * — manual file export/import stays, it is the restore path.
 */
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
    // v1.10 — auto-backup + sound/motion settings state.
    val autoBackupEnabled by container.settingsRepository.autoBackupEnabled
        .collectAsStateWithLifecycle(initialValue = true)
    val autoBackupFolderName by container.settingsRepository.autoBackupFolderName
        .collectAsStateWithLifecycle(initialValue = "")
    val lastAutoBackupAt by container.settingsRepository.lastAutoBackupAt
        .collectAsStateWithLifecycle(initialValue = 0L)
    val autoBackupStatus by container.settingsRepository.autoBackupStatus
        .collectAsStateWithLifecycle(initialValue = 0)
    val soundEnabled by container.settingsRepository.soundEnabled
        .collectAsStateWithLifecycle(initialValue = true)
    // v1.2 — chosen sound pack (0 = «احترافية هادئة», 1 = «كاشير كلاسيكية»).
    val soundPack by container.settingsRepository.soundPack
        .collectAsStateWithLifecycle(initialValue = 0)
    val animationsEnabled by container.settingsRepository.animationsEnabled
        .collectAsStateWithLifecycle(initialValue = true)
    val thermal by container.settingsRepository.thermalPrinter
        .collectAsStateWithLifecycle(initialValue = ThermalPrinterSettings())
    // v1.2 (Phase-0) — USD rate-fetch prototype state.
    val lastRateQuote by container.settingsRepository.lastRateQuote
        .collectAsStateWithLifecycle(initialValue = null)
    // v1.2-dev.2 — automatic refresh: the owner's on/off preference and
    // the cached quote's provenance («يدوي» / «تلقائي»).
    val rateAutoRefresh by container.settingsRepository.rateAutoRefresh
        .collectAsStateWithLifecycle(initialValue = true)
    // v1.2-dev.3 — dual-currency master switch (default OFF).
    val usdEnabled by container.settingsRepository.usdEnabled
        .collectAsStateWithLifecycle(initialValue = false)
    val lastRateSource by container.settingsRepository.lastRateSource
        .collectAsStateWithLifecycle(initialValue = "")
    var rateFetchState by remember { mutableStateOf<RateFetchUiState>(RateFetchUiState.Idle) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val appVersion = rememberAppVersionName()
    var exportingAll by remember { mutableStateOf(false) }
    var themesExpanded by remember { mutableStateOf(false) }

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
        // v1.10: name/logo changes are data changes — the auto-backup
        // snapshot (which carries the profile + logo) refreshes too.
        container.dataChangeBus.ping()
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
                if (accepted) "تم طلب تثبيت الاختصار"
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

    // v1.10: SAF folder picker for the automatic backup. ONE pick grants a
    // persistable read/write permission on that folder only — the app
    // requests NO broad storage permission for this feature.
    val folderPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    context.contentResolver.takePersistableUriPermission(uri, flags)
                    val name = androidx.documentfile.provider.DocumentFile
                        .fromTreeUri(context, uri)?.name ?: "مجلد مختار"
                    container.settingsRepository.setAutoBackupFolder(uri.toString(), name)
                    // Produce a first auto-backup in the new folder right away.
                    container.dataChangeBus.ping()
                    snackbar.showSnackbar("تم اختيار المجلد")
                }.onFailure {
                    snackbar.showSnackbar("تعذّر اعتماد هذا المجلد: ${it.message}")
                }
            }
        }
    }

    // ---- Thermal printer picker (v1.6) ----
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

    val current = session
    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // ================= ١) المحل =================
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                SectionHeader("المحل")
            }

            // ---- بيانات المحل ----
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("بيانات المحل", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
                    val logoPath = current?.logoPath.orEmpty()
                    if (logoPath.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LogoImage(
                                path = logoPath,
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            Spacer(Modifier.padding(horizontal = Spacing.sm))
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val logoPath = current?.logoPath.orEmpty()
                        if (logoPath.isNotBlank()) {
                            LogoImage(
                                path = logoPath,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(androidx.compose.ui.graphics.Color(0xFF0C0C0F)),
                                contentAlignment = Alignment.Center
                            ) {
                                BrandMark(
                                    modifier = Modifier.size(34.dp),
                                    tint = androidx.compose.ui.graphics.Color(0xFFD4AF37)
                                )
                            }
                        }
                        Spacer(Modifier.padding(horizontal = Spacing.sm))
                        Column {
                            Text(
                                current?.storeName?.takeIf { it.isNotBlank() } ?: "متجري POS",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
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
                }
            }

            // ================= ٢) المظهر =================
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                SectionHeader("المظهر")
            }

            PremiumCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // الهوية البصرية الحالية + تغييرها (قائمة الثيمات مطوية
                    // افتراضيًا — هدوء الصفحة أولًا، والتفاصيل عند الطلب).
                    Text("الهوية البصرية", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "الثيم الحالي: ${appTheme.displayName()}",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        TextButton(onClick = { themesExpanded = !themesExpanded }) {
                            Text(if (themesExpanded) "إغلاق القائمة" else "تغيير الثيم")
                        }
                    }
                    if (themesExpanded) {
                        AppTheme.entries.forEach { theme ->
                            ThemeOptionCard(
                                theme = theme,
                                selected = appTheme == theme,
                                onSelect = {
                                    scope.launch { container.settingsRepository.setAppTheme(theme) }
                                    themesExpanded = false
                                },
                                compact = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    HorizontalDivider()

                    // وضع العرض (فاتح / داكن / حسب النظام).
                    Text("وضع العرض", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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

                    HorizontalDivider()

                    // مفتاح الحركات الرئيسي (كان في بطاقة الأصوات قبل إعادة
                    // التنظيم — مكانه الطبيعي هنا، مع المظهر).
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("حركات الأيقونات والأزرار", style = MaterialTheme.typography.bodyLarge)
                        }
                        Switch(
                            checked = animationsEnabled,
                            onCheckedChange = { enabled ->
                                scope.launch { container.settingsRepository.setAnimationsEnabled(enabled) }
                            }
                        )
                    }
                }
            }

            // ================= ٣) الأمان =================
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                SectionHeader("الأمان")
            }

            // ---- الأمان (v1.9: مفتاح رئيسي + بصمة؛ v1.9.2: القفل عند الإغلاق فقط) ----
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Text("قفل التطبيق والرقم السري", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("قفل التطبيق", style = MaterialTheme.typography.bodyLarge)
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
                            "لا يوجد رقم سري",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = { pinAction = PinAction.SET }) {
                            Icon(Icons.Filled.Lock, contentDescription = null)
                            Spacer(Modifier.padding(horizontal = Spacing.xs))
                            Text("تعيين رقم سري")
                        }
                    } else {
                        Text(
                            if (securityEnabled) "الرقم السري مفعّل"
                            else "الرقم السري محفوظ — القفل متوقّف",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row {
                            TextButton(onClick = { pinAction = PinAction.CHANGE }) {
                                Icon(Icons.Filled.Lock, contentDescription = null)
                                Spacer(Modifier.padding(horizontal = Spacing.xs))
                                Text("تغيير الرقم السري")
                            }
                            TextButton(onClick = { pinAction = PinAction.REMOVE }) {
                                Text("إزالة الرقم السري", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }

            // ================= ٤) الأصوات =================
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                SectionHeader("الأصوات")
            }

            // ---- الأصوات (v1.10) ----
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Text("أصوات العمليات", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("تشغيل الأصوات", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Switch(
                            checked = soundEnabled,
                            onCheckedChange = { enabled ->
                                scope.launch { container.settingsRepository.setSoundEnabled(enabled) }
                            }
                        )
                    }
                    if (soundEnabled) {
                        Text("حزمة الأصوات", style = MaterialTheme.typography.bodyLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            com.louay.storepos.util.SoundManager.PACK_LABELS.forEachIndexed { index, label ->
                                FilterChip(
                                    selected = soundPack == index,
                                    onClick = {
                                        scope.launch {
                                            container.settingsRepository.setSoundPack(index)
                                        }
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }
                        com.louay.storepos.util.SoundEvent.entries.forEach { event ->
                            SoundEventRow(
                                container = container,
                                event = event
                            )
                        }
                    }
                }
            }

            // ================= ٥) النسخ الاحتياطي =================
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                SectionHeader("النسخ الاحتياطي")
            }

            // ---- النسخ الاحتياطي التلقائي (v1.10) ----
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Text(
                        "النسخ الاحتياطي التلقائي",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("التشغيل التلقائي", style = MaterialTheme.typography.bodyLarge)
                        }
                        Switch(
                            checked = autoBackupEnabled,
                            onCheckedChange = { enabled ->
                                scope.launch {
                                    container.settingsRepository.setAutoBackupEnabled(enabled)
                                }
                                if (enabled) container.dataChangeBus.ping()
                            }
                        )
                    }
                    Text(
                        if (autoBackupFolderName.isBlank()) {
                            "المجلد الخارجي: لم يُختر بعد"
                        } else {
                            "المجلد الخارجي: $autoBackupFolderName"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = { folderPickerLauncher.launch(null) }) {
                        Icon(Icons.Filled.Backup, contentDescription = null)
                        Spacer(Modifier.padding(horizontal = Spacing.xs))
                        Text(if (autoBackupFolderName.isBlank()) "اختيار مجلد النسخ" else "تغيير المجلد")
                    }
                    when {
                        lastAutoBackupAt <= 0L -> Text(
                            "آخر نسخة تلقائية: لم تُكتب بعد",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        autoBackupStatus == 2 -> Text(
                            "آخر نسخة تلقائية: ${Numbers.formatDateTime(lastAutoBackupAt)} — " +
                                "تنبيه: المجلد المختار غير متاح؛ النسخة الداخلية محدّثة.",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = com.louay.storepos.ui.theme.AccentAmber
                        )
                        autoBackupStatus == 1 -> Text(
                            "آخر نسخة تلقائية: ${Numbers.formatDateTime(lastAutoBackupAt)} — في المجلد المختار.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        else -> Text(
                            "آخر نسخة تلقائية: ${Numbers.formatDateTime(lastAutoBackupAt)} — داخل التطبيق.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // ---- النسخ الاحتياطي اليدوي (تصدير / استيراد) ----
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("نسخة يدوية", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TextButton(onClick = {
                            scope.launch {
                                runCatching { container.backupRepository.exportToDownloads() }
                                    .onSuccess { location ->
                                        container.soundManager.play(
                                            com.louay.storepos.util.SoundEvent.BACKUP_DONE
                                        )
                                        snackbar.showSnackbar("تم حفظ النسخة الاحتياطية في $location")
                                    }
                                    .onFailure { snackbar.showSnackbar("فشل التصدير: ${it.message}") }
                            }
                        }) {
                            Icon(Icons.Filled.Backup, contentDescription = null)
                            Spacer(Modifier.padding(horizontal = Spacing.xs))
                            Text("تصدير نسخة احتياطية")
                        }
                        TextButton(onClick = { importLauncher.launch(arrayOf("application/json")) }) {
                            Icon(Icons.Filled.Restore, contentDescription = null)
                            Spacer(Modifier.padding(horizontal = Spacing.xs))
                            Text("استيراد نسخة")
                        }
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
                    if (exportingAll) {
                        Box(
                            Modifier.fillMaxWidth().padding(vertical = Spacing.sm),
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

            // ================= ٦) الطابعة =================
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                SectionHeader("الطابعة")
            }

            // ---- الطابعة الحرارية (بلوتوث ESC/POS) — v1.6 ----
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("الطابعة الحرارية (بلوتوث)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
                                    .padding(vertical = Spacing.xs, horizontal = Spacing.xs),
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
                            container.soundManager.play(com.louay.storepos.util.SoundEvent.PRINT)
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
                            "اختر طابعة مقترنة أولًا",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // ================= ٧) سعر الصرف (اختبار الجلب) =================
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                SectionHeader("سعر الصرف")
            }

            // ---- اختبار جلب سعر الدولار (v1.2 — نموذج Phase-0 الأولي) ----
            // Hidden-WebView fetch from «الليرة اليوم» exactly as the owner
            // specified; the quote is test-only for now (nothing prices
            // from it yet) and every failure shows its reason.
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "سعر صرف الدولار — «الليرة اليوم»",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    // تفعيل الدولار (v1.2-dev.3): المفتاح الرئيسي للعملتين.
                    // عند إيقافه لا يظهر أي سعر أو بيع بالدولار في التطبيق
                    // كله؛ وعند تشغيله تبقى كل أسطح الدولار مشروطة بوجود
                    // سعر محفوظ — بلا سعر، بلا أرقام مخترعة.
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("تفعيل الدولار (USD)", style = MaterialTheme.typography.bodyLarge)
                        }
                        Switch(
                            checked = usdEnabled,
                            onCheckedChange = { enabled ->
                                scope.launch { container.settingsRepository.setUsdEnabled(enabled) }
                            }
                        )
                    }
                    // التحديث التلقائي (v1.2-dev.2): عامل خلفي كل 30 دقيقة
                    // + تحديث عند فتح التطبيق إذا كان السعر أقدم من ذلك.
                    // العامل نفسه يفرض هذا المفتاح — لا إعادة جدولة هنا.
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("تحديث تلقائي كل 30 دقيقة", style = MaterialTheme.typography.bodyLarge)
                        }
                        Switch(
                            checked = rateAutoRefresh,
                            onCheckedChange = { enabled ->
                                scope.launch { container.settingsRepository.setRateAutoRefresh(enabled) }
                            }
                        )
                    }
                    val fetching = rateFetchState is RateFetchUiState.Loading
                    GradientButton(
                        text = if (fetching) "جارٍ الجلب…" else "جلب السعر الآن",
                        onClick = {
                            rateFetchState = RateFetchUiState.Loading
                            scope.launch {
                                container.exchangeRateFetcher.fetch(context)
                                    .onSuccess { quote ->
                                        container.settingsRepository.setLastRateQuote(
                                            quote,
                                            SettingsRepository.RATE_SOURCE_MANUAL
                                        )
                                        rateFetchState = RateFetchUiState.Success(quote)
                                    }
                                    .onFailure { error ->
                                        rateFetchState = RateFetchUiState.Failure(
                                            error.message ?: "فشل جلب سعر الصرف لسبب غير معروف"
                                        )
                                    }
                            }
                        },
                        enabled = !fetching,
                        modifier = Modifier.fillMaxWidth()
                    )
                    when (val state = rateFetchState) {
                        RateFetchUiState.Loading -> Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(Modifier.size(18.dp))
                            Spacer(Modifier.width(Spacing.sm))
                            Text(
                                "جارٍ الجلب…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        is RateFetchUiState.Success -> RateQuoteLines(
                            state.quote,
                            "تم الجلب بنجاح",
                            source = SettingsRepository.RATE_SOURCE_MANUAL
                        )
                        is RateFetchUiState.Failure -> SelectionContainer {
                            Text(
                                "فشل الجلب: ${state.reason}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        RateFetchUiState.Idle -> {
                            val saved = lastRateQuote
                            if (saved != null) {
                                RateQuoteLines(
                                    saved,
                                    "آخر سعر محفوظ",
                                    source = lastRateSource.takeIf { it.isNotBlank() }
                                )
                                // مسح السعر المحفوظ (v1.2-dev.2): إثبات
                                // المالك أن لا سعر مُدخلًا مسبقًا في
                                // التطبيق — بعد المسح لا تعرض البطاقة
                                // شيئًا حتى يحدث جلب فعلي.
                                TextButton(onClick = {
                                    scope.launch { container.settingsRepository.clearLastRateQuote() }
                                }) {
                                    Text("مسح السعر المحفوظ", color = MaterialTheme.colorScheme.error)
                                }
                            } else {
                                Text(
                                    "لم يتم جلب السعر بعد على هذا الجهاز.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // ================= ٨) حول التطبيق =================
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                SectionHeader("حول التطبيق")
            }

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
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.padding(horizontal = 6.dp))
                Text("تسجيل الخروج", color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(Spacing.sm))
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = Spacing.md))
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
                            "لا توجد أجهزة بلوتوث مقترنة",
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
                                .onSuccess {
                                    container.soundManager.play(
                                        com.louay.storepos.util.SoundEvent.BACKUP_DONE
                                    )
                                    // The restored data is itself a change:
                                    // snapshot it with the auto-backup too.
                                    container.dataChangeBus.ping()
                                    snackbar.showSnackbar("تم استيراد النسخة الاحتياطية")
                                }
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

/**
 * The fetched USD quote in both lira scales (v1.2, Phase-0 — the owner
 * approved «عرض السعرين بالليرة القديمة و الجديدة»): headline [title],
 * then buy/sell on the OLD scale (the app's working scale), buy/sell on
 * the NEW scale exactly as the site prints them, and the fetch time.
 * All figures go through [Numbers] — English numerals only.
 */
@Composable
private fun RateQuoteLines(quote: RateQuote, title: String, source: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(
            title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            "بالليرة القديمة — شراء: ${Numbers.money(quote.buyOld)} / مبيع: ${Numbers.money(quote.sellOld)}",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            "بالليرة الجديدة — شراء: ${Numbers.money(quote.buyNew)} / مبيع: ${Numbers.money(quote.sellNew)}",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            // With provenance (v1.2-dev.2): «آخر جلب: <time> — <source>»;
            // without it, the plain fetch-time line as before.
            if (source.isNullOrBlank()) {
                "وقت الجلب: ${Numbers.formatDateTime(quote.fetchedAt)}"
            } else {
                "آخر جلب: ${Numbers.formatDateTime(quote.fetchedAt)} — $source"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * One sound event's Settings row (v1.2): the Arabic event label plus a
 * preview button that plays the event in the currently selected pack.
 * Preview-only — pack selection replaced the v1.10 per-event variant
 * chips, so there is nothing to pick per event anymore.
 */
@Composable
private fun SoundEventRow(
    container: AppContainer,
    event: com.louay.storepos.util.SoundEvent
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            event.label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        AnimatedIconButton(
            onClick = { container.soundManager.preview(event) },
            playClick = false
        ) {
            Icon(
                Icons.Filled.PlayArrow,
                contentDescription = "تجربة الصوت",
                tint = MaterialTheme.colorScheme.primary
            )
        }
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
