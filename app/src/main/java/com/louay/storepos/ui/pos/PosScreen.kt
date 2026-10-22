package com.louay.storepos.ui.pos

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import android.media.AudioManager
import android.media.ToneGenerator
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.louay.storepos.AppContainer
import com.louay.storepos.data.local.CustomerEntity
import com.louay.storepos.data.local.PaymentModes
import com.louay.storepos.data.local.ProductWithStock
import com.louay.storepos.data.local.Units
import com.louay.storepos.data.repo.CartLine
import com.louay.storepos.data.repo.InsufficientStockException
import com.louay.storepos.data.repo.SalesRepository
import com.louay.storepos.data.repo.StoreRepository
import com.louay.storepos.ui.components.BarcodeScannerDialog
import com.louay.storepos.ui.components.CustomerFormDialog
import com.louay.storepos.ui.components.EmptyState
import com.louay.storepos.ui.components.GradientButton
import com.louay.storepos.ui.components.PremiumTextField
import com.louay.storepos.ui.components.ProductImage
import com.louay.storepos.ui.components.StockChip
import com.louay.storepos.ui.components.primaryGradient
import com.louay.storepos.util.CrashTrap
import com.louay.storepos.util.Numbers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PosViewModel(
    private val storeRepository: StoreRepository,
    private val salesRepository: SalesRepository
) : ViewModel() {

    // Upstreams hardened with the crash trap: a DAO throw emits the safe default and
    // records evidence instead of surfacing as an uncaught exception via stateIn.
    val products: StateFlow<List<ProductWithStock>> = storeRepository.observeProductsWithStock()
        .catch { e ->
            if (e is CancellationException) throw e
            CrashTrap.recordNonFatal(e, "pos_products")
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val customers: StateFlow<List<CustomerEntity>> = storeRepository.observeCustomers()
        .catch { e ->
            if (e is CancellationException) throw e
            CrashTrap.recordNonFatal(e, "pos_customers")
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val query = MutableStateFlow("")

    /** Live-filtered product grid (filtering lives here, not in composition). */
    val visibleProducts: StateFlow<List<ProductWithStock>> = combine(products, query) { all, q ->
        if (q.isBlank()) all
        else {
            val needle = q.trim()
            all.filter {
                it.name.contains(needle, ignoreCase = true) ||
                    (it.barcode != null && it.barcode == needle)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val cart = MutableStateFlow<List<CartLine>>(emptyList())

    val cartTotal: StateFlow<Double> = cart.map { lines -> lines.sumOf { it.lineTotal } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val cartItemCount: StateFlow<Int> = cart.map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    /** Stepper increment: whole units, half a kilo for weight-based products. */
    fun stepFor(unit: String): Double = if (unit == Units.KILO) 0.5 else 1.0

    fun quantityInCart(productId: Long): Double =
        cart.value.firstOrNull { it.productId == productId }?.quantity ?: 0.0

    /** Sets a line's quantity, clamped to live stock; zero removes the line. Merges by productId. */
    fun setQuantity(product: ProductWithStock, quantity: Double) {
        val clamped = quantity.coerceIn(0.0, product.quantity)
        val current = cart.value.toMutableList()
        val index = current.indexOfFirst { it.productId == product.id }
        if (clamped <= 0.0) {
            if (index >= 0) current.removeAt(index)
        } else if (index >= 0) {
            current[index] = current[index].copy(quantity = clamped)
        } else {
            current += CartLine(
                productId = product.id,
                productName = product.name,
                unit = product.unit,
                unitPrice = product.sellPrice,
                quantity = clamped
            )
        }
        cart.value = current
    }

    fun addOne(product: ProductWithStock) {
        setQuantity(product, quantityInCart(product.id) + stepFor(product.unit))
    }

    fun removeLine(productId: Long) {
        cart.value = cart.value.filterNot { it.productId == productId }
    }

    fun clearCart() {
        cart.value = emptyList()
    }

    /** Quick-add inside checkout: inserts the customer and hands it back for auto-selection. */
    fun addCustomer(name: String, phone: String, onCreated: (CustomerEntity) -> Unit) {
        viewModelScope.launch {
            val customer = CustomerEntity(name = name, phone = phone)
            val id = storeRepository.addCustomer(customer)
            onCreated(customer.copy(id = id))
        }
    }

    fun checkout(
        customer: CustomerEntity?,
        paymentMode: String,
        paidInput: Double,
        onResult: (Result<Long>) -> Unit
    ) {
        viewModelScope.launch {
            val result = runCatching {
                salesRepository.checkout(cart.value, customer, paymentMode, paidInput)
            }
            if (result.isSuccess) clearCart()
            onResult(result)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosScreen(
    container: AppContainer,
    onCheckoutDone: (Long) -> Unit
) {
    val viewModel: PosViewModel = viewModel(factory = viewModelFactory {
        initializer { PosViewModel(container.storeRepository, container.salesRepository) }
    })
    val allProducts by viewModel.products.collectAsStateWithLifecycle()
    val products by viewModel.visibleProducts.collectAsStateWithLifecycle()
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val cart by viewModel.cart.collectAsStateWithLifecycle()
    val total by viewModel.cartTotal.collectAsStateWithLifecycle()
    val itemCount by viewModel.cartItemCount.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    // Precomputed once per cart change — tiles must not scan the cart on every recomposition.
    val cartQtyById = remember(cart) { cart.associate { it.productId to it.quantity } }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var sheetOpen by remember { mutableStateOf(false) }
    var qtyEditProduct by remember { mutableStateOf<ProductWithStock?>(null) }

    // Continuous barcode scanning: decoded codes merge into the cart exactly like
    // tile taps (same step + stock cap), with a beep per accepted code.
    val context = LocalContext.current
    var showScanner by remember { mutableStateOf(false) }
    var scanFeedback by remember { mutableStateOf<String?>(null) }
    val toneGenerator = remember { ToneGenerator(AudioManager.STREAM_MUSIC, 90) }
    DisposableEffect(toneGenerator) { onDispose { toneGenerator.release() } }

    fun onScanned(code: String) {
        val product = allProducts.firstOrNull { it.barcode != null && it.barcode == code }
        if (product == null) {
            scanFeedback = "منتج غير معروف: $code"
            Toast.makeText(context, "منتج غير معروف", Toast.LENGTH_SHORT).show()
            return
        }
        val step = viewModel.stepFor(product.unit)
        val inCart = viewModel.quantityInCart(product.id)
        if (inCart + step <= product.quantity + 0.0001) {
            viewModel.addOne(product)
            toneGenerator.startTone(ToneGenerator.TONE_PROP_BEEP, 120)
            scanFeedback = "أُضيف: ${product.name} — بالسلة ${Numbers.qty(inCart + step)} ${product.unit}"
        } else {
            scanFeedback = "الكمية المتاحة من «${product.name}» لا تكفي"
        }
    }

    // Checkout state (hoisted so it survives the sheet opening/closing)
    var selectedCustomer by remember { mutableStateOf<CustomerEntity?>(null) }
    var paymentMode by remember { mutableStateOf(PaymentModes.FULL) }
    var paidText by remember { mutableStateOf("") }
    var checkoutError by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    // Walk-in rule: partial/credit need a registered customer.
    LaunchedEffect(selectedCustomer) {
        if (selectedCustomer == null && paymentMode != PaymentModes.FULL) {
            paymentMode = PaymentModes.FULL
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // Sticky live search + continuous-scan entry point. USB/Bluetooth HID
            // scanners type straight into this field (barcode matches exactly).
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { viewModel.query.value = it },
                    placeholder = { Text("ابحث عن منتج أو امسح باركود…") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = { scanFeedback = null; showScanner = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(56.dp)
                ) {
                    Icon(Icons.Filled.QrCodeScanner, contentDescription = null)
                    Spacer(Modifier.size(6.dp))
                    Text("مسح")
                }
            }

            when {
                allProducts.isEmpty() -> EmptyState(
                    icon = Icons.Filled.PointOfSale,
                    title = "لا منتجات بعد",
                    hint = "أضف منتجات من قسم المخزون لتبدأ البيع من هنا.",
                    modifier = Modifier.weight(1f)
                )
                products.isEmpty() -> EmptyState(
                    icon = Icons.Filled.SearchOff,
                    title = "لا نتائج مطابقة",
                    hint = "جرّب كلمة بحث مختلفة.",
                    modifier = Modifier.weight(1f)
                )
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 108.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(products, key = { it.id }, contentType = { "pos_tile" }) { product ->
                        val inCartQty = cartQtyById[product.id] ?: 0.0
                        PosTile(
                            product = product,
                            inCartQty = inCartQty,
                            onTap = {
                                val step = viewModel.stepFor(product.unit)
                                if (inCartQty + step <= product.quantity + 0.0001) {
                                    viewModel.addOne(product)
                                } else {
                                    scope.launch {
                                        snackbar.showSnackbar("الكمية المتاحة من «${product.name}» لا تكفي")
                                    }
                                }
                            },
                            onPlus = { viewModel.addOne(product) },
                            onMinus = {
                                viewModel.setQuantity(
                                    product,
                                    inCartQty - viewModel.stepFor(product.unit)
                                )
                            },
                            onQtyTap = { qtyEditProduct = product }
                        )
                    }
                }
            }

            // Persistent cart summary bar
            CartSummaryBar(
                itemCount = itemCount,
                total = total,
                enabled = cart.isNotEmpty(),
                onCheckout = { checkoutError = null; sheetOpen = true }
            )
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 92.dp))
    }

    // Precise quantity entry (e.g. 2.75 kg) — tap the quantity on a tile stepper.
    qtyEditProduct?.let { product ->
        var qtyText by remember(product.id) {
            mutableStateOf(Numbers.qty(viewModel.quantityInCart(product.id)))
        }
        var qtyError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { qtyEditProduct = null },
            title = { Text(product.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "المتاح في المخزون: ${Numbers.qty(product.quantity)} ${product.unit}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    PremiumTextField(
                        value = qtyText,
                        onValueChange = { qtyText = Numbers.sanitizeDecimal(it); qtyError = null },
                        label = "الكمية (${product.unit})",
                        keyboardType = KeyboardType.Decimal
                    )
                    qtyError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val qty = Numbers.parseDecimal(qtyText)
                    when {
                        qty < 0.0 -> qtyError = "كمية غير صحيحة"
                        qty > product.quantity + 0.0001 ->
                            qtyError = "لا يمكن بيع أكثر من المتوفر (${Numbers.qty(product.quantity)})"
                        else -> {
                            viewModel.setQuantity(product, qty)
                            qtyEditProduct = null
                        }
                    }
                }) { Text("حفظ") }
            },
            dismissButton = {
                TextButton(onClick = { qtyEditProduct = null }) { Text("إلغاء") }
            }
        )
    }

    if (showScanner) {
        BarcodeScannerDialog(
            continuous = true,
            feedback = scanFeedback,
            onCode = { code -> onScanned(code) },
            onDismiss = { showScanner = false; scanFeedback = null }
        )
    }

    if (sheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { sheetOpen = false },
            sheetState = sheetState
        ) {
            CheckoutSheetContent(
                cart = cart,
                total = total,
                customers = customers,
                selectedCustomer = selectedCustomer,
                onSelectCustomer = { selectedCustomer = it },
                paymentMode = paymentMode,
                onPaymentModeChange = { paymentMode = it },
                paidText = paidText,
                onPaidTextChange = { paidText = it },
                checkoutError = checkoutError,
                busy = busy,
                onRemoveLine = { viewModel.removeLine(it) },
                onAddCustomer = { name, phone ->
                    viewModel.addCustomer(name, phone) { created ->
                        selectedCustomer = created
                        scope.launch { snackbar.showSnackbar("تمت إضافة «${created.name}» واختياره") }
                    }
                },
                onConfirm = {
                    val paidAmount = when (paymentMode) {
                        PaymentModes.FULL -> total
                        PaymentModes.PARTIAL -> Numbers.parseDecimal(paidText)
                        else -> 0.0
                    }
                    when {
                        paymentMode != PaymentModes.FULL && selectedCustomer == null ->
                            checkoutError = "اختر زبونًا مسجلًا أولًا — الزبون العابر يدفع كاملًا فقط"
                        paymentMode == PaymentModes.PARTIAL && (paidAmount <= 0.0 || paidAmount >= total) ->
                            checkoutError = "في الدفع الجزئي يجب أن يكون المدفوع أكبر من صفر وأقل من المجموع"
                        else -> {
                            busy = true
                            checkoutError = null
                            viewModel.checkout(selectedCustomer, paymentMode, paidAmount) { result ->
                                busy = false
                                result
                                    .onSuccess { invoiceId ->
                                        sheetOpen = false
                                        selectedCustomer = null
                                        paidText = ""
                                        paymentMode = PaymentModes.FULL
                                        onCheckoutDone(invoiceId)
                                    }
                                    .onFailure { e ->
                                        checkoutError = when (e) {
                                            is InsufficientStockException ->
                                                "الكمية غير كافية في المخزون للمنتج: ${e.productName}"
                                            else -> "فشل إتمام البيع: ${e.message}"
                                        }
                                    }
                            }
                        }
                    }
                }
            )
        }
    }
}

/** Product tile: square image / letter placeholder, price, stock chip, optional stepper. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PosTile(
    product: ProductWithStock,
    inCartQty: Double,
    onTap: () -> Unit,
    onPlus: () -> Unit,
    onMinus: () -> Unit,
    onQtyTap: () -> Unit
) {
    val inCart = inCartQty > 0.0
    Card(
        onClick = onTap,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = if (inCart) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        }
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
                contentAlignment = Alignment.Center
            ) {
                if (product.imagePath.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            product.name.firstOrNull()?.toString() ?: "",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    ProductImage(
                        path = product.imagePath,
                        modifier = Modifier.fillMaxSize(),
                        placeholderIcon = Icons.Filled.Image
                    )
                }
            }
            Column(
                Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    product.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    minLines = 2
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        Numbers.money(product.sellPrice),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    StockChip(product.quantity, product.unit)
                }
            }
            if (inCart) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onMinus, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Filled.Remove, contentDescription = "إنقاص")
                    }
                    Text(
                        "${Numbers.qty(inCartQty)} ${product.unit}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onQtyTap)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                    IconButton(onClick = onPlus, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Filled.Add, contentDescription = "زيادة")
                    }
                }
            }
        }
    }
}

/** Persistent bottom bar: item count + grand total + gradient checkout button. */
@Composable
private fun CartSummaryBar(
    itemCount: Int,
    total: Double,
    enabled: Boolean,
    onCheckout: () -> Unit
) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "${Numbers.int(itemCount)} صنف في السلة",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "المجموع: ${Numbers.money(total)} ل.س",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            val brush = primaryGradient()
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (enabled) brush
                        else androidx.compose.ui.graphics.Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.surfaceVariant,
                                MaterialTheme.colorScheme.surfaceVariant
                            )
                        )
                    )
                    .clickable(enabled = enabled, onClick = onCheckout)
                    .padding(horizontal = 22.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.ShoppingCart, contentDescription = null,
                        tint = if (enabled) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        "إتمام البيع",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (enabled) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CheckoutSheetContent(
    cart: List<CartLine>,
    total: Double,
    customers: List<CustomerEntity>,
    selectedCustomer: CustomerEntity?,
    onSelectCustomer: (CustomerEntity?) -> Unit,
    paymentMode: String,
    onPaymentModeChange: (String) -> Unit,
    paidText: String,
    onPaidTextChange: (String) -> Unit,
    checkoutError: String?,
    busy: Boolean,
    onRemoveLine: (Long) -> Unit,
    onAddCustomer: (String, String) -> Unit,
    onConfirm: () -> Unit
) {
    var customerQuery by remember { mutableStateOf("") }
    var showQuickAdd by remember { mutableStateOf(false) }

    val customerResults = remember(customers, customerQuery) {
        if (customerQuery.isBlank()) customers.take(5)
        else customers.filter {
            it.name.contains(customerQuery.trim(), ignoreCase = true) ||
                it.phone.contains(customerQuery.trim())
        }.take(5)
    }
    val paidAmount = when (paymentMode) {
        PaymentModes.FULL -> total
        PaymentModes.PARTIAL -> Numbers.parseDecimal(paidText)
        else -> 0.0
    }
    val remaining = (total - paidAmount).coerceAtLeast(0.0)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("إتمام البيع", style = MaterialTheme.typography.titleLarge)
            Text(
                Numbers.money(total) + " ل.س",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }

        // Cart lines (compact, removable)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            cart.forEach { line ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        line.productName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "${Numbers.qty(line.quantity)} ${line.unit} × ${Numbers.money(line.unitPrice)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(onClick = { onRemoveLine(line.productId) }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Filled.Delete, contentDescription = "حذف من السلة",
                            tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        Numbers.money(line.lineTotal),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        // Customer selector + quick-add
        Text("الزبون", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        val customer = selectedCustomer
        if (customer != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.size(8.dp))
                Text(
                    "${customer.name} — ${customer.phone}",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { onSelectCustomer(null) }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "إزالة الزبون")
                }
            }
        } else {
            OutlinedTextField(
                value = customerQuery,
                onValueChange = { customerQuery = it },
                placeholder = { Text("ابحث عن زبون… أو اتركه فارغًا لزبون عابر") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            if (customerResults.isNotEmpty()) {
                Column {
                    customerResults.forEach { result ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectCustomer(result); customerQuery = "" }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(result.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    result.phone,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                Icons.Filled.Person, contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            Text(
                "بدون اختيار = زبون عابر (دفع كامل فقط)",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        FilledTonalButton(
            onClick = { showQuickAdd = true },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Filled.PersonAdd, contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text("＋ زبون جديد", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }

        // Payment
        Text("طريقة الدفع", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        val modes = listOf(
            PaymentModes.FULL to "كامل",
            PaymentModes.PARTIAL to "جزئي",
            PaymentModes.CREDIT to "آجل"
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            modes.forEachIndexed { index, (mode, label) ->
                SegmentedButton(
                    selected = paymentMode == mode,
                    onClick = { onPaymentModeChange(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                    enabled = mode == PaymentModes.FULL || selectedCustomer != null
                ) {
                    Text(label)
                }
            }
        }
        if (selectedCustomer == null) {
            Text(
                "الدفع الجزئي والآجل يتطلبان اختيار زبون مسجل أو إضافة زبون جديد.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (paymentMode == PaymentModes.PARTIAL) {
            PremiumTextField(
                value = paidText,
                onValueChange = { onPaidTextChange(Numbers.sanitizeDecimal(it)) },
                label = "المبلغ المدفوع الآن (ل.س)",
                keyboardType = KeyboardType.Decimal
            )
        }
        if (paymentMode != PaymentModes.FULL) {
            Text(
                "سيصبح دينًا: ${Numbers.money(remaining)} ل.س",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.error
            )
        }
        checkoutError?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        GradientButton(
            text = "تأكيد البيع وإصدار الفاتورة",
            icon = Icons.Filled.PointOfSale,
            enabled = !busy && cart.isNotEmpty(),
            onClick = onConfirm,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(20.dp))
    }

    if (showQuickAdd) {
        CustomerFormDialog(
            initial = null,
            requirePhone = paymentMode != PaymentModes.FULL,
            onDismiss = { showQuickAdd = false },
            onSave = { draft ->
                onAddCustomer(draft.name, draft.phone)
                showQuickAdd = false
            }
        )
    }
}
