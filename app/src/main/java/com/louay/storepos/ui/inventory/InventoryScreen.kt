package com.louay.storepos.ui.inventory

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.louay.storepos.AppContainer
import com.louay.storepos.data.local.ProductWithStock
import com.louay.storepos.data.local.Units
import com.louay.storepos.data.repo.ExportRepository
import com.louay.storepos.data.repo.ExportedFile
import com.louay.storepos.data.repo.StoreRepository
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.louay.storepos.ui.components.AnimatedIconButton
import com.louay.storepos.ui.components.BarcodeScannerDialog
import com.louay.storepos.ui.components.animatedPress
import com.louay.storepos.ui.components.EmptyState
import com.louay.storepos.ui.components.GradientButton
import com.louay.storepos.ui.components.PremiumCard
import com.louay.storepos.ui.components.ProductImage
import com.louay.storepos.ui.components.StatusBadge
import com.louay.storepos.ui.components.StockChip
import com.louay.storepos.ui.components.entranceRise
import com.louay.storepos.util.Numbers
import com.louay.storepos.util.SoundEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class InventorySort(val label: String) {
    LATEST("آخر إضافة"),
    NAME("الاسم أبجديًا"),
    LOWEST_QTY("الأقل كمية"),
    BEST_SELLING("الأكثر مبيعًا"),
    HIGHEST_VALUE("حسب القيمة الإجمالية")
}

class InventoryViewModel(
    storeRepository: StoreRepository,
    private val exportRepository: ExportRepository
) : ViewModel() {

    suspend fun exportInventory(): ExportedFile = exportRepository.exportInventory()

    val query = MutableStateFlow("")

    /**
     * The current quote's SELL-old rate, fed by the screen (dev.6 USD peg):
     * null whenever the USD switch is off or no quote exists. Header stats
     * and the value sort resolve pegged products through it, matching the
     * price blocks on the cards exactly.
     */
    val sellRate = MutableStateFlow<Double?>(null)

    val unitFilter = MutableStateFlow<String?>(null)
    val categoryFilter = MutableStateFlow<Long?>(null)
    val lowStockOnly = MutableStateFlow(false)
    val sort = MutableStateFlow(InventorySort.LATEST)
    val gridMode = MutableStateFlow(true)

    val allProducts: StateFlow<List<ProductWithStock>> = storeRepository.observeProductsWithStock()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Header stats strip inputs (dev.5): Σ over ALL products, unfiltered. */
    fun inventoryCostValue(): Double = allProducts.value.sumOf { it.quantity * it.purchasePrice }
    fun inventorySaleValue(): Double = allProducts.value.sumOf {
        it.quantity * com.louay.storepos.util.Currency.effectiveSellPrice(
            it.sellPrice, it.usdSellPrice, sellRate.value
        )
    }
    fun lowStockCount(): Int = allProducts.value.count { it.quantity < 5.0 }

    val categories = storeRepository.observeCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private data class Filters(
        val q: String,
        val unit: String?,
        val categoryId: Long?,
        val lowOnly: Boolean,
        val sortBy: InventorySort
    )

    private val filters = combine(query, unitFilter, categoryFilter, lowStockOnly, sort) { q, unit, cat, low, s ->
        Filters(q, unit, cat, low, s)
    }

    val products: StateFlow<List<ProductWithStock>> = combine(
        allProducts, filters, sellRate
    ) { all, f, rate ->
        var result = all
        if (f.q.isNotBlank()) {
            val qt = f.q.trim()
            result = result.filter {
                it.name.contains(qt, ignoreCase = true) ||
                    (it.barcode?.contains(qt) == true)
            }
        }
        if (f.unit != null) result = result.filter { it.unit == f.unit }
        if (f.categoryId != null) result = result.filter { it.categoryId == f.categoryId }
        if (f.lowOnly) result = result.filter { it.quantity < 5.0 }
        result = when (f.sortBy) {
            InventorySort.LATEST -> result.sortedByDescending { it.id }
            InventorySort.NAME -> result.sortedBy { it.name }
            InventorySort.LOWEST_QTY -> result.sortedBy { it.quantity }
            InventorySort.BEST_SELLING -> result.sortedByDescending { it.soldQty }
            InventorySort.HIGHEST_VALUE -> result.sortedByDescending {
                it.quantity * com.louay.storepos.util.Currency.effectiveSellPrice(
                    it.sellPrice, it.usdSellPrice, rate
                )
            }
        }
        result
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventoryScreen(
    container: AppContainer,
    onEditProduct: (Long) -> Unit,
    onAddProduct: () -> Unit,
    onManageCategories: () -> Unit,
    onImportProducts: () -> Unit,
    onCreatePurchase: () -> Unit = {}
) {
    val viewModel: InventoryViewModel = viewModel(factory = viewModelFactory {
        initializer { InventoryViewModel(container.storeRepository, container.exportRepository) }
    })
    val products by viewModel.products.collectAsStateWithLifecycle()
    val allProducts by viewModel.allProducts.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle(initialValue = emptyList())
    val query by viewModel.query.collectAsStateWithLifecycle()
    val unitFilter by viewModel.unitFilter.collectAsStateWithLifecycle()
    val categoryFilter by viewModel.categoryFilter.collectAsStateWithLifecycle()
    val lowOnly by viewModel.lowStockOnly.collectAsStateWithLifecycle()
    val sort by viewModel.sort.collectAsStateWithLifecycle()
    val gridMode by viewModel.gridMode.collectAsStateWithLifecycle()
    // v1.2-dev.3 — dual currency: the effective quote exists ONLY when the
    // master switch is on AND a rate was actually fetched; otherwise the
    // cards below render exactly the pre-dev.3 single-price layout.
    val usdEnabled by container.settingsRepository.usdEnabled
        .collectAsStateWithLifecycle(initialValue = false)
    val lastRateQuote by container.settingsRepository.lastRateQuote
        .collectAsStateWithLifecycle(initialValue = null)
    val rateQuote = if (usdEnabled) lastRateQuote else null
    // Feed the peg rate into the ViewModel (stats + value sort, dev.6).
    LaunchedEffect(rateQuote) { viewModel.sellRate.value = rateQuote?.sellOld }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    var showScanner by remember { mutableStateOf(false) }
    // Entrance animation memory (v1.7): product keys that already animated once.
    val seenProductKeys = remember { mutableSetOf<Any>() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            // dev.5 — the inventory page IS the purchases home (owner's
            // model): a stats strip, then the DOMINANT purchase-invoice
            // CTA. A purchase invoice is how products AND stock enter.
            PremiumCard(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "المنتجات",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            Numbers.int(allProducts.size),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            "قيمة التكلفة",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            Numbers.money(viewModel.inventoryCostValue()),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            "قيمة البيع",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            Numbers.money(viewModel.inventorySaleValue()),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            "منخفض",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            Numbers.int(viewModel.lowStockCount()),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (viewModel.lowStockCount() > 0) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            PremiumCard(
                onClick = {
                    container.soundManager.play(SoundEvent.CLICK)
                    onCreatePurchase()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.tertiary
                                )
                            )
                        )
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        Icons.Filled.ShoppingBag,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            "فاتورة شراء — إضافة بضاعة",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Text(
                            "منها تُعرَّف المنتجات الجديدة وتدخل الكميات للمخزون",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { viewModel.query.value = it },
                placeholder = { Text("ابحث باسم المنتج أو الباركود…") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    AnimatedIconButton(onClick = { showScanner = true }) {
                        Icon(Icons.Filled.QrCodeScanner, contentDescription = "مسح باركود")
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = unitFilter == null,
                    onClick = { viewModel.unitFilter.value = null },
                    label = { Text("كل الوحدات") }
                )
                Units.ALL.forEach { unit ->
                    FilterChip(
                        selected = unitFilter == unit,
                        onClick = { viewModel.unitFilter.value = if (unitFilter == unit) null else unit },
                        label = { Text(unit) }
                    )
                }
            }
            // Category chips + management entry (v1.6) — visible even with no
            // categories yet, since the entry point is how the owner creates them.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    item(key = "inv_cat_all") {
                        FilterChip(
                            selected = categoryFilter == null,
                            onClick = { viewModel.categoryFilter.value = null },
                            label = { Text("كل الفئات") }
                        )
                    }
                    items(categories.size, key = { index -> "cat_${categories[index].id}" }) { index ->
                        val category = categories[index]
                        FilterChip(
                            selected = categoryFilter == category.id,
                            onClick = {
                                viewModel.categoryFilter.value =
                                    if (categoryFilter == category.id) null else category.id
                            },
                            label = { Text(category.name) }
                        )
                    }
                }
                TextButton(onClick = onManageCategories) {
                    Icon(Icons.Filled.Category, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text("إدارة الفئات")
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = lowOnly,
                    onClick = { viewModel.lowStockOnly.value = !lowOnly },
                    label = { Text("كمية منخفضة (<5)") }
                )
                Spacer(Modifier.weight(1f))
                if (exporting) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                } else {
                    AnimatedIconButton(onClick = {
                        exporting = true
                        scope.launch {
                            runCatching { viewModel.exportInventory() }
                                .onSuccess { exported ->
                                    Toast.makeText(
                                        context,
                                        "تم حفظ ملف الإكسل في ${exported.downloadsLabel}",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    val intent = container.exportRepository.shareIntent(exported.file)
                                    context.startActivity(Intent.createChooser(intent, "مشاركة ملف المخزون"))
                                }
                                .onFailure {
                                    Toast.makeText(context, "فشل التصدير: ${it.message}", Toast.LENGTH_LONG).show()
                                }
                            exporting = false
                        }
                    }) {
                        Icon(Icons.Filled.FileDownload, contentDescription = "تصدير إكسل")
                    }
                }
                AnimatedIconButton(onClick = onImportProducts) {
                    Icon(Icons.Filled.FileUpload, contentDescription = "استيراد منتجات من إكسل")
                }
                Box {
                    AnimatedIconButton(onClick = { sortMenuOpen = true }) {
                        Icon(Icons.Filled.Sort, contentDescription = "ترتيب")
                    }
                    DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                        InventorySort.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label + if (option == sort) " ✓" else "") },
                                onClick = {
                                    viewModel.sort.value = option
                                    sortMenuOpen = false
                                }
                            )
                        }
                    }
                }
                AnimatedIconButton(onClick = { viewModel.gridMode.value = !gridMode }) {
                    Icon(
                        if (gridMode) Icons.Filled.ViewList else Icons.Filled.GridView,
                        contentDescription = "تبديل العرض"
                    )
                }
            }
        }

        when {
            allProducts.isEmpty() -> EmptyState(
                icon = Icons.Filled.Inventory,
                title = "المخزون فارغ",
                hint = "لم تضف أي منتج بعد. ابدأ بإضافة أول منتج إلى متجرك.",
                modifier = Modifier.weight(1f)
            )
            products.isEmpty() -> EmptyState(
                icon = Icons.Filled.SearchOff,
                title = "لا نتائج مطابقة",
                hint = "جرّب تغيير كلمة البحث أو إزالة عوامل التصفية.",
                modifier = Modifier.weight(1f)
            )
            gridMode -> LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                itemsIndexed(
                    products,
                    key = { _, p -> p.id },
                    contentType = { _, _ -> "product_card" }
                ) { index, product ->
                    ProductGridCard(
                        product,
                        rateQuote = rateQuote,
                        categoryName = categories.firstOrNull { it.id == product.categoryId }?.name,
                        modifier = Modifier.entranceRise(product.id, index, seenProductKeys)
                    ) { onEditProduct(product.id) }
                }
            }
            else -> LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                itemsIndexed(
                    products,
                    key = { _, p -> p.id },
                    contentType = { _, _ -> "product_row" }
                ) { index, product ->
                    ProductListRow(
                        product,
                        rateQuote = rateQuote,
                        categoryName = categories.firstOrNull { it.id == product.categoryId }?.name,
                        modifier = Modifier.entranceRise(product.id, index, seenProductKeys)
                    ) { onEditProduct(product.id) }
                }
            }
        }

        if (allProducts.isEmpty()) {
            GradientButton(
                text = "إضافة أول منتج",
                icon = Icons.Filled.Add,
                onClick = onAddProduct,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            )
        }
    }

        // Persistent add-product affordance (v1.8): the v1.7 screen only
        // offered the add button while the store was EMPTY — after the first
        // product there was no visible way to add another. This extended FAB
        // floats over the content, so it survives scrolling, both view modes
        // (grid/list) and any active filter/search state.
        if (allProducts.isNotEmpty()) {
            // v1.10: the FAB joins the shared press-bounce system.
            val fabInteraction = remember { MutableInteractionSource() }
            ExtendedFloatingActionButton(
                onClick = onAddProduct,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("منتج جديد") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                interactionSource = fabInteraction,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .animatedPress(fabInteraction, pressedScale = 0.94f)
            )
        }
    }

    if (showScanner) {
        BarcodeScannerDialog(
            continuous = false,
            onCode = { code -> viewModel.query.value = code },
            onDismiss = { showScanner = false }
        )
    }
}

@Composable
private fun ProductGridCard(
    product: ProductWithStock,
    rateQuote: com.louay.storepos.util.RateQuote? = null,
    categoryName: String? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    // dev.5 recomposition: image band on top, then name + category chip,
    // a stock PILL, and a triple-price block (sell dominant / cost small /
    // new-lira+USD secondary) — visibly different from dev.4's text rows.
    PremiumCard(modifier = modifier, onClick = onClick) {
        Column {
            ProductImage(
                path = product.imagePath,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(3f / 4f)
                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)),
                placeholderIcon = Icons.Filled.Image
            )
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    product.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StockChip(product.quantity, product.unit)
                    if (categoryName != null) {
                        Text(
                            categoryName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // dev.6: the dominant sell figure is the EFFECTIVE price
                    // (peg-resolved at the current rate); a pegged product's
                    // secondary line names its USD base.
                    val effectiveSell = com.louay.storepos.util.Currency.effectiveSellPrice(
                        product.sellPrice, product.usdSellPrice, rateQuote?.sellOld
                    )
                    Text(
                        "بيع ${Numbers.money(effectiveSell)} ل.س",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "شراء ${Numbers.money(product.purchasePrice)} ل.س",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val secondary = if (product.usdSellPrice != null && rateQuote != null) {
                        com.louay.storepos.util.Currency.pegSecondaryLine(
                            effectiveSell, product.usdSellPrice!!
                        )
                    } else {
                        com.louay.storepos.util.Currency.secondaryLine(
                            effectiveSell, rateQuote?.sellOld
                        )
                    }
                    secondary?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProductListRow(
    product: ProductWithStock,
    rateQuote: com.louay.storepos.util.RateQuote? = null,
    categoryName: String? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    // dev.5 recomposition: square thumb, name + category chip, stock pill,
    // and the triple-price block on the trailing side.
    PremiumCard(modifier = modifier, onClick = onClick) {
        Row(
            Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ProductImage(
                path = product.imagePath,
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(14.dp)),
                placeholderIcon = Icons.Filled.Image
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(product.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StockChip(product.quantity, product.unit)
                    if (categoryName != null) {
                        Text(
                            categoryName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                // dev.6: same peg resolution as the grid card.
                val effectiveSell = com.louay.storepos.util.Currency.effectiveSellPrice(
                    product.sellPrice, product.usdSellPrice, rateQuote?.sellOld
                )
                Text(
                    Numbers.money(effectiveSell) + " ل.س",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "شراء ${Numbers.money(product.purchasePrice)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val secondary = if (product.usdSellPrice != null && rateQuote != null) {
                    com.louay.storepos.util.Currency.pegSecondaryLine(
                        effectiveSell, product.usdSellPrice!!
                    )
                } else {
                    com.louay.storepos.util.Currency.secondaryLine(
                        effectiveSell, rateQuote?.sellOld
                    )
                }
                secondary?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
