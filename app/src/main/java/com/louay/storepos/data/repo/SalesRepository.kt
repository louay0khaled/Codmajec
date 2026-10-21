package com.louay.storepos.data.repo

import androidx.room.withTransaction
import com.louay.storepos.data.local.AppDatabase
import com.louay.storepos.data.local.CustomerEntity
import com.louay.storepos.data.local.DebtEntity
import com.louay.storepos.data.local.InvoiceEntity
import com.louay.storepos.data.local.InvoiceItemEntity
import com.louay.storepos.data.local.InvoiceWithItems
import com.louay.storepos.data.local.PaymentEntity
import com.louay.storepos.data.local.PaymentModes
import com.louay.storepos.data.local.SettingEntity
import java.util.Locale
import kotlinx.coroutines.flow.Flow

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

/** Invoices, payments and debts — the money side of the store. */
class SalesRepository(private val db: AppDatabase) {

    private val invoiceDao = db.invoiceDao()
    private val itemDao = db.invoiceItemDao()
    private val paymentDao = db.paymentDao()
    private val debtDao = db.debtDao()
    private val inventoryDao = db.inventoryDao()
    private val settingDao = db.settingDao()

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
