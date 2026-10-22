package com.louay.storepos.data.repo

import androidx.room.withTransaction
import com.louay.storepos.data.local.AppDatabase
import com.louay.storepos.data.local.CustomerEntity
import com.louay.storepos.data.local.DebtEntity
import com.louay.storepos.data.local.InventoryEntity
import com.louay.storepos.data.local.InvoiceEntity
import com.louay.storepos.data.local.InvoiceItemEntity
import com.louay.storepos.data.local.InvoiceWithItems
import com.louay.storepos.data.local.PaymentEntity
import com.louay.storepos.data.local.PaymentModes
import com.louay.storepos.data.local.ReturnEntity
import com.louay.storepos.data.local.SettingEntity
import java.util.Locale
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

/** One cart line at checkout time (product snapshot + chosen quantity). */
data class CartLine(
    val productId: Long,
    val productName: String,
    val unit: String,
    val unitPrice: Double,
    val quantity: Double
) {
    val lineTotal: Double get() = unitPrice * quantity
}

class InsufficientStockException(val productName: String) :
    Exception("الكمية غير كافية للمنتج: $productName")

/** One refunded line, decoded from [ReturnEntity.itemsJson] ({productId, name, qty, price}). */
data class ReturnLine(
    val productId: Long,
    val name: String,
    val qty: Double,
    val price: Double
) {
    val lineTotal: Double get() = qty * price
}

/** Decodes a returns row's item snapshots; a corrupt payload degrades to no lines. */
fun parseReturnItems(itemsJson: String): List<ReturnLine> = runCatching {
    val array = JSONArray(itemsJson)
    (0 until array.length()).map { i ->
        val o = array.getJSONObject(i)
        ReturnLine(
            productId = o.getLong("productId"),
            name = o.optString("name", ""),
            qty = o.getDouble("qty"),
            price = o.getDouble("price")
        )
    }
}.getOrDefault(emptyList())

/**
 * How one refund splits for the cashier: part of it extinguishes debt the
 * customer still owes on the invoice, the rest is cash physically handed back.
 */
data class ReturnSplit(val debtExtinguished: Double, val cashBack: Double)

/**
 * Decomposes a refund of [refund] against one invoice.
 * [invoicePayments] = Σ payments.amount linked to the invoice (the sale-time
 * payments PLUS the credit notes of any prior returns); [priorReturns] = Σ of
 * earlier returns' totals on the same invoice.
 * remainingDebt = max(0, T − invoicePayments) — what the customer still owes.
 * effectivePaid  = max(0, invoicePayments − priorReturns) — net cash the shop
 * actually received for this invoice. debtExtinguished = min(R, remainingDebt)
 * and cashBack = R − debtExtinguished, which can never exceed effectivePaid:
 * total returns are quantity-capped at the invoice total, so
 * R + priorReturns ≤ T, hence R − max(0, T − invoicePayments) ≤
 * invoicePayments − priorReturns whenever the debt term binds.
 */
fun computeReturnSplit(
    invoiceTotal: Double,
    invoicePayments: Double,
    priorReturns: Double,
    refund: Double
): ReturnSplit {
    val remainingDebt = maxOf(0.0, invoiceTotal - invoicePayments)
    val debtExtinguished = minOf(refund, remainingDebt)
    return ReturnSplit(debtExtinguished = debtExtinguished, cashBack = refund - debtExtinguished)
}

/** Total returned quantity per product across a set of refund rows. */
fun returnedQuantities(returns: List<ReturnEntity>): Map<Long, Double> {
    val map = HashMap<Long, Double>()
    returns.forEach { ret ->
        parseReturnItems(ret.itemsJson).forEach { line ->
            map[line.productId] = (map[line.productId] ?: 0.0) + line.qty
        }
    }
    return map
}

/** Invoices, payments and debts — the money side of the store. */
class SalesRepository(private val db: AppDatabase) {

    private val invoiceDao = db.invoiceDao()
    private val itemDao = db.invoiceItemDao()
    private val paymentDao = db.paymentDao()
    private val debtDao = db.debtDao()
    private val inventoryDao = db.inventoryDao()
    private val settingDao = db.settingDao()
    private val returnDao = db.returnDao()
    private val productDao = db.productDao()

    fun observeInvoices(): Flow<List<InvoiceEntity>> = invoiceDao.observeAll()

    fun observeInvoicesByCustomer(customerId: Long): Flow<List<InvoiceEntity>> =
        invoiceDao.observeByCustomer(customerId)

    fun observePaymentsByCustomer(customerId: Long): Flow<List<PaymentEntity>> =
        paymentDao.observeByCustomer(customerId)

    fun observeInvoicesTotalByCustomer(customerId: Long): Flow<Double> =
        invoiceDao.observeTotalByCustomer(customerId)

    fun observePaymentsTotalByCustomer(customerId: Long): Flow<Double> =
        paymentDao.observeTotalByCustomer(customerId)

    fun observeInvoiceCountByCustomer(customerId: Long): Flow<Int> =
        invoiceDao.observeCountByCustomer(customerId)

    fun observeOutstandingTotal(): Flow<Double> = paymentDao.observeOutstandingTotal()

    suspend fun loadInvoice(invoiceId: Long): InvoiceWithItems? {
        val invoice = invoiceDao.getById(invoiceId) ?: return null
        return InvoiceWithItems(invoice, itemDao.getByInvoice(invoiceId))
    }

    fun observeReturnsByInvoice(invoiceId: Long): Flow<List<ReturnEntity>> =
        returnDao.observeByInvoice(invoiceId)

    suspend fun loadReturns(invoiceId: Long): List<ReturnEntity> =
        returnDao.getByInvoice(invoiceId)

    /** Σ payments linked to one invoice — input for the refund split shown pre-confirm. */
    suspend fun invoicePaymentsTotal(invoiceId: Long): Double =
        paymentDao.totalByInvoice(invoiceId)

    /**
     * Atomic refund against an existing invoice, all inside ONE Room transaction:
     *  (a) inserts the returns row (item snapshots as org.json),
     *  (b) restores stock for every returned line whose product still exists,
     *  (c) for a registered customer, posts the refund to the payments ledger.
     *
     * Ledger convention (mirrors checkout): every balance in the app is derived as
     * (Σ invoice totals) − (Σ payments) — see [PaymentDao.observeOutstandingTotal] and
     * CustomerDetailState.balance. A refund therefore enters payments as a POSITIVE
     * credit note of the refund total with the invoice linked: it reduces the derived
     * balance by exactly the refund, for full, partial and credit sales alike.
     * Quantities are re-validated inside the transaction against sold − already
     * returned, so two partial returns can never over-return a line.
     * The refund is also decomposed (see [computeReturnSplit]) and asserted against
     * the owner's rule: the cash-handed-back part never exceeds the net cash the
     * customer actually paid toward this invoice.
     * Returns the new returns-row id.
     */
    suspend fun processReturn(
        invoiceId: Long,
        quantitiesByProduct: Map<Long, Double>
    ): Long {
        return db.withTransaction {
            val invoice = invoiceDao.getById(invoiceId)
                ?: throw IllegalStateException("الفاتورة غير موجودة")
            val items = itemDao.getByInvoice(invoiceId)
            val soldByProduct = items.groupBy { it.productId }
                .mapValues { entry -> entry.value.sumOf { it.quantity } }
            val snapshotByProduct = items.associateBy { it.productId }
            val priorReturnRows = returnDao.getByInvoice(invoiceId)
            val alreadyReturned = returnedQuantities(priorReturnRows)
            val priorReturns = priorReturnRows.sumOf { it.total }.toDouble()

            val lines = ArrayList<ReturnLine>()
            for ((productId, qty) in quantitiesByProduct) {
                if (qty <= EPSILON) continue
                val snapshot = snapshotByProduct[productId]
                    ?: throw IllegalStateException("بند غير موجود في الفاتورة")
                val remaining = (soldByProduct[productId] ?: 0.0) -
                    (alreadyReturned[productId] ?: 0.0)
                if (qty > remaining + EPSILON) {
                    throw IllegalStateException(
                        "الكمية المرجعة أكبر من القابلة للإرجاع للمنتج: ${snapshot.productName}"
                    )
                }
                lines += ReturnLine(productId, snapshot.productName, qty, snapshot.unitPrice)
            }
            require(lines.isNotEmpty()) { "اختر منتجًا واحدًا على الأقل للإرجاع" }

            val total = Math.round(lines.sumOf { it.lineTotal })
            require(total > 0) { "مبلغ المرتجع صفر" }
            val now = System.currentTimeMillis()

            // Owner's rule, enforced before anything is written: a refund first
            // extinguishes what the customer still owes on THIS invoice; only the
            // remainder is cash handed back, and that cash part may never exceed
            // the net cash actually received for the invoice. (Provably implied
            // by the quantity caps — see computeReturnSplit — this assert is the
            // rule made executable; tripping it aborts the whole transaction.)
            if (invoice.customerId != null) {
                val invoicePayments = paymentDao.totalByInvoice(invoiceId)
                val split = computeReturnSplit(
                    invoiceTotal = invoice.total,
                    invoicePayments = invoicePayments,
                    priorReturns = priorReturns,
                    refund = total.toDouble()
                )
                val effectivePaid = maxOf(0.0, invoicePayments - priorReturns)
                if (split.cashBack > effectivePaid + 0.001) {
                    throw IllegalStateException(
                        "قيمة المرتجع النقدية (${split.cashBack}) تتجاوز ما دفعه الزبون فعليًا لهذه الفاتورة ($effectivePaid)"
                    )
                }
            }

            // (a) the returns row, with invoice-line snapshots
            val itemsJson = JSONArray().apply {
                lines.forEach { line ->
                    put(JSONObject().apply {
                        put("productId", line.productId)
                        put("name", line.name)
                        put("qty", line.qty)
                        put("price", line.price)
                    })
                }
            }.toString()
            val returnId = returnDao.insert(
                ReturnEntity(
                    invoiceId = invoiceId,
                    customerId = invoice.customerId,
                    total = total,
                    itemsJson = itemsJson,
                    createdAt = now
                )
            )

            // (b) restore stock (skip products deleted since the sale — their
            // inventory row is gone via FK cascade and must not be resurrected)
            for (line in lines) {
                if (productDao.getById(line.productId) != null) {
                    val current = inventoryDao.getQuantity(line.productId)
                    if (current == null) {
                        inventoryDao.upsert(InventoryEntity(line.productId, line.qty))
                    } else {
                        inventoryDao.setQuantity(line.productId, current + line.qty)
                    }
                }
            }

            // (c) ledger credit note for registered customers (walk-ins: none)
            val customerId = invoice.customerId
            if (customerId != null) {
                paymentDao.insert(
                    PaymentEntity(
                        customerId = customerId,
                        invoiceId = invoiceId,
                        amount = total.toDouble(),
                        createdAt = now,
                        note = "مرتجع — فاتورة #${invoice.serial}"
                    )
                )
            }
            returnId
        }
    }

    /**
     * Atomic checkout, all inside ONE Room transaction:
     * verifies stock, decrements inventory, writes the invoice (serial INV-0001…),
     * its items, the payment (when any money was paid) and the debt record (when a remainder exists).
     * Walk-in customers (customer == null) must pay in full — enforced by the UI.
     * Returns the new invoice id.
     */
    suspend fun checkout(
        lines: List<CartLine>,
        customer: CustomerEntity?,
        paymentMode: String,
        paidInput: Double
    ): Long {
        require(lines.isNotEmpty()) { "السلة فارغة" }
        return db.withTransaction {
            // 1) verify stock for every line before changing anything
            val stockSnapshot = HashMap<Long, Double>()
            for (line in lines) {
                val available = inventoryDao.getQuantity(line.productId) ?: 0.0
                if (line.quantity > available + EPSILON) {
                    throw InsufficientStockException(line.productName)
                }
                stockSnapshot[line.productId] = available
            }

            val total = lines.sumOf { it.lineTotal }
            val paid = when (paymentMode) {
                PaymentModes.FULL -> total
                PaymentModes.PARTIAL -> paidInput.coerceIn(0.0, total)
                else -> 0.0 // CREDIT
            }
            val remaining = (total - paid).coerceAtLeast(0.0)
            val now = System.currentTimeMillis()
            val serial = nextSerialLocked()

            // 2) invoice + items
            val invoiceId = invoiceDao.insert(
                InvoiceEntity(
                    serial = serial,
                    customerId = customer?.id,
                    customerName = customer?.name ?: WALK_IN_NAME,
                    customerPhone = customer?.phone ?: "",
                    total = total,
                    paid = paid,
                    remaining = remaining,
                    paymentMode = paymentMode,
                    createdAt = now
                )
            )
            itemDao.insertAll(
                lines.map { line ->
                    InvoiceItemEntity(
                        invoiceId = invoiceId,
                        productId = line.productId,
                        productName = line.productName,
                        unit = line.unit,
                        quantity = line.quantity,
                        unitPrice = line.unitPrice,
                        lineTotal = line.lineTotal
                    )
                }
            )

            // 3) decrement stock
            for (line in lines) {
                val available = stockSnapshot.getValue(line.productId)
                inventoryDao.setQuantity(line.productId, (available - line.quantity).coerceAtLeast(0.0))
                stockSnapshot[line.productId] = available - line.quantity
            }

            // 4) payment + debt ledger for registered customers
            if (customer != null) {
                if (paid > 0.0) {
                    paymentDao.insert(
                        PaymentEntity(
                            customerId = customer.id,
                            invoiceId = invoiceId,
                            amount = paid,
                            createdAt = now,
                            note = "دفعة عند البيع - $serial"
                        )
                    )
                }
                if (remaining > 0.0) {
                    debtDao.insert(
                        DebtEntity(
                            customerId = customer.id,
                            invoiceId = invoiceId,
                            amount = remaining,
                            createdAt = now
                        )
                    )
                }
            }
            invoiceId
        }
    }

    /** Records a debt-settlement payment ("تسديد دفعة") for a customer. */
    suspend fun recordPayment(customerId: Long, amount: Double) {
        require(amount > 0.0) { "المبلغ يجب أن يكون أكبر من صفر" }
        paymentDao.insert(
            PaymentEntity(customerId = customerId, invoiceId = null, amount = amount, note = "تسديد دفعة")
        )
    }

    /** Must only be called inside a transaction: reads and bumps the invoice counter in `settings`. */
    private suspend fun nextSerialLocked(): String {
        val current = settingDao.getValue(KEY_INVOICE_COUNTER)?.toIntOrNull() ?: 0
        val next = current + 1
        settingDao.put(SettingEntity(KEY_INVOICE_COUNTER, next.toString()))
        return String.format(Locale.US, "INV-%04d", next)
    }

    companion object {
        private const val KEY_INVOICE_COUNTER = "invoice_counter"
        private const val EPSILON = 1e-9
        const val WALK_IN_NAME = "زبون عابر"
    }
}
