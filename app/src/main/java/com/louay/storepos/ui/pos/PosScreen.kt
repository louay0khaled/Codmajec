package com.louay.storepos.ui.pos

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.louay.storepos.AppContainer
import com.louay.storepos.data.local.CategoryEntity
import com.louay.storepos.data.local.Currencies
import com.louay.storepos.data.local.CustomerEntity
import com.louay.storepos.data.local.HeldSaleEntity
import com.louay.storepos.data.local.PaymentModes
import com.louay.storepos.data.local.ProductVariantEntity
import com.louay.storepos.data.local.ProductWithStock
import com.louay.storepos.data.local.Units
import com.louay.storepos.data.repo.CartLine
import com.louay.storepos.data.repo.InsufficientStockException
import com.louay.storepos.data.repo.SalesRepository
import com.louay.storepos.data.repo.StoreRepository
import com.louay.storepos.data.session.ThermalPrinterSettings
import com.louay.storepos.util.ThermalPrinter
import com.louay.storepos.ui.components.AnimatedIconButton
import com.louay.storepos.ui.components.BarcodeScannerDialog
import com.louay.storepos.ui.components.CustomerFormDialog
import com.louay.storepos.ui.components.EmptyState
import com.louay.storepos.ui.components.LocalAnimationsEnabled
import com.louay.storepos.ui.components.ProductImage
import com.louay.storepos.ui.components.StockChip
import com.louay.storepos.ui.components.animatedPress
import com.louay.storepos.ui.components.entranceRise
import com.louay.storepos.ui.components.rememberPulseScale
import com.louay.storepos.ui.components.stockStatusOf
import com.louay.storepos.ui.components.StockStatus
import androidx.compose.ui.graphics.graphicsLayer
import com.louay.storepos.ui.theme.AccentAmber
import com.louay.storepos.ui.theme.AccentGreen
import com.louay.storepos.ui.theme.AccentRed
import com.louay.storepos.ui.theme.glassFallbackColor
import com.louay.storepos.util.CrashTrap
import com.louay.storepos.util.Currency
import com.louay.storepos.util.HeldSaleLines
import com.louay.storepos.util.Numbers
import com.louay.storepos.util.RateQuote
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What a resume did, for the screen's notice + customer restore (v1.11). */
data class ResumeOutcome(
    val droppedNames: List<String>,
    val reducedNotes: List<String>,
    val customerId: Long?,
    val restoredLines: Int
)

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

    val categories: StateFlow<List<CategoryEntity>> = storeRepository.observeCategories()
        .catch { e ->
            if (e is CancellationException) throw e
            CrashTrap.recordNonFatal(e, "pos_categories")
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Every variant of every product — feeds the picker and variant-barcode resolution. */
    val variants: StateFlow<List<ProductVariantEntity>> = storeRepository.observeAllVariants()
        .catch { e ->
            if (e is CancellationException) throw e
            CrashTrap.recordNonFatal(e, "pos_variants")
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val query = MutableStateFlow("")

    /**
     * The current quote's SELL-old rate, fed by the screen (dev.6 USD peg):
     * null whenever the USD master switch is off or no quote was fetched.
     * Cart lines are priced through [priceFor] — pegged products resolve
     * from their USD base at THIS rate at add time and snapshot into the
     * line; a later refresh reprices future adds only, never a line
     * already in the cart.
     */
    val sellRate = MutableStateFlow<Double?>(null)

    /** The price a new cart line snapshots for this (product, variant) pool. */
    private fun priceFor(product: ProductWithStock, variant: ProductVariantEntity?): Double =
        Currency.effectiveSellPrice(product, variant, sellRate.value)

    /** Selected category chip (null = الكل). */
    val categoryFilter = MutableStateFlow<Long?>(null)

    /** Live-filtered product grid (filtering lives here, not in composition). */
    val visibleProducts: StateFlow<List<ProductWithStock>> =
        combine(products, query, categoryFilter) { all, q, categoryId ->
            var result = all
            if (categoryId != null) result = result.filter { it.categoryId == categoryId }
            if (q.isNotBlank()) {
                val needle = q.trim()
                result = result.filter {
                    it.name.contains(needle, ignoreCase = true) ||
                        (it.barcode != null && it.barcode == needle)
                }
            }
            result
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val cart = MutableStateFlow<List<CartLine>>(emptyList())

    val cartTotal: StateFlow<Double> = cart.map { lines -> lines.sumOf { it.lineTotal } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val cartItemCount: StateFlow<Int> = cart.map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    /** Stepper increment: whole units, half a kilo for weight-based products. */
    fun stepFor(unit: String): Double = if (unit == Units.KILO) 0.5 else 1.0

    /** Quantity of ONE stock pool in the cart — lines are keyed by (productId, variantId). */
    fun quantityInCart(productId: Long, variantId: Long? = null): Double =
        cart.value.firstOrNull { it.productId == productId && it.variantId == variantId }
            ?.quantity ?: 0.0

    /** Total quantity of a product across all its cart lines (tile badge for variant products). */
    fun productQuantityInCart(productId: Long): Double =
        cart.value.filter { it.productId == productId }.sumOf { it.quantity }

    /**
     * Sets a line's quantity, clamped to the pool's live stock (the variant's own
     * quantity for a variant line, the product's stock otherwise); zero removes
     * the line. Same (product, variant) merges; different variants stay separate.
     */
    fun setQuantity(product: ProductWithStock, variant: ProductVariantEntity?, quantity: Double) {
        val available = variant?.quantity ?: product.quantity
        val clamped = quantity.coerceIn(0.0, available)
        val current = cart.value.toMutableList()
        val index = current.indexOfFirst {
            it.productId == product.id && it.variantId == variant?.id
        }
        if (clamped <= 0.0) {
            if (index >= 0) current.removeAt(index)
        } else if (index >= 0) {
            current[index] = current[index].copy(quantity = clamped)
        } else {
            current += CartLine(
                productId = product.id,
                productName = product.name,
                unit = product.unit,
                unitPrice = priceFor(product, variant),
                quantity = clamped,
                variantId = variant?.id,
                variantName = variant?.name
            )
        }
        cart.value = current
    }

    fun addOne(product: ProductWithStock, variant: ProductVariantEntity? = null) {
        setQuantity(
            product, variant,
            quantityInCart(product.id, variant?.id) + stepFor(product.unit)
        )
    }

    fun removeLine(productId: Long, variantId: Long? = null) {
        cart.value = cart.value.filterNot { it.productId == productId && it.variantId == variantId }
    }

    /**
     * Post-sale thermal auto-print (v1.6): fire-and-forget on the VM scope (which
     * outlives the navigation to the invoice screen). Printing problems are
     * reported through [onError] and never affect the completed sale.
     */
    fun autoPrintThermal(
        context: android.content.Context,
        invoiceId: Long,
        settings: ThermalPrinterSettings,
        storeName: String,
        storePhone: String,
        logo: android.graphics.Bitmap? = null,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            val invoiceData = salesRepository.loadInvoice(invoiceId) ?: return@launch
            ThermalPrinter.printInvoice(
                context.applicationContext, settings, invoiceData, storeName, storePhone,
                logo = logo
            ).onFailure { e -> onError(e.message ?: "فشلت الطباعة الحرارية") }
        }
    }

    fun clearCart() {
        cart.value = emptyList()
    }

    // ---- Held sales (v1.11): park the cart, serve someone else, resume. ----

    val heldSales: StateFlow<List<HeldSaleEntity>> = salesRepository.observeHeldSales()
        .catch { e ->
            if (e is CancellationException) throw e
            CrashTrap.recordNonFatal(e, "pos_held_sales")
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * Parks the current cart under [label] (blank → the attached customer's
     * name, which the screen pre-fills). A hold is NOT a sale: the
     * repository writes only a held_sales row — stock, ledger and
     * Dashboard never see it. The cart clears for the next customer.
     */
    fun holdSale(label: String, customer: CustomerEntity?, onDone: () -> Unit) {
        val lines = cart.value
        if (lines.isEmpty()) return
        viewModelScope.launch {
            salesRepository.holdSale(
                label = label.ifBlank { customer?.name ?: "" },
                customerId = customer?.id,
                lines = lines
            )
            clearCart()
            onDone()
        }
    }

    /**
     * Loads a parked sale back into the cart and consumes its record.
     * Lines whose product (or variant) was deleted while parked are
     * DROPPED and named in the outcome (from their snapshots); quantities
     * resume as held but clamp to the pool's CURRENT stock (a clamp is
     * reported, never silent); prices are read LIVE — the held total was
     * informational only. The caller guarantees the cart's fate was the
     * cashier's explicit choice (empty, or replace-after-warning).
     */
    fun resumeHeld(held: HeldSaleEntity): ResumeOutcome {
        val heldLines = HeldSaleLines.parse(held.linesJson)
        val dropped = ArrayList<String>()
        val reduced = ArrayList<String>()
        val restored = ArrayList<CartLine>()
        for (line in heldLines) {
            val snapshotName = line.displayName.ifBlank { "منتج محذوف" }
            val product = products.value.firstOrNull { it.id == line.productId }
            if (product == null) {
                dropped += snapshotName
                continue
            }
            val variant = line.variantId?.let { variantId ->
                variants.value.firstOrNull { it.id == variantId && it.productId == product.id }
            }
            if (line.variantId != null && variant == null) {
                dropped += snapshotName
                continue
            }
            val available = variant?.quantity ?: product.quantity
            if (available <= 0.0) {
                dropped += "$snapshotName (نفدت كميته)"
                continue
            }
            val qty = minOf(line.qty, available)
            if (qty < line.qty - 0.0001) {
                reduced += "$snapshotName: من ${Numbers.qty(line.qty)} إلى ${Numbers.qty(qty)}"
            }
            restored += CartLine(
                productId = product.id,
                productName = product.name,
                unit = product.unit,
                unitPrice = priceFor(product, variant),
                quantity = qty,
                variantId = variant?.id,
                variantName = variant?.name
            )
        }
        cart.value = restored
        viewModelScope.launch { salesRepository.deleteHeldSale(held) }
        return ResumeOutcome(dropped, reduced, held.customerId, restored.size)
    }

    /** Discards a parked sale for good (explicit delete in the held list). */
    fun deleteHeld(held: HeldSaleEntity) {
        viewModelScope.launch { salesRepository.deleteHeldSale(held) }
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
        onResult: (Result<Long>) -> Unit,
        currency: String = Currencies.SYP,
        rateSellOld: Double? = null,
        rateBuyOld: Double? = null,
        totalCurrency: Double? = null
    ) {
        viewModelScope.launch {
            val result = runCatching {
                salesRepository.checkout(
                    cart.value, customer, paymentMode, paidInput,
                    currency = currency,
                    rateSellOld = rateSellOld,
                    rateBuyOld = rateBuyOld,
                    totalCurrency = totalCurrency
                )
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
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val allVariants by viewModel.variants.collectAsStateWithLifecycle()
    val categoryFilter by viewModel.categoryFilter.collectAsStateWithLifecycle()
    val cart by viewModel.cart.collectAsStateWithLifecycle()
    val total by viewModel.cartTotal.collectAsStateWithLifecycle()
    val itemCount by viewModel.cartItemCount.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val session by container.sessionRepository.session
        .collectAsStateWithLifecycle(initialValue = null)
    val thermalSettings by container.settingsRepository.thermalPrinter
        .collectAsStateWithLifecycle(initialValue = ThermalPrinterSettings())
    // v1.2-dev.3 — dual currency: the effective quote exists ONLY when the
    // Settings master switch is on AND a rate was actually fetched. Every
    // USD surface below keys off this one value; null = exactly dev.2.
    val usdEnabled by container.settingsRepository.usdEnabled
        .collectAsStateWithLifecycle(initialValue = false)
    val lastRateQuote by container.settingsRepository.lastRateQuote
        .collectAsStateWithLifecycle(initialValue = null)
    val rateQuote: RateQuote? = if (usdEnabled) lastRateQuote else null
    // Owner logo for the thermal auto-print (v1.9); decoded off-thread once
    // per logo change, null when no logo is set.
    val logoBitmap by produceState<android.graphics.Bitmap?>(null, session?.logoPath) {
        val path = session?.logoPath
        value = if (path.isNullOrBlank()) null
        else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            container.imageStore.loadLogoBitmap(path)
        }
    }
    // Precomputed once per cart change — tiles must not scan the cart on every recomposition.
    val cartQtyByProduct = remember(cart) {
        cart.groupBy { it.productId }.mapValues { entry -> entry.value.sumOf { it.quantity } }
    }
    val variantsByProduct = remember(allVariants) { allVariants.groupBy { it.productId } }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var sheetOpen by remember { mutableStateOf(false) }
    var qtyEditProduct by remember { mutableStateOf<ProductWithStock?>(null) }
    // Entrance animation memory (v1.7): tile keys that already animated once.
    val seenTileKeys = remember { mutableSetOf<Any>() }
    // Frosted sheet surface (glass chrome is universal since v1.9).
    val sheetContainerColor = glassFallbackColor()
    var pickerProduct by remember { mutableStateOf<ProductWithStock?>(null) }

    // Continuous barcode scanning: decoded codes merge into the cart exactly like
    // tile taps (same step + stock cap), with a beep per accepted code.
    val context = LocalContext.current
    var showScanner by remember { mutableStateOf(false) }
    var scanFeedback by remember { mutableStateOf<String?>(null) }
    // v1.10: ADD_TO_CART fires from ONE place — whenever the cart TOTAL
    // grows, whichever path added it (tile tap, stepper, scan, variant
    // picker, quantity editor). The old ToneGenerator beep is retired:
    // the scanner dialog plays SCAN, this plays the add "pop".
    var lastCartTotal by remember { mutableStateOf<Double?>(null) }
    LaunchedEffect(total) {
        val previous = lastCartTotal
        lastCartTotal = total
        if (previous != null && total > previous) {
            container.soundManager.play(com.louay.storepos.util.SoundEvent.ADD_TO_CART)
        }
    }

    fun tryAdd(product: ProductWithStock, variant: ProductVariantEntity?) {
        val step = viewModel.stepFor(product.unit)
        val inCart = viewModel.quantityInCart(product.id, variant?.id)
        val available = variant?.quantity ?: product.quantity
        if (inCart + step <= available + 0.0001) {
            viewModel.addOne(product, variant)
            val label = variant?.let { "${product.name} — ${it.name}" } ?: product.name
            scanFeedback = "أُضيف: $label — بالسلة ${Numbers.qty(inCart + step)} ${product.unit}"
        } else {
            scanFeedback = "الكمية المتاحة من «${product.name}» لا تكفي"
        }
    }

    fun onScanned(code: String) {
        // Resolution order (v1.6): a VARIANT barcode first, then the product's own.
        val variant = allVariants.firstOrNull { it.barcode != null && it.barcode == code }
        if (variant != null) {
            val product = allProducts.firstOrNull { it.id == variant.productId }
            if (product != null) {
                tryAdd(product, variant)
                return
            }
        }
        val product = allProducts.firstOrNull { it.barcode != null && it.barcode == code }
        if (product == null) {
            scanFeedback = "منتج غير معروف: $code"
            Toast.makeText(context, "منتج غير معروف", Toast.LENGTH_SHORT).show()
            return
        }
        if (product.hasVariants) {
            // The product's own barcode cannot pick a variant — the cashier chooses.
            pickerProduct = product
            showScanner = false
            scanFeedback = null
            return
        }
        tryAdd(product, null)
    }

    // Checkout state (hoisted so it survives the sheet opening/closing)
    var selectedCustomer by remember { mutableStateOf<CustomerEntity?>(null) }
    var paymentMode by remember { mutableStateOf(PaymentModes.FULL) }
    var paidText by remember { mutableStateOf("") }
    // v1.2-dev.3 — the cart's ENTRY currency (Currencies.SYP/USD). The USD
    // side is reachable only while a rateQuote exists; if the quote or the
    // master switch disappears mid-cart, the cart falls back to SYP and
    // the typed paid amount (now in the wrong currency) is cleared.
    var cartCurrency by remember { mutableStateOf(Currencies.SYP) }
    LaunchedEffect(rateQuote) {
        // The ViewModel prices new cart lines at this rate (USD peg, dev.6);
        // rateQuote is already null whenever the master switch is off.
        viewModel.sellRate.value = rateQuote?.sellOld
        if (rateQuote == null && cartCurrency != Currencies.SYP) {
            cartCurrency = Currencies.SYP
            paidText = ""
        }
    }
    var checkoutError by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    // Walk-in rule: partial/credit need a registered customer.
    LaunchedEffect(selectedCustomer) {
        if (selectedCustomer == null && paymentMode != PaymentModes.FULL) {
            paymentMode = PaymentModes.FULL
        }
    }

    // Held sales UI state (v1.11)
    val heldSales by viewModel.heldSales.collectAsStateWithLifecycle()
    var showHoldDialog by remember { mutableStateOf(false) }
    var holdLabel by remember { mutableStateOf("") }
    var showHeldList by remember { mutableStateOf(false) }
    var pendingResume by remember { mutableStateOf<HeldSaleEntity?>(null) }
    var pendingDeleteHeld by remember { mutableStateOf<HeldSaleEntity?>(null) }
    var resumeNotice by remember { mutableStateOf<String?>(null) }
    val heldLineCounts = remember(heldSales) {
        heldSales.associate { held -> held.id to HeldSaleLines.parse(held.linesJson).size }
    }

    /**
     * Resumes a parked sale into the cart (already cleared or explicitly
     * being replaced), restores its attached customer, and surfaces every
     * dropped/reduced line in a notice — nothing vanishes silently.
     */
    fun doResume(held: HeldSaleEntity) {
        container.soundManager.play(com.louay.storepos.util.SoundEvent.CLICK)
        val outcome = viewModel.resumeHeld(held)
        // The resumed sale's customer (or none) REPLACES the current
        // selection — a customer picked for the discarded cart must not
        // leak onto the resumed sale.
        selectedCustomer = outcome.customerId?.let { customerId ->
            customers.firstOrNull { it.id == customerId }
        }
        showHeldList = false
        val notes = outcome.droppedNames.map { "حُذف من السلة: $it" } +
            outcome.reducedNotes.map { "خُفّضت كميته: $it" }
        if (notes.isNotEmpty()) {
            resumeNotice = notes.joinToString("\n")
        } else {
            scope.launch { snackbar.showSnackbar("تمت استعادة البيعة المعلّقة") }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // v3 header: a SLIM top row — shop name and (with a live quote)
            // the rate chip; the section title lives in the app bar above.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    session?.storeName?.ifBlank { "متجري" } ?: "متجري",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                if (rateQuote != null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "شراء ${Numbers.money(rateQuote.buyOld)} • مبيع ${Numbers.money(rateQuote.sellOld)} ل.س",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1
                        )
                    }
                }
            }
            // SearchPill + continuous-scan entry point. USB/Bluetooth HID
            // scanners type straight into this field (barcode matches exactly).
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PosSearchField(
                    value = query,
                    onValueChange = { viewModel.query.value = it },
                    placeholder = "ابحث عن منتج أو امسح باركود…",
                    modifier = Modifier.weight(1f)
                )
                PosTonalPillButton(
                    onClick = { scanFeedback = null; showScanner = true },
                    modifier = Modifier.height(52.dp)
                ) {
                    Icon(Icons.Filled.QrCodeScanner, contentDescription = null)
                    Spacer(Modifier.size(6.dp))
                    Text("مسح", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(12.dp))

            // Category pills (owner-defined categories; hidden when none exist)
            if (categories.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 6.dp)
                ) {
                    item(key = "cat_all") {
                        PosCategoryPill(
                            label = "الكل",
                            selected = categoryFilter == null,
                            onClick = { viewModel.categoryFilter.value = null }
                        )
                    }
                    items(categories.size, key = { index -> "cat_${categories[index].id}" }) { index ->
                        val category = categories[index]
                        PosCategoryPill(
                            label = category.name,
                            selected = categoryFilter == category.id,
                            onClick = {
                                viewModel.categoryFilter.value =
                                    if (categoryFilter == category.id) null else category.id
                            }
                        )
                    }
                }
            }

            when {
                allProducts.isEmpty() -> EmptyState(
                    icon = Icons.Filled.PointOfSale,
                    title = "لا منتجات بعد",
                    modifier = Modifier.weight(1f)
                )
                products.isEmpty() -> EmptyState(
                    icon = Icons.Filled.SearchOff,
                    title = "لا نتائج مطابقة",
                    modifier = Modifier.weight(1f)
                )
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    itemsIndexed(
                        products,
                        key = { _, p -> p.id },
                        contentType = { _, _ -> "pos_tile" }
                    ) { index, product ->
                        val inCartQty = cartQtyByProduct[product.id] ?: 0.0
                        PosTile(
                            product = product,
                            rateQuote = rateQuote,
                            inCartQty = inCartQty,
                            modifier = Modifier.entranceRise(product.id, index, seenTileKeys),
                            onTap = {
                                if (product.hasVariants) {
                                    pickerProduct = product
                                } else {
                                    val step = viewModel.stepFor(product.unit)
                                    if (inCartQty + step <= product.quantity + 0.0001) {
                                        viewModel.addOne(product)
                                    } else {
                                        scope.launch {
                                            snackbar.showSnackbar("الكمية المتاحة من «${product.name}» لا تكفي")
                                        }
                                    }
                                }
                            },
                            onPlus = { viewModel.addOne(product) },
                            onMinus = {
                                viewModel.setQuantity(
                                    product, null,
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
                rateQuote = rateQuote,
                cartCurrency = cartCurrency,
                onCurrencyChange = { cartCurrency = it },
                enabled = cart.isNotEmpty(),
                heldCount = heldSales.size,
                onHold = {
                    holdLabel = selectedCustomer?.name ?: ""
                    showHoldDialog = true
                },
                onShowHeld = { showHeldList = true },
                onCheckout = { checkoutError = null; sheetOpen = true }
            )
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 176.dp))
    }

    // Precise quantity entry (e.g. 2.75 kg) — tap the quantity on a tile
    // stepper. v1.7: the SHARED QuantityEditorDialog (same component as the
    // returns screen); it clamps to live stock exactly like the stepper caps.
    qtyEditProduct?.let { product ->
        com.louay.storepos.ui.components.QuantityEditorDialog(
            initial = viewModel.quantityInCart(product.id),
            unit = product.unit,
            maxQuantity = product.quantity,
            decimal = product.unit == Units.KILO,
            onDismiss = { qtyEditProduct = null },
            onConfirm = { qty ->
                viewModel.setQuantity(product, null, qty)
                qtyEditProduct = null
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

    // Variant picker: tapping (or scanning the own barcode of) a variant-managed
    // product lands here — the cashier picks the concrete variant pool.
    pickerProduct?.let { product ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val productVariants = variantsByProduct[product.id].orEmpty()
        ModalBottomSheet(
            onDismissRequest = { pickerProduct = null },
            sheetState = sheetState,
            containerColor = sheetContainerColor
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "اختر متغير «${product.name}»",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                productVariants.forEach { variant ->
                    val inCartQty = viewModel.quantityInCart(product.id, variant.id)
                    val outOfStock = variant.quantity <= 0.0
                    PosTonalCard(
                        onClick = { if (!outOfStock) viewModel.addOne(product, variant) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    variant.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "السعر: ${Numbers.money(Currency.effectiveSellPrice(product, variant, rateQuote?.sellOld))} ل.س",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (inCartQty > 0.0) {
                                Text(
                                    "بالسلة: ${Numbers.qty(inCartQty)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.size(10.dp))
                            }
                            StockChip(variant.quantity, product.unit)
                        }
                    }
                }
                if (productVariants.isEmpty()) {
                    Text(
                        "لا متغيرات لهذا المنتج",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                PosTonalPillButton(
                    onClick = { pickerProduct = null },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("إغلاق", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (sheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { sheetOpen = false },
            sheetState = sheetState,
            containerColor = sheetContainerColor
        ) {
            CheckoutSheetContent(
                cart = cart,
                total = total,
                cartCurrency = cartCurrency,
                onCartCurrencyChange = { newCurrency ->
                    // A paid amount typed in one currency is meaningless in
                    // the other — switching clears it (never converts silently).
                    cartCurrency = newCurrency
                    paidText = ""
                },
                rateQuote = rateQuote,
                customers = customers,
                selectedCustomer = selectedCustomer,
                onSelectCustomer = { selectedCustomer = it },
                paymentMode = paymentMode,
                onPaymentModeChange = { paymentMode = it },
                paidText = paidText,
                onPaidTextChange = { paidText = it },
                checkoutError = checkoutError,
                busy = busy,
                onRemoveLine = { line -> viewModel.removeLine(line.productId, line.variantId) },
                onAddCustomer = { name, phone ->
                    viewModel.addCustomer(name, phone) { created ->
                        selectedCustomer = created
                        scope.launch { snackbar.showSnackbar("تمت إضافة «${created.name}» واختياره") }
                    }
                },
                onConfirm = {
                    // v1.2-dev.3: validation happens in the cart's ENTRY
                    // currency (USD when the toggle is on $), conversion to
                    // canonical SYP happens ONCE, here, at the captured sell
                    // rate — the repository only ever sees SYP money plus
                    // the frozen snapshot (see Currency's rounding rule).
                    val quote = rateQuote
                    val inUsd = cartCurrency == Currencies.USD && quote != null
                    val sellRate = quote?.sellOld
                    val displayTotal = if (inUsd) {
                        Currency.roundUsd(total / sellRate!!)
                    } else total
                    val paidDisplay = when (paymentMode) {
                        PaymentModes.FULL -> displayTotal
                        PaymentModes.PARTIAL -> Numbers.parseDecimal(paidText)
                        else -> 0.0
                    }
                    when {
                        paymentMode != PaymentModes.FULL && selectedCustomer == null ->
                            checkoutError = "اختر زبونًا مسجلًا أولًا — الزبون العابر يدفع كاملًا فقط"
                        paymentMode == PaymentModes.PARTIAL && (paidDisplay <= 0.0 || paidDisplay >= displayTotal) ->
                            checkoutError = "في الدفع الجزئي يجب أن يكون المدفوع أكبر من صفر وأقل من المجموع"
                        else -> {
                            val paidSyp = when (paymentMode) {
                                PaymentModes.FULL -> total
                                PaymentModes.PARTIAL ->
                                    if (inUsd) Currency.usdToSyp(paidDisplay, sellRate!!)
                                    else paidDisplay
                                else -> 0.0
                            }
                            busy = true
                            checkoutError = null
                            viewModel.checkout(
                                selectedCustomer, paymentMode, paidSyp,
                                currency = if (inUsd) Currencies.USD else Currencies.SYP,
                                rateSellOld = if (inUsd) sellRate else null,
                                rateBuyOld = if (inUsd) quote?.buyOld else null,
                                totalCurrency = if (inUsd) displayTotal else null,
                                onResult = { result ->
                                busy = false
                                result
                                    .onSuccess { invoiceId ->
                                        // v1.10: the cash-register sound — the sale is real now.
                                        container.soundManager.play(
                                            com.louay.storepos.util.SoundEvent.SALE_COMPLETE
                                        )
                                        sheetOpen = false
                                        selectedCustomer = null
                                        paidText = ""
                                        paymentMode = PaymentModes.FULL
                                        cartCurrency = Currencies.SYP
                                        // Thermal auto-print: fire-and-forget; a printer
                                        // problem can never hold back a completed sale.
                                        if (thermalSettings.configured && thermalSettings.autoPrint) {
                                            viewModel.autoPrintThermal(
                                                context = context,
                                                invoiceId = invoiceId,
                                                settings = thermalSettings,
                                                storeName = session?.storeName ?: "",
                                                storePhone = session?.ownerPhone ?: "",
                                                logo = logoBitmap
                                            ) { errorMessage ->
                                                Toast.makeText(
                                                    context,
                                                    "الطباعة الحرارية: $errorMessage",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        }
                                        onCheckoutDone(invoiceId)
                                    }
                                    .onFailure { e ->
                                        container.soundManager.play(
                                            com.louay.storepos.util.SoundEvent.ERROR
                                        )
                                        checkoutError = when (e) {
                                            is InsufficientStockException ->
                                                "الكمية غير كافية في المخزون للمنتج: ${e.productName}"
                                            else -> "فشل إتمام البيع: ${e.message}"
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            )
        }
    }

    // ---- Hold dialog (v1.11): optional label, prefilled with the customer. ----
    if (showHoldDialog) {
        AlertDialog(
            onDismissRequest = { showHoldDialog = false },
            title = { Text("تعليق البيعة") },
            text = {
                PosFormField(
                    value = holdLabel,
                    onValueChange = { holdLabel = it },
                    label = "اسم البيعة المعلّقة (اختياري)"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    container.soundManager.play(com.louay.storepos.util.SoundEvent.CLICK)
                    val customerAtHold = selectedCustomer
                    showHoldDialog = false
                    viewModel.holdSale(holdLabel, customerAtHold) {
                        scope.launch { snackbar.showSnackbar("تم تعليق البيعة") }
                    }
                    selectedCustomer = null
                    holdLabel = ""
                }) { Text("تعليق") }
            },
            dismissButton = {
                TextButton(onClick = { showHoldDialog = false }) { Text("إلغاء") }
            }
        )
    }

    // ---- Held sales list (v1.11): resume or discard each parked cart. ----
    if (showHeldList) {
        val heldSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showHeldList = false },
            sheetState = heldSheetState,
            containerColor = sheetContainerColor
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "البيعات المعلّقة",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                if (heldSales.isEmpty()) {
                    Text(
                        "لا توجد بيعات معلّقة حاليًا.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                heldSales.forEach { held ->
                    PosTonalCard(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        held.label.ifBlank { "بيعة بدون اسم" },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "${Numbers.formatDateTime(held.createdAt)} — " +
                                            "${Numbers.int(heldLineCounts[held.id] ?: 0)} صنف",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "المجموع عند التعليق: ${Numbers.money(held.totalAtHold)} ل.س",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                AnimatedIconButton(
                                    onClick = { pendingDeleteHeld = held },
                                    playClick = false
                                ) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = "حذف البيعة المعلّقة",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            PosPrimaryButton(
                                text = "استئناف",
                                icon = Icons.Filled.History,
                                onClick = {
                                    if (cart.isEmpty()) doResume(held)
                                    else pendingResume = held
                                },
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            )
                        }
                    }
                }
                PosTonalPillButton(
                    onClick = { showHeldList = false },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("إغلاق", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    // Resume over a NON-empty cart: replace is an explicit choice, never a merge.
    pendingResume?.let { held ->
        AlertDialog(
            onDismissRequest = { pendingResume = null },
            title = { Text("السلة الحالية ليست فارغة") },
            text = {
                Text(
                    "استئناف «${held.label.ifBlank { "بيعة معلّقة" }}» سيستبدل سلة البيع " +
                        "الحالية ويرمي أصنافها (${Numbers.int(cart.size)} صنف). لا دمج تلقائيًا أبدًا."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingResume = null
                    doResume(held)
                }) { Text("استبدال السلة الحالية") }
            },
            dismissButton = {
                TextButton(onClick = { pendingResume = null }) { Text("إلغاء") }
            }
        )
    }

    // Delete a parked sale: destructive, so it confirms first.
    pendingDeleteHeld?.let { held ->
        AlertDialog(
            onDismissRequest = { pendingDeleteHeld = null },
            title = { Text("حذف بيعة معلّقة؟") },
            text = {
                Text(
                    "ستُحذف «${held.label.ifBlank { "بيعة بدون اسم" }}» " +
                        "(${Numbers.money(held.totalAtHold)} ل.س عند التعليق) نهائيًا."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    container.soundManager.play(com.louay.storepos.util.SoundEvent.CLICK)
                    pendingDeleteHeld = null
                    viewModel.deleteHeld(held)
                    scope.launch { snackbar.showSnackbar("حُذفت البيعة المعلّقة") }
                }) { Text("حذف") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteHeld = null }) { Text("إلغاء") }
            }
        )
    }

    // Resume notice: every dropped or reduced line is named — never silent.
    resumeNotice?.let { notice ->
        AlertDialog(
            onDismissRequest = { resumeNotice = null },
            title = { Text("تنبيه عند الاستئناف") },
            text = { Text(notice) },
            confirmButton = {
                TextButton(onClick = { resumeNotice = null }) { Text("تم") }
            }
        )
    }
}

/**
 * Product tile (v3 — photo-dominant): a wide photo band over a compact
 * body — name (2 lines), the EFFECTIVE price in bold display type (a
 * pegged product shows its live dollar-following SYP figure, exactly what
 * a tap will charge), the secondary money line, and a stock DOT + quantity
 * (never a wrappable chip). In-cart pools keep the v1.8 stepper strip /
 * variant strip anatomy on primaryContainer.
 */
@Composable
private fun PosTile(
    product: ProductWithStock,
    rateQuote: RateQuote? = null,
    inCartQty: Double,
    onTap: () -> Unit,
    onPlus: () -> Unit,
    onMinus: () -> Unit,
    onQtyTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val inCart = inCartQty > 0.0
    PosTonalCard(
        modifier = modifier,
        onClick = onTap
    ) {
        Column {
            ProductImage(
                path = product.imagePath,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.15f)
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)),
                placeholderIcon = Icons.Filled.Image
            )
            Column(
                Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    product.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    minLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                // dev.6: the primary price is the EFFECTIVE one.
                val tilePrice = Currency.effectiveSellPrice(
                    product.sellPrice, product.usdSellPrice, rateQuote?.sellOld
                )
                Text(
                    "${Numbers.money(tilePrice)} ل.س",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
                // v1.2-dev.3: compact secondary line (new lira + USD) under
                // the primary price. A pegged product names its USD base
                // instead of a back-computed equivalent.
                val tileSecondary = if (product.usdSellPrice != null && rateQuote != null) {
                    Currency.pegSecondaryLine(tilePrice, product.usdSellPrice)
                } else {
                    Currency.secondaryLine(tilePrice, rateQuote?.sellOld)
                }
                tileSecondary?.let { secondary ->
                    Text(
                        secondary,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val dotColor = when (stockStatusOf(product.quantity)) {
                        StockStatus.AVAILABLE -> AccentGreen
                        StockStatus.LOW -> AccentAmber
                        StockStatus.OUT -> AccentRed
                    }
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        "${Numbers.qty(product.quantity)} ${product.unit}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (product.hasVariants) {
                        Spacer(Modifier.weight(1f))
                        Text(
                            "له متغيرات",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                    }
                }
            }
            if (inCart && product.hasVariants) {
                // Variant lines are managed in the picker / checkout sheet, not by
                // the tile stepper (a stepper could not know which pool to move).
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "في السلة: ${Numbers.qty(inCartQty)} ${product.unit}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            } else if (inCart) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AnimatedIconButton(
                        onClick = onMinus, modifier = Modifier.size(38.dp), playClick = false
                    ) {
                        Icon(Icons.Filled.Remove, contentDescription = "إنقاص")
                    }
                    com.louay.storepos.ui.components.TappableQuantityText(
                        quantity = inCartQty,
                        unit = product.unit,
                        onClick = onQtyTap,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    AnimatedIconButton(
                        onClick = onPlus, modifier = Modifier.size(38.dp), playClick = false
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "زيادة")
                    }
                }
            }
        }
    }
}

/**
 * Bottom action zone (v3): a slim tonal hold/resume row over the FLOATING
 * dark cart bar (inverse surface) — count bubble, animated total, the
 * currency chip while a quote exists, and the dominant checkout segment.
 */
@Composable
private fun CartSummaryBar(
    itemCount: Int,
    total: Double,
    rateQuote: RateQuote? = null,
    cartCurrency: String = Currencies.SYP,
    onCurrencyChange: (String) -> Unit = {},
    enabled: Boolean,
    heldCount: Int,
    onHold: () -> Unit,
    onShowHeld: () -> Unit,
    onCheckout: () -> Unit
) {
    Column(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Hold / resume row (v1.11): park this cart, or pick a parked one up.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PosTonalPillButton(
                onClick = onHold,
                enabled = enabled,
                modifier = Modifier.weight(1f).height(44.dp)
            ) {
                Icon(Icons.Filled.PauseCircle, contentDescription = null, modifier = Modifier.size(19.dp))
                Spacer(Modifier.size(6.dp))
                Text("تعليق البيعة", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
            PosTonalPillButton(
                onClick = onShowHeld,
                modifier = Modifier.weight(1f).height(44.dp)
            ) {
                Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(19.dp))
                Spacer(Modifier.size(6.dp))
                Text(
                    "المعلّقة (${Numbers.int(heldCount)})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        // The floating bar itself.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(10.dp, RoundedCornerShape(28.dp))
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.inverseSurface)
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Count bubble.
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        Numbers.int(itemCount),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
                Column(Modifier.weight(1f)) {
                    AnimatedCartTotal(total = total)
                    // v1.2-dev.3: the cart total on the other two scales.
                    Currency.secondaryLine(total, rateQuote?.sellOld)?.let { secondary ->
                        Text(
                            secondary,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.65f),
                            maxLines = 1
                        )
                    }
                }
                if (rateQuote != null) {
                    PosCurrencyChip(
                        cartCurrency = cartCurrency,
                        onCurrencyChange = onCurrencyChange
                    )
                }
                // Dominant checkout segment; the cart icon pulses on growth.
                val cartPulse = rememberPulseScale(itemCount)
                val checkoutInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (enabled) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.18f)
                        )
                        .clickable(
                            interactionSource = checkoutInteraction,
                            indication = null,
                            enabled = enabled,
                            onClick = onCheckout
                        )
                        .animatedPress(checkoutInteraction, pressedScale = 0.95f)
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.ShoppingCart, contentDescription = null,
                            tint = if (enabled) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.6f),
                            modifier = Modifier.size(22.dp)
                                .graphicsLayer { scaleX = cartPulse; scaleY = cartPulse }
                        )
                        Spacer(Modifier.size(7.dp))
                        Text(
                            "إتمام البيع",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (enabled) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.6f)
                        )
                    }
                }
            }
        }
    }
}

/** The cart total, rolling to its new figure on every change (v3 motion). */
@Composable
private fun AnimatedCartTotal(total: Double) {
    val style = MaterialTheme.typography.headlineMedium.copy(
        fontSize = 28.sp,
        fontWeight = FontWeight.ExtraBold,
        color = MaterialTheme.colorScheme.inverseOnSurface
    )
    if (!LocalAnimationsEnabled.current) {
        Text("${Numbers.money(total)} ل.س", style = style, maxLines = 1)
        return
    }
    AnimatedContent(
        targetState = total,
        transitionSpec = {
            (fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 3 }) togetherWith
                (fadeOut(tween(120)) + slideOutVertically(tween(160)) { -it / 3 })
        },
        label = "cartTotal"
    ) { animatedTotal ->
        Text("${Numbers.money(animatedTotal)} ل.س", style = style, maxLines = 1)
    }
}

/** Mini currency toggle living inside the dark bar (ل.س / $). */
@Composable
private fun PosCurrencyChip(cartCurrency: String, onCurrencyChange: (String) -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.14f))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        listOf(Currencies.SYP to "ل.س", Currencies.USD to "$").forEach { (code, label) ->
            val selected = cartCurrency == code
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (selected) MaterialTheme.colorScheme.inverseOnSurface
                        else Color.Transparent
                    )
                    .clickable { onCurrencyChange(code) }
                    .padding(horizontal = 11.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) MaterialTheme.colorScheme.inverseSurface
                    else MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.75f)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CheckoutSheetContent(
    cart: List<CartLine>,
    total: Double,
    cartCurrency: String = Currencies.SYP,
    onCartCurrencyChange: (String) -> Unit = {},
    rateQuote: RateQuote? = null,
    customers: List<CustomerEntity>,
    selectedCustomer: CustomerEntity?,
    onSelectCustomer: (CustomerEntity?) -> Unit,
    paymentMode: String,
    onPaymentModeChange: (String) -> Unit,
    paidText: String,
    onPaidTextChange: (String) -> Unit,
    checkoutError: String?,
    busy: Boolean,
    onRemoveLine: (CartLine) -> Unit,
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
    // v1.2-dev.3 — display currency: while the cart is on $, every figure
    // in this sheet (total, line prices, paid, remaining) is DERIVED from
    // the canonical SYP values at the saved sell rate; the SYP originals
    // stay visible as secondary text so nothing is hidden by the toggle.
    val inUsd = cartCurrency == Currencies.USD && rateQuote != null
    val sellRate = rateQuote?.sellOld
    fun displayMoney(syp: Double): String =
        if (inUsd) Currency.moneyUsdFromSyp(syp, sellRate) ?: ""
        else Numbers.money(syp) + " ل.س"
    // Cents-rounded, mirroring the parent's confirm logic exactly — the
    // sheet's remaining and the stored totalCurrency can never disagree.
    val displayTotal = if (inUsd) {
        Currency.roundUsd(Currency.sypToUsd(total, sellRate) ?: 0.0)
    } else total
    val paidAmount = when (paymentMode) {
        PaymentModes.FULL -> displayTotal
        PaymentModes.PARTIAL -> Numbers.parseDecimal(paidText)
        else -> 0.0
    }
    val remaining = (displayTotal - paidAmount).coerceAtLeast(0.0)
    val remainingText = if (inUsd) Currency.moneyUsd(remaining)
    else Numbers.money(remaining) + " ل.س"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Big total header: title + the dominant figure (32sp ExtraBold).
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("إتمام البيع", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                displayMoney(total),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 30.sp, fontWeight = FontWeight.ExtraBold
                ),
                color = MaterialTheme.colorScheme.primary
            )
        }

        // Currency toggle (v1.2-dev.3): exists ONLY with a saved quote
        // (the parent passes rateQuote = null whenever the master switch
        // is off or no fetch ever succeeded — no quote, no dollar option).
        if (rateQuote != null) {
            val currencies = listOf(Currencies.SYP to "ل.س", Currencies.USD to "$ دولار")
            PosSegmentedPills(
                labels = currencies.map { it.second },
                selectedIndex = currencies.indexOfFirst { it.first == cartCurrency }.coerceAtLeast(0),
                onSelect = { index -> onCartCurrencyChange(currencies[index].first) },
                modifier = Modifier.fillMaxWidth()
            )
            if (inUsd) {
                Text(
                    "سعر الصرف (مبيع): ${Numbers.money(sellRate ?: 0.0)} ل.س/$ — " +
                        "المجموع بالليرة: ${Numbers.money(total)} ل.س",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Cart lines (compact, removable) in ONE tonal card.
        PosTonalCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                cart.forEachIndexed { index, line ->
                    if (index > 0) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            line.displayName,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "${Numbers.qty(line.quantity)} ${line.unit} × ${displayMoney(line.unitPrice)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        AnimatedIconButton(
                            onClick = { onRemoveLine(line) },
                            modifier = Modifier.size(36.dp),
                            playClick = false
                        ) {
                            Icon(
                                Icons.Filled.Delete, contentDescription = "حذف من السلة",
                                tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp)
                            )
                        }
                        Text(
                            displayMoney(line.lineTotal),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Customer selector + quick-add
        Text("الزبون", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        val customer = selectedCustomer
        if (customer != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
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
                AnimatedIconButton(
                    onClick = { onSelectCustomer(null) }, modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "إزالة الزبون")
                }
            }
        } else {
            PosSearchField(
                value = customerQuery,
                onValueChange = { customerQuery = it },
                placeholder = "ابحث عن زبون…"
            )
            if (customerResults.isNotEmpty()) {
                Column {
                    customerResults.forEach { result ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectCustomer(result); customerQuery = "" }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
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
        PosTonalPillButton(
            onClick = { showQuickAdd = true },
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Icon(Icons.Filled.PersonAdd, contentDescription = null)
            Spacer(Modifier.size(8.dp))
            Text("زبون جديد", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }

        // Payment: modes as a segmented pill group; partial/credit stay
        // disabled until a registered customer is attached (walk-in rule).
        Text("طريقة الدفع", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        val modes = listOf(
            PaymentModes.FULL to "كامل",
            PaymentModes.PARTIAL to "جزئي",
            PaymentModes.CREDIT to "آجل"
        )
        PosSegmentedPills(
            labels = modes.map { it.second },
            selectedIndex = modes.indexOfFirst { it.first == paymentMode }.coerceAtLeast(0),
            onSelect = { index -> onPaymentModeChange(modes[index].first) },
            enabledFor = { index -> modes[index].first == PaymentModes.FULL || selectedCustomer != null },
            modifier = Modifier.fillMaxWidth()
        )
        if (paymentMode == PaymentModes.PARTIAL) {
            PosFormField(
                value = paidText,
                onValueChange = { onPaidTextChange(Numbers.sanitizeDecimal(it)) },
                label = if (inUsd) "المبلغ المدفوع الآن ($)" else "المبلغ المدفوع الآن (ل.س)",
                keyboardType = KeyboardType.Decimal
            )
        }
        if (paymentMode != PaymentModes.FULL) {
            Text(
                "سيصبح دينًا: $remainingText",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.error
            )
        }
        checkoutError?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        PosPrimaryButton(
            text = "تأكيد البيع",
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

// ---------------------------------------------------------------------------
// v3 screen-local primitives (design system v3 — «quiet luxury»): tonal
// cards, pill search, tonal fields, segmented pill groups and the primary /
// tonal pill buttons, composed from MaterialTheme roles + the shared press
// spring. Kept file-local until the shared Components v3 lands.
// ---------------------------------------------------------------------------

/** Tonal card: surfaceContainerLow, 24dp radius, hairline boundary, press spring. */
@Composable
private fun PosTonalCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val colors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    )
    val elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    val border = BorderStroke(
        1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
    )
    val shape = RoundedCornerShape(24.dp)
    if (onClick != null) {
        val interaction = remember { MutableInteractionSource() }
        Card(
            modifier = modifier.animatedPress(interaction, pressedScale = 0.97f),
            shape = shape, colors = colors, elevation = elevation,
            border = border, onClick = onClick, interactionSource = interaction
        ) { content() }
    } else {
        Card(
            modifier = modifier, shape = shape, colors = colors,
            elevation = elevation, border = border
        ) { content() }
    }
}

/** SearchPill: 52dp, surfaceContainerHigh, full pill, search icon. */
@Composable
private fun PosSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        singleLine = true,
        shape = RoundedCornerShape(50),
        modifier = modifier.height(52.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent,
            errorContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    )
}

/** Tonal filled form field (56dp family) with a floating label. */
@Composable
private fun PosFormField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = keyboardType),
        modifier = modifier.fillMaxWidth(),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent,
            errorContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    )
}

/** The one dominant action: 52dp primary pill with the shared press spring. */
@Composable
private fun PosPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(52.dp).animatedPress(interaction, pressedScale = 0.96f),
        interactionSource = interaction,
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
            disabledContentColor = MaterialTheme.colorScheme.onPrimary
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

/** Tonal pill button: surfaceContainerHigh fill, onSurface content. */
@Composable
private fun PosTonalPillButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.animatedPress(interaction, pressedScale = 0.96f),
        interactionSource = interaction,
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f),
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
        content = { content() }
    )
}

/** One category pill: selected = primary fill, otherwise tonal. */
@Composable
private fun PosCategoryPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceContainerHigh
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .animatedPress(interaction, pressedScale = 0.94f)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = if (selected) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

/**
 * Segmented pill group (Expressive button-group look): a tonal track of
 * connected pills; the selected pill fills with primary. Options can be
 * individually disabled (dimmed, untappable).
 */
@Composable
private fun PosSegmentedPills(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabledFor: (Int) -> Boolean = { true }
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val optionEnabled = enabledFor(index)
            val interaction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary
                        else Color.Transparent
                    )
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        enabled = optionEnabled,
                        onClick = { onSelect(index) }
                    )
                    .animatedPress(interaction, pressedScale = 0.95f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        selected -> MaterialTheme.colorScheme.onPrimary
                        optionEnabled -> MaterialTheme.colorScheme.onSurface
                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    },
                    maxLines = 1
                )
            }
        }
    }
}
