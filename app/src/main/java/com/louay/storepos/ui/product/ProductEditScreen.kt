package com.louay.storepos.ui.product

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.louay.storepos.ui.components.BarcodeScannerDialog
import com.louay.storepos.ui.components.GradientButton
import com.louay.storepos.ui.components.PremiumCard
import com.louay.storepos.ui.components.PremiumTextField
import com.louay.storepos.ui.components.SectionHeader
import com.louay.storepos.ui.components.Spacing
import com.louay.storepos.ui.components.ProductImage
import com.louay.storepos.util.Currency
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
    usdSellText: String = ""
) {
    var name by mutableStateOf(name)
    var sellText by mutableStateOf(sellText)
    var purchaseText by mutableStateOf(purchaseText)
    var barcode by mutableStateOf(barcode)
    var qtyText by mutableStateOf(qtyText)
    /** USD peg text (dev.6); blank = this variant is not pegged. */
    var usdSellText by mutableStateOf(usdSellText)

    fun toEntity(productId: Long): ProductVariantEntity = ProductVariantEntity(
        id = id,
        productId = productId,
        name = name.trim(),
        sellPrice = sellText.takeIf { it.isNotBlank() }?.let { Numbers.parseDecimal(it) },
        purchasePrice = purchaseText.takeIf { it.isNotBlank() }?.let { Numbers.parseDecimal(it) },
        barcode = barcode.trim().ifBlank { null },
        quantity = Numbers.parseDecimal(qtyText),
        createdAt = createdAt,
        usdSellPrice = usdSellText.takeIf { it.isNotBlank() }?.let { Numbers.parseDecimal(it) }
    )

    companion object {
        fun fromEntity(variant: ProductVariantEntity): VariantDraft = VariantDraft(
            id = variant.id,
            createdAt = variant.createdAt,
            name = variant.name,
            sellText = variant.sellPrice?.let { Numbers.editable(it) } ?: "",
            purchaseText = variant.purchasePrice?.let { Numbers.editable(it) } ?: "",
            barcode = variant.barcode ?: "",
            qtyText = Numbers.editable(variant.quantity),
            usdSellText = variant.usdSellPrice?.let { Numbers.editable(it) } ?: ""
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
    var existing by mutableStateOf<ProductEntity?>(null)
    var name by mutableStateOf("")
    var barcode by mutableStateOf("")
    var unit by mutableStateOf(Units.PIECE)
    var quantityText by mutableStateOf("")
    var purchaseText by mutableStateOf("")
    var sellText by mutableStateOf("")
    /** USD peg text (dev.6); while non-blank the product's price follows the dollar. */
    var usdSellText by mutableStateOf("")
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
    fun init(productId: Long?) {
        if (initialized && initializedFor == productId) return
        initialized = true
        initializedFor = productId
        if (productId == null) return
        viewModelScope.launch {
            load(productId)?.let { (product, stock) ->
                form.existing = product
                form.name = product.name
                form.barcode = product.barcode ?: ""
                form.unit = product.unit
                form.quantityText = Numbers.editable(stock)
                form.purchaseText = Numbers.editable(product.purchasePrice)
                form.sellText = Numbers.editable(product.sellPrice)
                form.usdSellText = product.usdSellPrice?.let { Numbers.editable(it) } ?: ""
                form.imagePath = product.imagePath
                form.categoryId = product.categoryId
                // Variant drafts seeded once, like every other field (v1.6).
                form.variants.addAll(
                    storeRepository.variantsOf(productId).map { VariantDraft.fromEntity(it) }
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
    var barcodeOwnerName by remember { mutableStateOf<String?>(null) }
    var showBarcodeScanner by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var unitMenuOpen by remember { mutableStateOf(false) }
    var categoryMenuOpen by remember { mutableStateOf(false) }
    var scanTarget by remember { mutableStateOf<VariantDraft?>(null) }
    var deletingDraft by remember { mutableStateOf<VariantDraft?>(null) }

    LaunchedEffect(productId) { viewModel.init(productId) }

    // Camera/gallery (v1.8): NO crop-confirmation step — the owner picks or
    // shoots, and the app finishes the job itself: EXIF-normalized decode →
    // AUTOMATIC center-crop to 3:4 → the saveCropped compression pipeline →
    // the path lands straight on the form. One tap, done. Camera and gallery
    // take the identical path (ImageStore.import*AutoCrop, which internally
    // falls back to the legacy adopt/import if decoding ever fails).
    var pendingCapture by remember { mutableStateOf<File?>(null) }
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

    val purchase = Numbers.parseDecimal(form.purchaseText)
    val sell = Numbers.parseDecimal(form.sellText)
    // USD peg (dev.6): a non-blank dollar field pegs the product — the SYP
    // sell field then displays the LIVE computed equivalent (resolved via
    // the one helper) and is driven by the peg, and [storedSell] — the
    // value saved as the SYP price/fallback — is that same equivalent.
    val pegUsd = form.usdSellText.takeIf { it.isNotBlank() }
        ?.let { Numbers.parseDecimal(it) }
    val effectiveSell = Currency.effectiveSellPrice(sell, pegUsd, rateQuote?.sellOld)
    val storedSell = if (pegUsd != null) effectiveSell else sell
    val showPriceWarning = (pegUsd != null || form.sellText.isNotBlank()) &&
        form.purchaseText.isNotBlank() && effectiveSell <= purchase

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDone) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
            }
            Text(
                if (isEdit) "تعديل منتج" else "إضافة منتج جديد",
                style = MaterialTheme.typography.titleLarge
            )
        }

        // Photo picker — preview shows the stored 3:4 frame (auto-cropped on intake).
        SectionHeader("الصورة")
        PremiumCard(Modifier.fillMaxWidth()) {
            Column(
                Modifier.padding(Spacing.md),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                ProductImage(
                    path = form.imagePath,
                    modifier = Modifier
                        .fillMaxWidth(0.62f)
                        .aspectRatio(3f / 4f)
                        .clip(RoundedCornerShape(18.dp)),
                    placeholderIcon = Icons.Filled.Image
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TextButton(onClick = {
                        val (file, uri) = container.imageStore.newCameraTarget()
                        pendingCapture = file
                        cameraLauncher.launch(uri)
                    }) {
                        Icon(Icons.Filled.PhotoCamera, contentDescription = null)
                        Spacer(Modifier.padding(horizontal = 4.dp))
                        Text("التقاط صورة")
                    }
                    TextButton(onClick = { galleryLauncher.launch("image/*") }) {
                        Icon(Icons.Filled.AddAPhoto, contentDescription = null)
                        Spacer(Modifier.padding(horizontal = 4.dp))
                        Text("من المعرض")
                    }
                    if (form.imagePath != null) {
                        TextButton(onClick = { form.imagePath = null }) { Text("إزالة الصورة") }
                    }
                }
            }
        }

        SectionHeader("بيانات أساسية")
        PremiumCard(Modifier.fillMaxWidth()) {
            Column(
                Modifier.padding(Spacing.md),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PremiumTextField(
                    value = form.name,
                    onValueChange = { form.name = it; error = null },
                    label = "اسم المنتج"
                )

        // Barcode: typed (keyboards/HID scanners) or scanned with the camera.
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PremiumTextField(
                value = form.barcode,
                onValueChange = { form.barcode = it; error = null },
                label = "الباركود (اختياري)",
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { showBarcodeScanner = true }) {
                Icon(Icons.Filled.QrCodeScanner, contentDescription = null)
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
                    "تنبيه: هذا الباركود مسجّل للمنتج «$ownerName». يمكنك الحفظ، لكن المسح عند البيع سيجد المنتج الأول المسجّل بهذا الرمز.",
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
            OutlinedTextField(
                value = categories.firstOrNull { it.id == form.categoryId }?.name ?: "بدون فئة",
                onValueChange = {},
                readOnly = true,
                label = { Text("الفئة (اختياري)") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryMenuOpen) },
                shape = RoundedCornerShape(14.dp),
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

        SectionHeader("المخزون")
        PremiumCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(Spacing.md)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (form.variants.isEmpty()) {
                PremiumTextField(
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
                OutlinedTextField(
                    value = form.unit,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("وحدة البيع") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = unitMenuOpen) },
                    shape = RoundedCornerShape(14.dp),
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
        }

        SectionHeader("التسعير")
        PremiumCard(Modifier.fillMaxWidth()) {
            Column(
                Modifier.padding(Spacing.md),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PremiumTextField(
                value = form.purchaseText,
                onValueChange = { form.purchaseText = Numbers.sanitizeDecimal(it); error = null },
                label = "سعر الشراء (ل.س)",
                keyboardType = KeyboardType.Decimal,
                modifier = Modifier.weight(1f)
            )
            PremiumTextField(
                // While pegged, this field is display-only: it shows the
                // live equivalent of the dollar price and ignores input.
                value = if (pegUsd != null) Numbers.editable(effectiveSell) else form.sellText,
                onValueChange = {
                    if (pegUsd == null) {
                        form.sellText = Numbers.sanitizeDecimal(it); error = null
                    }
                },
                label = "سعر البيع (ل.س)",
                keyboardType = KeyboardType.Decimal,
                modifier = Modifier.weight(1f)
            )
        }
        if (usdEnabled) {
            PremiumTextField(
                value = form.usdSellText,
                onValueChange = { form.usdSellText = Numbers.sanitizeDecimal(it); error = null },
                label = "السعر بالدولار $",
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
                    "تنبيه: سعر البيع أقل من سعر الشراء أو يساويه — ستبيع بخسارة.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
            }
        }

        // Variants section (v1.6): one level, owner-named (أحمر — L …). Each
        // variant carries its own stock, optional price overrides and barcode.
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionHeader("المتغيرات (اختياري)")
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { form.variants.add(VariantDraft()); error = null }) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.padding(horizontal = 4.dp))
                    Text("إضافة متغير")
                }
            }
            form.variants.forEach { draft ->
                PremiumCard(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PremiumTextField(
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
                            PremiumTextField(
                                value = draft.sellText,
                                onValueChange = { draft.sellText = Numbers.sanitizeDecimal(it) },
                                label = "سعر البيع (اختياري)",
                                keyboardType = KeyboardType.Decimal,
                                modifier = Modifier.weight(1f)
                            )
                            PremiumTextField(
                                value = draft.purchaseText,
                                onValueChange = { draft.purchaseText = Numbers.sanitizeDecimal(it) },
                                label = "سعر الشراء (اختياري)",
                                keyboardType = KeyboardType.Decimal,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (usdEnabled) {
                            PremiumTextField(
                                value = draft.usdSellText,
                                onValueChange = { draft.usdSellText = Numbers.sanitizeDecimal(it) },
                                label = "السعر بالدولار (اختياري)",
                                keyboardType = KeyboardType.Decimal,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PremiumTextField(
                                value = draft.barcode,
                                onValueChange = { draft.barcode = it },
                                label = "باركود المتغير (اختياري)",
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { scanTarget = draft }) {
                                Icon(Icons.Filled.QrCodeScanner, contentDescription = null)
                                Spacer(Modifier.padding(horizontal = 4.dp))
                                Text("مسح")
                            }
                        }
                        PremiumTextField(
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

        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }

        GradientButton(
            text = if (isEdit) "حفظ التعديلات" else "حفظ المنتج",
            icon = Icons.Filled.Save,
            onClick = {
                val hasVariants = form.variants.isNotEmpty()
                val qty = Numbers.parseDecimal(form.quantityText)
                when {
                    form.name.isBlank() -> error = "اسم المنتج مطلوب"
                    !hasVariants && form.quantityText.isBlank() -> error = "أدخل الكمية"
                    // A pegged product needs no typed SYP sell price — the
                    // dollar field drives it (storedSell above).
                    form.purchaseText.isBlank() || (pegUsd == null && form.sellText.isBlank()) ->
                        error = "أدخل سعر الشراء وسعر البيع"
                    purchase < 0 || storedSell < 0 || (!hasVariants && qty < 0) -> error = "لا يمكن إدخال قيم سالبة"
                    form.variants.any { it.name.isBlank() } -> error = "أدخل اسم كل متغير أو احذفه"
                    else -> scope.launch {
                        val variantEntities = form.variants.map { it.toEntity(productId ?: 0L) }
                        if (isEdit) {
                            val base = form.existing ?: return@launch
                            viewModel.saveExisting(
                                base.copy(
                                    name = form.name.trim(), unit = form.unit,
                                    purchasePrice = purchase, sellPrice = storedSell,
                                    imagePath = form.imagePath,
                                    barcode = form.barcode.trim().ifBlank { null },
                                    categoryId = form.categoryId,
                                    usdSellPrice = pegUsd
                                ),
                                if (hasVariants) null else qty,
                                variantEntities
                            )
                        } else {
                            viewModel.saveNew(
                                ProductEntity(
                                    name = form.name.trim(), unit = form.unit,
                                    purchasePrice = purchase, sellPrice = storedSell,
                                    imagePath = form.imagePath,
                                    barcode = form.barcode.trim().ifBlank { null },
                                    categoryId = form.categoryId,
                                    usdSellPrice = pegUsd
                                ),
                                if (hasVariants) 0.0 else qty,
                                variantEntities
                            )
                        }
                        onDone()
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        if (isEdit) {
            TextButton(
                onClick = { showDeleteConfirm = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.padding(horizontal = 4.dp))
                Text("حذف المنتج نهائيًا", color = MaterialTheme.colorScheme.error)
            }
        }
        Spacer(Modifier.height(Spacing.lg))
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
