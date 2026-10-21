package com.louay.storepos.ui.pos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.louay.storepos.data.repo.CartLine
import com.louay.storepos.data.repo.InsufficientStockException
import com.louay.storepos.data.repo.SalesRepository
import com.louay.storepos.data.repo.StoreRepository
import com.louay.storepos.ui.components.EmptyState
import com.louay.storepos.ui.components.GradientButton
import com.louay.storepos.ui.components.PremiumCard
import com.louay.storepos.ui.components.PremiumTextField
import com.louay.storepos.ui.components.StatusBadge
import com.louay.storepos.util.Numbers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PosViewModel(
    storeRepository: StoreRepository,
    private val salesRepository: SalesRepository
) : ViewModel() {

    val products: StateFlow<List<ProductWithStock>> = storeRepository.observeProductsWithStock()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val customers: StateFlow<List<CustomerEntity>> = storeRepository.observeCustomers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val cart = MutableStateFlow<List<CartLine>>(emptyList())

    fun addToCart(product: ProductWithStock, quantity: Double) {
        val current = cart.value.toMutableList()
        val index = current.indexOfFirst { it.productId == product.id }
        if (index >= 0) {
            val existing = current[index]
            current[index] = existing.copy(quantity = existing.quantity + quantity)
        } else {
            current += CartLine(
                productId = product.id,
                productName = product.name,
                unit = product.unit,
                unitPrice = product.sellPrice,
                quantity = quantity
            )
        }
        cart.value = current
    }

    fun removeLine(productId: Long) {
        cart.value = cart.value.filterNot { it.productId == productId }
    }

    fun clearCart() {
        cart.value = emptyList()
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
    val products by viewModel.products.collectAsStateWithLifecycle()
    val customers by viewModel.customers.collectAsStateWithLifecycle()
    val cart by viewModel.cart.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var productQuery by remember { mutableStateOf("") }
    var selectedProduct by remember { mutableStateOf<ProductWithStock?>(null) }
    var qtyText by remember { mutableStateOf("") }
    var qtyError by remember { mutableStateOf<String?>(null) }

    var customerQuery by remember { mutableStateOf("") }
    var selectedCustomer by remember { mutableStateOf<CustomerEntity?>(null) }

    var paymentMode by remember { mutableStateOf(PaymentModes.FULL) }
    var paidText by remember { mutableStateOf("") }
    var checkoutError by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    val total = cart.sumOf { it.lineTotal }
    val paidAmount = when (paymentMode) {
        PaymentModes.FULL -> total
        PaymentModes.PARTIAL -> Numbers.parseDecimal(paidText)
        else -> 0.0
    }
    val remaining = (total - paidAmount).coerceAtLeast(0.0)

    val productResults = remember(products, productQuery) {
        if (productQuery.isBlank()) emptyList()
        else products.filter { it.name.contains(productQuery.trim(), ignoreCase = true) }.take(6)
    }
    val customerResults = remember(customers, customerQuery) {
        if (customerQuery.isBlank()) emptyList()
        else customers.filter {
            it.name.contains(customerQuery.trim(), ignoreCase = true) || it.phone.contains(customerQuery.trim())
        }.take(5)
    }
    // Live stock of the selected product (fresh from the flow, not the stale snapshot).
    val liveProduct = selectedProduct?.let { sp -> products.firstOrNull { it.id == sp.id } ?: sp }
    val inCartQty = liveProduct?.let { p -> cart.firstOrNull { it.productId == p.id }?.quantity ?: 0.0 } ?: 0.0
    val availableNow = (liveProduct?.quantity ?: 0.0) - inCartQty
    val qtyValue = Numbers.parseDecimal(qtyText)

    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("عملية بيع جديدة", style = MaterialTheme.typography.titleLarge)

            // ---- Product picker ----
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = productQuery,
                        onValueChange = { productQuery = it },
                        placeholder = { Text("ابحث عن منتج بالاسم…") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (productResults.isNotEmpty() && liveProduct == null) {
                        LazyColumn(Modifier.heightIn(max = 220.dp)) {
                            items(productResults, key = { it.id }) { product ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(product.name, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "البيع ${Numbers.money(product.sellPrice)} ل.س • المتاح ${Numbers.qty(product.quantity)} ${product.unit}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    StatusBadge(product.quantity)
                                    IconButton(onClick = {
                                        selectedProduct = product
                                        productQuery = ""
                                        qtyText = ""
                                        qtyError = null
                                    }) {
                                        Icon(Icons.Filled.ShoppingCart, contentDescription = "اختيار")
                                    }
                                }
                            }
                        }
                    }
                    val product = liveProduct
                    if (product != null) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(product.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "سعر البيع ${Numbers.money(product.sellPrice)} ل.س • المتاح الآن ${Numbers.qty(availableNow)} ${product.unit}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { selectedProduct = null }) {
                                Icon(Icons.Filled.Delete, contentDescription = "إلغاء الاختيار")
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PremiumTextField(
                                value = qtyText,
                                onValueChange = { qtyText = Numbers.sanitizeDecimal(it); qtyError = null },
                                label = "الكمية",
                                keyboardType = KeyboardType.Decimal,
                                modifier = Modifier.weight(1f)
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "المتبقي بعد البيع: ${Numbers.qty((availableNow - qtyValue).coerceAtLeast(0.0))} ${product.unit}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    "الإجمالي الجزئي: ${Numbers.money(product.sellPrice * qtyValue)} ل.س",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        qtyError?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        }
                        GradientButton(
                            text = "أضف إلى السلة",
                            icon = Icons.Filled.ShoppingCart,
                            onClick = {
                                when {
                                    qtyValue <= 0.0 -> qtyError = "أدخل كمية صحيحة أكبر من صفر"
                                    qtyValue > availableNow + 0.0001 ->
                                        qtyError = "لا يمكن بيع كمية أكبر من المتوفر (${Numbers.qty(availableNow)} ${product.unit})"
                                    else -> {
                                        viewModel.addToCart(product, qtyValue)
                                        selectedProduct = null
                                        qtyText = ""
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // ---- Customer picker ----
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("الزبون", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    val customer = selectedCustomer
                    if (customer != null) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(" ${customer.name} — ${customer.phone}", style = MaterialTheme.typography.bodyLarge)
                            }
                            IconButton(onClick = { selectedCustomer = null }) {
                                Icon(Icons.Filled.Delete, contentDescription = "إزالة الزبون")
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = customerQuery,
                            onValueChange = { customerQuery = it },
                            placeholder = { Text("ابحث عن زبون… أو اتركه فارغًا لزبون عابر") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (customerResults.isNotEmpty()) {
                            LazyColumn(Modifier.heightIn(max = 180.dp)) {
                                items(customerResults, key = { it.id }) { result ->
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 6.dp),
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
                                        IconButton(onClick = {
                                            selectedCustomer = result
                                            customerQuery = ""
                                        }) {
                                            Icon(Icons.Filled.Person, contentDescription = "اختيار الزبون")
                                        }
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
                }
            }

            // ---- Cart ----
            PremiumCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("السلة", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (cart.isEmpty()) {
                        EmptyState(
                            icon = Icons.Filled.ShoppingCart,
                            title = "السلة فارغة",
                            hint = "اختر منتجات من الأعلى لتظهر هنا.",
                            modifier = Modifier.fillMaxWidth().height(170.dp)
                        )
                    } else {
                        cart.forEach { line ->
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(line.productName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${Numbers.qty(line.quantity)} ${line.unit} × ${Numbers.money(line.unitPrice)} = ${Numbers.money(line.lineTotal)} ل.س",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { viewModel.removeLine(line.productId) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "حذف من السلة", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("المجموع الكلي", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                Numbers.money(total) + " ل.س",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // ---- Payment ----
            if (cart.isNotEmpty()) {
                PremiumCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("طريقة الدفع", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = paymentMode == PaymentModes.FULL,
                                onClick = { paymentMode = PaymentModes.FULL },
                                label = { Text("مدفوع كاملًا") }
                            )
                            FilterChip(
                                selected = paymentMode == PaymentModes.PARTIAL,
                                onClick = { paymentMode = PaymentModes.PARTIAL },
                                label = { Text("دفع جزئي") }
                            )
                            FilterChip(
                                selected = paymentMode == PaymentModes.CREDIT,
                                onClick = { paymentMode = PaymentModes.CREDIT },
                                label = { Text("آجل") }
                            )
                        }
                        if (paymentMode == PaymentModes.PARTIAL) {
                            PremiumTextField(
                                value = paidText,
                                onValueChange = { paidText = Numbers.sanitizeDecimal(it) },
                                label = "المبلغ المدفوع الآن (ل.س)",
                                keyboardType = KeyboardType.Decimal
                            )
                        }
                        if (paymentMode != PaymentModes.FULL) {
                            Text(
                                "المتبقي كدين على الزبون: ${Numbers.money(remaining)} ل.س",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.error
                            )
                            if (selectedCustomer == null) {
                                Text(
                                    "تنبيه: الدفع الجزئي والآجل يحتاجان اختيار زبون مسجل.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        checkoutError?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        }
                        GradientButton(
                            text = "إتمام البيع وإصدار الفاتورة",
                            icon = Icons.Filled.PointOfSale,
                            enabled = !busy,
                            onClick = {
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
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            Spacer(Modifier.height(80.dp))
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 84.dp))
    }
}
