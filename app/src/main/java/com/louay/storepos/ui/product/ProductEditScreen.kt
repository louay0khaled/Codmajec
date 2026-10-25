package com.louay.storepos.ui.product

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.louay.storepos.AppContainer
import com.louay.storepos.data.local.CategoryEntity
import com.louay.storepos.data.local.ProductEntity
import com.louay.storepos.data.local.ProductVariantEntity
import com.louay.storepos.data.local.Units
import com.louay.storepos.data.repo.StoreRepository
import com.louay.storepos.ui.components.ArtisanBottomBar
import com.louay.storepos.ui.components.BarcodeScannerDialog
import com.louay.storepos.ui.components.PrimaryButton
import com.louay.storepos.ui.components.ProductImage
import com.louay.storepos.ui.components.SectionHeader
import com.louay.storepos.ui.components.Spacing
import com.louay.storepos.ui.components.WarmCard
import com.louay.storepos.ui.components.animatedPress
import com.louay.storepos.ui.theme.BalooFamily
import com.louay.storepos.util.Currency
import com.louay.storepos.util.DisplayUnit
import com.louay.storepos.util.ImageStore
import com.louay.storepos.util.Numbers
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * One editable variant row in the product form (v1.6). Numeric fields are kept
 * as TEXT and normalized with [Numbers.editable] when seeded — the same
 * init-once discipline that fixed the price-zeroing defect applies here.
 * Blank price text means "no override" (the product's price applies).
 */
class VariantDraft(
    val id: Long = 0,
    val createdAt: Long = System.currentTimeMillis(),
    name: String = "",
    sellText: String = "",
    purchaseText: String = "",
    barcode: String = "",
    qtyText: String = "",
    usdSellText: String = "",
    usdBuyText: String = ""
) {
    var name by mutableStateOf(name)
    var sellText by mutableStateOf(sellText)
    var purchaseText by mutableStateOf(purchaseText)
    var barcode by mutableStateOf(barcode)
    var qtyText by mutableStateOf(qtyText)
    /** USD peg text (dev.6); blank = this variant is not pegged. */
    var usdSellText by mutableStateOf(usdSellText)
    /** USD buy peg text (DB v10); blank = this variant's cost is not pegged. */
    var usdBuyText by mutableStateOf(usdBuyText)
    /**
     * Soft duplicate-barcode warning for THIS draft (never blocks saving):
     * the name of the product that already owns the typed code, mirroring
     * the product-level warning's state shape.
     */
    var barcodeOwnerName by mutableStateOf<String?>(null)

    fun toEntity(productId: Long, displayUnit: DisplayUnit): ProductVariantEntity = ProductVariantEntity(
        id = id,
        productId = productId,
        name = name.trim(),
        sellPrice = sellText.takeIf { it.isNotBlank() }
            ?.let { Currency.fromDisplay(Numbers.parseDecimal(it), displayUnit) },
        purchasePrice = purchaseText.takeIf { it.isNotBlank() }
            ?.let { Currency.fromDisplay(Numbers.parseDecimal(it), displayUnit) },
        barcode = barcode.trim().ifBlank { null },
        quantity = Numbers.parseDecimal(qtyText),
        createdAt = createdAt,
        usdSellPrice = usdSellText.takeIf { it.isNotBlank() }?.let { Numbers.parseDecimal(it) },
        usdBuyPrice = usdBuyText.takeIf { it.isNotBlank() }?.let { Numbers.parseDecimal(it) }
    )

    companion object {
        fun fromEntity(variant: ProductVariantEntity, displayUnit: DisplayUnit): VariantDraft = VariantDraft(
            id = variant.id,
            createdAt = variant.createdAt,
            name = variant.name,
            sellText = variant.sellPrice?.let { Numbers.editable(Currency.toDisplay(it, displayUnit)) } ?: "",
            purchaseText = variant.purchasePrice?.let { Numbers.editable(Currency.toDisplay(it, displayUnit)) } ?: "",
            barcode = variant.barcode ?: "",
            qtyText = Numbers.editable(variant.quantity),
            usdSellText = variant.usdSellPrice?.let { Numbers.editable(it) } ?: "",
            usdBuyText = variant.usdBuyPrice?.let { Numbers.editable(it) } ?: ""
        )
    }
}

/**
 * The edit form's state, held by the ViewModel so it survives recomposition and
 * activity recreation (e.g. returning from the system camera app). It is filled
 * EXACTLY ONCE per product by [ProductEditViewModel.init]; afterwards, picking
 * an image or scanning a barcode mutates only the imagePath / barcode fields —
 * it can never re-initialize or clobber the price fields.
 */
class ProductFormState {
    /**
     * The display unit captured when the form was initialized: price texts
     * are seeded in this unit and converted back with it on save, so the
     * form stays self-consistent even if the setting changes elsewhere.
     */
    var displayUnit by mutableStateOf(DisplayUnit.NEW)
    var existing by mutableStateOf<ProductEntity?>(null)
    var name by mutableStateOf("")
    var barcode by mutableStateOf("")
    var unit by mutableStateOf(Units.PIECE)
    var quantityText by mutableStateOf("")
    var purchaseText by mutableStateOf("")
    var sellText by mutableStateOf("")
    /** USD peg text (dev.6); while non-blank the product's price follows the dollar. */
    var usdSellText by mutableStateOf("")
    /** USD buy peg text (DB v10); while non-blank the product's cost follows the dollar. */
    var usdBuyText by mutableStateOf("")
    var imagePath by mutableStateOf<String?>(null)
    /** Chosen category (v1.6); null = «بدون فئة». */
    var categoryId by mutableStateOf<Long?>(null)
    /** Variant drafts (v1.6); while non-empty, stock is managed through them. */
    val variants = mutableStateListOf<VariantDraft>()
}

class ProductEditViewModel(
    private val storeRepository: StoreRepository,
    private val imageStore: ImageStore
) : ViewModel() {

    val form = ProductFormState()

    /** Owner-defined categories for the form's selector (v1.6). */
    val categories = storeRepository.observeCategories()

    private var initialized = false
    private var initializedFor: Long? = null

    /**
     * Guarded one-time initialization from the loaded product. Numeric fields
     * are seeded with [Numbers.editable] (no thousands grouping) so they parse
     * back exactly. Any later call for the same product is a no-op.
     */
    fun init(productId: Long?, displayUnit: DisplayUnit) {
        if (initialized && initializedFor == productId) return
        initialized = true
        initializedFor = productId
        form.displayUnit = displayUnit
        if (productId == null) return
        viewModelScope.launch {
            load(productId)?.let { (product, stock) ->
                form.existing = product
                form.name = product.name
                form.barcode = product.barcode ?: ""
                form.unit = product.unit
                form.quantityText = Numbers.editable(stock)
                form.purchaseText = Numbers.editable(Currency.toDisplay(product.purchasePrice, displayUnit))
                form.sellText = Numbers.editable(Currency.toDisplay(product.sellPrice, displayUnit))
                form.usdSellText = product.usdSellPrice?.let { Numbers.editable(it) } ?: ""
                form.usdBuyText = product.usdBuyPrice?.let { Numbers.editable(it) } ?: ""
                form.imagePath = product.imagePath
                form.categoryId = product.categoryId
                // Variant drafts seeded once, like every other field (v1.6).
                form.variants.addAll(
                    storeRepository.variantsOf(productId).map { VariantDraft.fromEntity(it, displayUnit) }
                )
            }
        }
    }

    suspend fun load(productId: Long): Pair<ProductEntity, Double>? {
        val product = storeRepository.getProduct(productId) ?: return null
        return product to storeRepository.stockOf(productId)
    }

    /** The product that already owns [code], for the soft duplicate warning. */
    suspend fun productByBarcode(code: String): ProductEntity? =
        storeRepository.getByBarcode(code)

    /** The variant that already owns [code], for the variant duplicate warning. */
    suspend fun variantByBarcode(code: String): ProductVariantEntity? =
        storeRepository.getVariantByBarcode(code)

    /** A product's display name by id (names a variant's owning product). */
    suspend fun productName(productId: Long): String? =
        storeRepository.getProduct(productId)?.name

    suspend fun saveNew(
        product: ProductEntity,
        quantity: Double,
        variants: List<ProductVariantEntity>
    ): Long = storeRepository.addProductWithVariants(product, quantity, variants)

    suspend fun saveExisting(
        product: ProductEntity,
        quantity: Double?,
        variants: List<ProductVariantEntity>
    ) = storeRepository.updateProductWithVariants(product, quantity, variants)

    suspend fun delete(product: ProductEntity) {
        storeRepository.deleteProduct(product)
        imageStore.deleteImage(product.imagePath)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductEditScreen(
    container: AppContainer,
    productId: Long?,
    onDone: () -> Unit
) {
    val viewModel: ProductEditViewModel = viewModel(factory = viewModelFactory {
        initializer { ProductEditViewModel(container.storeRepository, container.imageStore) }
    })
    val scope = rememberCoroutineScope()
    val isEdit = productId != null

    // Form fields live in the ViewModel (initialized once — see ProductFormState).
    val form = viewModel.form
    val categories by viewModel.categories.collectAsStateWithLifecycle(initialValue = emptyList())
    // USD peg surface (dev.6): the dollar field renders only while the
    // Settings master switch is on; the live equivalent resolves against
    // the saved quote, exactly like POS/Inventory.
    val usdEnabled by container.settingsRepository.usdEnabled
        .collectAsStateWithLifecycle(initialValue = false)
    val lastRateQuote by container.settingsRepository.lastRateQuote
        .collectAsStateWithLifecycle(initialValue = null)
    val rateQuote = if (usdEnabled) lastRateQuote else null
    // Display unit: null until the stored value emits — init waits for it
    // so price texts are never seeded in the wrong unit.
    val displayUnit by container.settingsRepository.displayUnit
        .collectAsStateWithLifecycle(initialValue = null)
    var barcodeOwnerName by remember { mutableStateOf<String?>(null) }
    var showBarcodeScanner by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var unitMenuOpen by remember { mutableStateOf(false) }
    var categoryMenuOpen by remember { mutableStateOf(false) }
    var scanTarget by remember { mutableStateOf<VariantDraft?>(null) }
    var deletingDraft by remember { mutableStateOf<VariantDraft?>(null) }

    LaunchedEffect(productId, displayUnit) {
        displayUnit?.let { viewModel.init(productId, it) }
    }

    // Camera/gallery (v1.8): NO crop-confirmation step — the owner picks or
    // shoots, and the app finishes the job itself: EXIF-normalized decode →
    // AUTOMATIC center-crop to 3:4 → the saveCropped compression pipeline →
    // the path lands straight on the form. One tap, done. Camera and gallery
    // take the identical path (ImageStore.import*AutoCrop, which internally
    // falls back to the legacy adopt/import if decoding ever fails).
    var pendingCapture by remember { mutableStateOf<File?>(null) }
    var pendingCaptureUri by remember { mutableStateOf<Uri?>(null) }
    val context = LocalContext.current
    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val capture = pendingCapture
        pendingCapture = null
        if (success && capture != null) {
            scope.launch {
                val path = withContext(Dispatchers.IO) {
                    container.imageStore.importCameraAutoCrop(capture)
                }
                if (path != null) form.imagePath = path
            }
        }
    }
    // CAMERA gate (dev.9 crash fix): the manifest declares CAMERA for the
    // barcode scanner; while that permission is revoked, delegating
    // IMAGE_CAPTURE throws SecurityException on Xiaomi/MIUI — ask first,
    // launch the capture on grant, never crash on denial.
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val uri = pendingCaptureUri
        if (granted && uri != null) {
            runCatching { cameraLauncher.launch(uri) }
                .onFailure {
                    Toast.makeText(context, "تعذّر فتح الكاميرا", Toast.LENGTH_SHORT).show()
                }
        } else {
            pendingCapture = null
            pendingCaptureUri = null
            if (!granted) {
                Toast.makeText(context, "يلزم إذن الكاميرا لالتقاط صورة", Toast.LENGTH_SHORT).show()
            }
        }
    }
    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val path = withContext(Dispatchers.IO) {
                    container.imageStore.importGalleryAutoCrop(uri)
                }
                if (path != null) form.imagePath = path
            }
        }
    }

    // Soft duplicate-barcode warning (never blocks saving): scans resolve to the
    // first product owning the code, so the owner is warned before it happens.
    LaunchedEffect(form.barcode) {
        val code = form.barcode.trim()
        if (code.isBlank()) {
            barcodeOwnerName = null
            return@LaunchedEffect
        }
        delay(400)
        val owner = runCatching { viewModel.productByBarcode(code) }.getOrNull()
        barcodeOwnerName = if (owner != null && owner.id != (productId ?: -1L)) owner.name else null
    }

    // The SYP price texts are typed in the form's display unit; every
    // figure derived below (stored prices, the warning) is canonical OLD.
    val purchase = Currency.fromDisplay(Numbers.parseDecimal(form.purchaseText), form.displayUnit)
    val sell = Currency.fromDisplay(Numbers.parseDecimal(form.sellText), form.displayUnit)
    // USD peg (dev.6): a non-blank dollar field pegs the product — the SYP
    // sell field then displays the LIVE computed equivalent (resolved via
    // the one helper) and is driven by the peg, and [storedSell] — the
    // value saved as the SYP price/fallback — is that same equivalent.
    val pegUsd = form.usdSellText.takeIf { it.isNotBlank() }
        ?.let { Numbers.parseDecimal(it) }
    val effectiveSell = Currency.effectiveSellPrice(sell, pegUsd, rateQuote?.sellOld)
    val storedSell = if (pegUsd != null) effectiveSell else sell
    // Buy peg (DB v10): the exact mirror on the cost side — while pegged,
    // the SYP purchase field displays the LIVE equivalent at the quote's
    // BUY rate and [storedPurchase] (the saved SYP cost/fallback) is that
    // same equivalent; unpegged, it is the typed manual purchase price.
    val pegBuyUsd = form.usdBuyText.takeIf { it.isNotBlank() }
        ?.let { Numbers.parseDecimal(it) }
    val effectivePurchase = Currency.effectivePurchasePrice(purchase, pegBuyUsd, rateQuote?.buyOld)
    val storedPurchase = if (pegBuyUsd != null) effectivePurchase else purchase
    val showPriceWarning = (pegUsd != null || form.sellText.isNotBlank()) &&
        (pegBuyUsd != null || form.purchaseText.isNotBlank()) && effectiveSell <= storedPurchase

    Column(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDone) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
            }
            Text(
                if (isEdit) "تعديل منتج" else "منتج جديد",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }

        // Photo picker — preview shows the stored 3:4 frame (auto-cropped on intake).
        EditSection("الصورة") {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ProductImage(
                    path = form.imagePath,
                    modifier = Modifier
                        .fillMaxWidth(0.62f)
                        .aspectRatio(3f / 4f)
                        .clip(RoundedCornerShape(20.dp)),
                    placeholderIcon = Icons.Filled.Image
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    EditTonalButton(onClick = {
                        val (file, uri) = container.imageStore.newCameraTarget()
                        pendingCapture = file
                        pendingCaptureUri = uri
                        if (ContextCompat.checkSelfPermission(
                                context, Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                        ) {
                            runCatching { cameraLauncher.launch(uri) }
                                .onFailure {
                                    Toast.makeText(context, "تعذّر فتح الكاميرا", Toast.LENGTH_SHORT).show()
                                }
                        } else {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    }) {
                        Icon(Icons.Filled.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.padding(horizontal = 4.dp))
                        Text("التقاط صورة")
                    }
                    EditTonalButton(onClick = { galleryLauncher.launch("image/*") }) {
                        Icon(Icons.Filled.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.padding(horizontal = 4.dp))
                        Text("من المعرض")
                    }
                    if (form.imagePath != null) {
                        EditTonalButton(onClick = { form.imagePath = null }) { Text("إزالة") }
                    }
                }
            }
        }

        EditSection("بيانات أساسية") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                EditField(
                    value = form.name,
                    onValueChange = { form.name = it; error = null },
                    label = "اسم المنتج"
                )

        // Barcode: typed (keyboards/HID scanners) or scanned with the camera.
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EditField(
                value = form.barcode,
                onValueChange = { form.barcode = it; error = null },
                label = "الباركود (اختياري)",
                modifier = Modifier.weight(1f)
            )
            EditTonalButton(onClick = { showBarcodeScanner = true }) {
                Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.padding(horizontal = 4.dp))
                Text("مسح")
            }
        }
        barcodeOwnerName?.let { ownerName ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.WarningAmber, contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.padding(horizontal = 4.dp))
                Text(
                    "هذا الباركود مسجّل للمنتج «$ownerName»",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        // Category selector (v1.6) — «بدون فئة» is the default (null).
        ExposedDropdownMenuBox(
            expanded = categoryMenuOpen,
            onExpandedChange = { categoryMenuOpen = it },
            modifier = Modifier.fillMaxWidth()
        ) {
            EditField(
                value = categories.firstOrNull { it.id == form.categoryId }?.name ?: "بدون فئة",
                onValueChange = {},
                readOnly = true,
                label = "الفئة (اختياري)",
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryMenuOpen) },
                modifier = Modifier
                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth()
            )
            ExposedDropdownMenu(expanded = categoryMenuOpen, onDismissRequest = { categoryMenuOpen = false }) {
                DropdownMenuItem(
                    text = { Text("بدون فئة") },
                    onClick = { form.categoryId = null; categoryMenuOpen = false }
                )
                categories.forEach { category ->
                    DropdownMenuItem(
                        text = { Text(category.name) },
                        onClick = { form.categoryId = category.id; categoryMenuOpen = false }
                    )
                }
            }
        }
            }
        }

        EditSection("المخزون") {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (form.variants.isEmpty()) {
                EditField(
                    value = form.quantityText,
                    onValueChange = { form.quantityText = Numbers.sanitizeDecimal(it); error = null },
                    label = if (isEdit) "الكمية الحالية" else "الكمية الابتدائية",
                    keyboardType = KeyboardType.Decimal,
                    modifier = Modifier.weight(1f)
                )
            } else {
                // With variants, stock lives on the variant rows — the
                // product-level quantity field is replaced by this note.
                Column(Modifier.weight(1f)) {
                    Text(
                        "المخزون يُدار من المتغيرات",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "المجموع الحالي: ${Numbers.qty(form.variants.sumOf { Numbers.parseDecimal(it.qtyText) })} ${form.unit}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            // Unit dropdown
            ExposedDropdownMenuBox(
                expanded = unitMenuOpen,
                onExpandedChange = { unitMenuOpen = it },
                modifier = Modifier.weight(1f)
            ) {
                EditField(
                    value = form.unit,
                    onValueChange = {},
                    readOnly = true,
                    label = "وحدة البيع",
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = unitMenuOpen) },
                    modifier = Modifier
                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(expanded = unitMenuOpen, onDismissRequest = { unitMenuOpen = false }) {
                    Units.ALL.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option) },
                            onClick = { form.unit = option; unitMenuOpen = false }
                        )
                    }
                }
            }
        }
        }

        EditSection("التسعير") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            EditField(
                // While buy-pegged, this field is display-only: it shows
                // the live equivalent of the dollar cost and ignores input.
                value = if (pegBuyUsd != null) Numbers.editable(Currency.toDisplay(effectivePurchase, form.displayUnit)) else form.purchaseText,
                onValueChange = {
                    if (pegBuyUsd == null) {
                        form.purchaseText = Numbers.sanitizeDecimal(it); error = null
                    }
                },
                label = "سعر الشراء (${Currency.displayUnitLabel(form.displayUnit)})",
                keyboardType = KeyboardType.Decimal,
                modifier = Modifier.weight(1f)
            )
            EditField(
                // While pegged, this field is display-only: it shows the
                // live equivalent of the dollar price and ignores input.
                value = if (pegUsd != null) Numbers.editable(Currency.toDisplay(effectiveSell, form.displayUnit)) else form.sellText,
                onValueChange = {
                    if (pegUsd == null) {
                        form.sellText = Numbers.sanitizeDecimal(it); error = null
                    }
                },
                label = "سعر البيع (${Currency.displayUnitLabel(form.displayUnit)})",
                keyboardType = KeyboardType.Decimal,
                modifier = Modifier.weight(1f)
            )
        }
        if (usdEnabled) {
            EditField(
                value = form.usdSellText,
                onValueChange = { form.usdSellText = Numbers.sanitizeDecimal(it); error = null },
                label = "السعر بالدولار $",
                keyboardType = KeyboardType.Decimal,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (usdEnabled) {
            EditField(
                value = form.usdBuyText,
                onValueChange = { form.usdBuyText = Numbers.sanitizeDecimal(it); error = null },
                label = "سعر الشراء بالدولار",
                keyboardType = KeyboardType.Decimal,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (showPriceWarning) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.WarningAmber, contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.padding(horizontal = 4.dp))
                Text(
                    "سعر البيع لا يتجاوز سعر الشراء",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
            }
        }

        // Variants section (v1.6): one level, owner-named (أحمر — L …). Each
        // variant carries its own stock, optional price overrides and barcode.
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EditSectionTitle("المتغيرات (اختياري)")
                Spacer(Modifier.weight(1f))
                EditTonalButton(onClick = { form.variants.add(VariantDraft()); error = null }) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.padding(horizontal = 4.dp))
                    Text("إضافة متغير")
                }
            }
            form.variants.forEach { draft ->
                WarmCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            EditField(
                                value = draft.name,
                                onValueChange = { draft.name = it; error = null },
                                label = "اسم المتغير (مثال: أحمر — L)",
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { deletingDraft = draft }) {
                                Icon(
                                    Icons.Filled.Delete, contentDescription = "حذف المتغير",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            EditField(
                                value = draft.sellText,
                                onValueChange = { draft.sellText = Numbers.sanitizeDecimal(it) },
                                label = "سعر البيع (${Currency.displayUnitLabel(form.displayUnit)}، اختياري)",
                                keyboardType = KeyboardType.Decimal,
                                modifier = Modifier.weight(1f)
                            )
                            EditField(
                                value = draft.purchaseText,
                                onValueChange = { draft.purchaseText = Numbers.sanitizeDecimal(it) },
                                label = "سعر الشراء (${Currency.displayUnitLabel(form.displayUnit)}، اختياري)",
                                keyboardType = KeyboardType.Decimal,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (usdEnabled) {
                            EditField(
                                value = draft.usdSellText,
                                onValueChange = { draft.usdSellText = Numbers.sanitizeDecimal(it) },
                                label = "السعر بالدولار (اختياري)",
                                keyboardType = KeyboardType.Decimal,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (usdEnabled) {
                            EditField(
                                value = draft.usdBuyText,
                                onValueChange = { draft.usdBuyText = Numbers.sanitizeDecimal(it) },
                                label = "سعر الشراء بالدولار (اختياري)",
                                keyboardType = KeyboardType.Decimal,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            EditField(
                                value = draft.barcode,
                                onValueChange = { draft.barcode = it },
                                label = "باركود المتغير (اختياري)",
                                modifier = Modifier.weight(1f)
                            )
                            EditTonalButton(onClick = { scanTarget = draft }) {
                                Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.padding(horizontal = 4.dp))
                                Text("مسح")
                            }
                        }
                        // Soft duplicate-barcode warning for this variant —
                        // the exact mirror of the product-level check above:
                        // products AND variants are consulted; the draft's
                        // own saved row and the product barcode field being
                        // edited in this same form never warn.
                        LaunchedEffect(draft.barcode, form.barcode) {
                            val code = draft.barcode.trim()
                            if (code.isBlank() || code == form.barcode.trim()) {
                                draft.barcodeOwnerName = null
                                return@LaunchedEffect
                            }
                            delay(400)
                            val owner = runCatching {
                                val productOwner = viewModel.productByBarcode(code)
                                if (productOwner != null && productOwner.id != (productId ?: -1L)) {
                                    productOwner.name
                                } else {
                                    viewModel.variantByBarcode(code)
                                        ?.takeIf { it.id != draft.id }
                                        ?.let { variant ->
                                            viewModel.productName(variant.productId) ?: variant.name
                                        }
                                }
                            }.getOrNull()
                            draft.barcodeOwnerName = owner
                        }
                        draft.barcodeOwnerName?.let { ownerName ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.WarningAmber, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Spacer(Modifier.padding(horizontal = 4.dp))
                                Text(
                                    "هذا الباركود مسجّل للمنتج «$ownerName»",
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                        EditField(
                            value = draft.qtyText,
                            onValueChange = { draft.qtyText = Numbers.sanitizeDecimal(it) },
                            label = "كمية هذا المتغير",
                            keyboardType = KeyboardType.Decimal,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        }
        // Sticky bottom zone (v4): the validation error line sits ABOVE
        // the attached deep-earth bar — always visible, never covered by
        // the bar (the dev.7 flag) — then the bar itself: delete (edit
        // mode) + the one amber save action.
        error?.let {
            Text(
                it,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = 28.dp, end = 28.dp, top = 10.dp)
            )
        }
        ArtisanBottomBar(Modifier.fillMaxWidth()) {
                if (isEdit) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.error)
                            .clickable { showDeleteConfirm = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Delete, contentDescription = "حذف المنتج",
                            tint = MaterialTheme.colorScheme.onError,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.size(12.dp))
                }
                PrimaryButton(
                    text = if (isEdit) "حفظ التعديلات" else "حفظ المنتج",
                    icon = Icons.Filled.Save,
                    onClick = {
                        val hasVariants = form.variants.isNotEmpty()
                        val qty = Numbers.parseDecimal(form.quantityText)
                        when {
                            form.name.isBlank() -> error = "اسم المنتج مطلوب"
                            !hasVariants && form.quantityText.isBlank() -> error = "أدخل الكمية"
                            // A pegged product needs no typed SYP sell price — the
                            // dollar field drives it (storedSell above). The buy
                            // peg mirrors it: no typed SYP purchase price needed.
                            (pegBuyUsd == null && form.purchaseText.isBlank()) ||
                                (pegUsd == null && form.sellText.isBlank()) ->
                                error = "أدخل سعر الشراء وسعر البيع"
                            // dev.7 audit: peg set + NO rate quote + blank SYP text
                            // would store sellPrice 0 (the peg cannot resolve and
                            // there is no fallback) — the product would sell for
                            // free. Block it: type the lira price as the fallback,
                            // or fetch the rate first.
                            pegUsd != null && rateQuote == null && form.sellText.isBlank() ->
                                error = "أدخل سعر الليرة أو اجلب سعر الصرف"
                            // DB v10 mirror on the cost side: buy peg + NO rate
                            // quote + blank SYP text would store purchasePrice 0
                            // (a zero-cost product, pure phantom profit). Blocked
                            // the same way, with the same message.
                            pegBuyUsd != null && rateQuote == null && form.purchaseText.isBlank() ->
                                error = "أدخل سعر الليرة أو اجلب سعر الصرف"
                            storedPurchase < 0 || storedSell < 0 || (!hasVariants && qty < 0) -> error = "لا يمكن إدخال قيم سالبة"
                            form.variants.any { it.name.isBlank() } -> error = "أدخل اسم كل متغير أو احذفه"
                            else -> scope.launch {
                                val variantEntities = form.variants.map { it.toEntity(productId ?: 0L, form.displayUnit) }
                                if (isEdit) {
                                    val base = form.existing ?: return@launch
                                    viewModel.saveExisting(
                                        base.copy(
                                            name = form.name.trim(), unit = form.unit,
                                            purchasePrice = storedPurchase, sellPrice = storedSell,
                                            imagePath = form.imagePath,
                                            barcode = form.barcode.trim().ifBlank { null },
                                            categoryId = form.categoryId,
                                            usdSellPrice = pegUsd,
                                            usdBuyPrice = pegBuyUsd
                                        ),
                                        if (hasVariants) null else qty,
                                        variantEntities
                                    )
                                } else {
                                    viewModel.saveNew(
                                        ProductEntity(
                                            name = form.name.trim(), unit = form.unit,
                                            purchasePrice = storedPurchase, sellPrice = storedSell,
                                            imagePath = form.imagePath,
                                            barcode = form.barcode.trim().ifBlank { null },
                                            categoryId = form.categoryId,
                                            usdSellPrice = pegUsd,
                                            usdBuyPrice = pegBuyUsd
                                        ),
                                        if (hasVariants) 0.0 else qty,
                                        variantEntities
                                    )
                                }
                                onDone()
                            }
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
        }
    }

    if (showBarcodeScanner) {
        BarcodeScannerDialog(
            continuous = false,
            onCode = { code -> form.barcode = code },
            onDismiss = { showBarcodeScanner = false }
        )
    }

    // Single-shot scan into one variant draft's barcode field (v1.6).
    scanTarget?.let { draft ->
        BarcodeScannerDialog(
            continuous = false,
            onCode = { code -> draft.barcode = code },
            onDismiss = { scanTarget = null }
        )
    }

    deletingDraft?.let { draft ->
        AlertDialog(
            onDismissRequest = { deletingDraft = null },
            title = { Text("حذف المتغير") },
            text = {
                Text(
                    "سيُحذف المتغير «${draft.name.ifBlank { "بدون اسم" }}» ومخزونه " +
                        "(${Numbers.qty(Numbers.parseDecimal(draft.qtyText))}) نهائيًا عند حفظ المنتج. " +
                        "فواتير البيع السابقة تبقى كما هي."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    form.variants.remove(draft)
                    deletingDraft = null
                }) { Text("حذف", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deletingDraft = null }) { Text("إلغاء") }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("حذف المنتج") },
            text = { Text("سيتم حذف «${form.name}» وسجل مخزونه. فواتير البيع السابقة تبقى محفوظة كما هي. متأكد؟") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    container.soundManager.play(com.louay.storepos.util.SoundEvent.DELETE)
                    scope.launch {
                        form.existing?.let { viewModel.delete(it) }
                        onDone()
                    }
                }) { Text("حذف", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("إلغاء") }
            }
        )
    }
}

// ---------------------------------------------------------------------------
// v4 screen-local primitives («Warm Artisan»): grouped WarmCard sections
// under the shared SectionHeader, the F form field (label above, filled
// sand, 20dp radius — spec §6 form, kept local because the dropdown
// anchors need readOnly/trailingIcon), and the sand pill button for
// secondary form actions.
// ---------------------------------------------------------------------------

/** Small section caption: Baloo SemiBold (labels only, no descriptions). */
@Composable
private fun EditSectionTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleMedium.copy(fontFamily = BalooFamily),
        fontWeight = FontWeight.SemiBold
    )
}

/** A titled form group: shared SectionHeader + WarmCard with 18dp inner padding. */
@Composable
private fun EditSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(title)
        WarmCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(18.dp),
            content = content
        )
    }
}

/**
 * Form field, v4 form (spec §6): the label sits ABOVE the field in Baloo
 * SemiBold brown; the field is filled sand (surfaceContainer) at 20dp
 * radius with NO outline. Same call shape as the v3 local field.
 */
@Composable
private fun EditField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    readOnly: Boolean = false,
    trailingIcon: @Composable (() -> Unit)? = null
) {
    Column(modifier = modifier) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge.copy(fontFamily = BalooFamily),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        TextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            readOnly = readOnly,
            trailingIcon = trailingIcon,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            shape = RoundedCornerShape(20.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                errorIndicatorColor = Color.Transparent,
                errorContainerColor = MaterialTheme.colorScheme.surfaceContainer
            )
        )
    }
}

/** Sand pill button for secondary form actions (photo, scan, add). */
@Composable
private fun EditTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        modifier = modifier.height(48.dp).animatedPress(interaction, pressedScale = 0.96f),
        interactionSource = interaction,
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
        content = { content() }
    )
}
