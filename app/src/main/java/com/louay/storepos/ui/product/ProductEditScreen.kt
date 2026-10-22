package com.louay.storepos.ui.product

import android.net.Uri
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import com.louay.storepos.AppContainer
import com.louay.storepos.data.local.ProductEntity
import com.louay.storepos.data.local.Units
import com.louay.storepos.data.repo.StoreRepository
import com.louay.storepos.ui.components.BarcodeScannerDialog
import com.louay.storepos.ui.components.GradientButton
import com.louay.storepos.ui.components.PremiumTextField
import com.louay.storepos.ui.components.ProductImage
import com.louay.storepos.util.ImageStore
import com.louay.storepos.util.Numbers
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    var imagePath by mutableStateOf<String?>(null)
}

class ProductEditViewModel(
    private val storeRepository: StoreRepository,
    private val imageStore: ImageStore
) : ViewModel() {

    val form = ProductFormState()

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
                form.imagePath = product.imagePath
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

    suspend fun saveNew(product: ProductEntity, quantity: Double): Long =
        storeRepository.addProduct(product, quantity)

    suspend fun saveExisting(product: ProductEntity, quantity: Double) =
        storeRepository.updateProduct(product, quantity)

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
    var barcodeOwnerName by remember { mutableStateOf<String?>(null) }
    var showBarcodeScanner by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var unitMenuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(productId) { viewModel.init(productId) }

    // Camera: system app writes into our FileProvider file; we then adopt it into products/.
    var pendingCapture by remember { mutableStateOf<File?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val capture = pendingCapture
        if (success && capture != null) {
            container.imageStore.adoptCameraCapture(capture)?.let { form.imagePath = it }
        }
        pendingCapture = null
    }
    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            container.imageStore.importFromGallery(uri)?.let { form.imagePath = it }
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
    val showPriceWarning = form.sellText.isNotBlank() && form.purchaseText.isNotBlank() && sell <= purchase

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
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

        // Photo picker
        ProductImage(
            path = form.imagePath,
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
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

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PremiumTextField(
                value = form.quantityText,
                onValueChange = { form.quantityText = Numbers.sanitizeDecimal(it); error = null },
                label = if (isEdit) "الكمية الحالية" else "الكمية الابتدائية",
                keyboardType = KeyboardType.Decimal,
                modifier = Modifier.weight(1f)
            )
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

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PremiumTextField(
                value = form.purchaseText,
                onValueChange = { form.purchaseText = Numbers.sanitizeDecimal(it); error = null },
                label = "سعر الشراء (ل.س)",
                keyboardType = KeyboardType.Decimal,
                modifier = Modifier.weight(1f)
            )
            PremiumTextField(
                value = form.sellText,
                onValueChange = { form.sellText = Numbers.sanitizeDecimal(it); error = null },
                label = "سعر البيع (ل.س)",
                keyboardType = KeyboardType.Decimal,
                modifier = Modifier.weight(1f)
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

        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }

        GradientButton(
            text = if (isEdit) "حفظ التعديلات" else "حفظ المنتج",
            icon = Icons.Filled.Save,
            onClick = {
                val qty = Numbers.parseDecimal(form.quantityText)
                when {
                    form.name.isBlank() -> error = "اسم المنتج مطلوب"
                    form.quantityText.isBlank() -> error = "أدخل الكمية"
                    form.purchaseText.isBlank() || form.sellText.isBlank() -> error = "أدخل سعر الشراء وسعر البيع"
                    purchase < 0 || sell < 0 || qty < 0 -> error = "لا يمكن إدخال قيم سالبة"
                    else -> scope.launch {
                        if (isEdit) {
                            val base = form.existing ?: return@launch
                            viewModel.saveExisting(
                                base.copy(
                                    name = form.name.trim(), unit = form.unit,
                                    purchasePrice = purchase, sellPrice = sell, imagePath = form.imagePath,
                                    barcode = form.barcode.trim().ifBlank { null }
                                ),
                                qty
                            )
                        } else {
                            viewModel.saveNew(
                                ProductEntity(
                                    name = form.name.trim(), unit = form.unit,
                                    purchasePrice = purchase, sellPrice = sell, imagePath = form.imagePath,
                                    barcode = form.barcode.trim().ifBlank { null }
                                ),
                                qty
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
        Spacer(Modifier.height(24.dp))
    }

    if (showBarcodeScanner) {
        BarcodeScannerDialog(
            continuous = false,
            onCode = { code -> form.barcode = code },
            onDismiss = { showBarcodeScanner = false }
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
