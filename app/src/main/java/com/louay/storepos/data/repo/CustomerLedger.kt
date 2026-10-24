package com.louay.storepos.data.repo

import com.louay.storepos.data.local.InvoiceEntity
import com.louay.storepos.data.local.PaymentEntity
import com.louay.storepos.data.local.ReturnEntity

/**
 * ============================================================================
 * THE shared customer-balance model (v1.8.1 accounting fix).
 *
 * Before this file existed, every surface derived a balance as
 * (Σ invoice totals) − (Σ payments) CLAMPED at 0, while a return posted ONE
 * lump credit «payment» of its full value — so a return silently inflated
 * «إجمالي المدفوع», a genuine customer credit (overpayment) was clamped
 * away, and an invoice row kept quoting its sale-time remaining forever.
 *
 * The single formula every surface now uses (CustomerDetail, Dashboard,
 * invoice rows everywhere, Excel export — and verbatim in SQL in
 * [com.louay.storepos.data.local.PaymentDao.observeCustomerBalances]):
 *
 *   الرصيد = إجمالي الفواتير − إجمالي المرتجعات − المدفوع نقدًا + المردود نقدًا
 *
 * • المدفوع نقدًا = cash payments ONLY (sale-time payments + debt payments).
 *   The lump «مرتجع» credit row a return posts into the payments table is a
 *   bookkeeping note kept for history — it is NEVER cash and NEVER counted.
 * • المرتجعات = Σ returns.total for the customer (the returns table).
 * • المردود نقدًا = Σ returns.cashRefunded — the B half of the return split,
 *   persisted on the returns row since DB v4. Legacy returns (pre-v1.8.1)
 *   have cashRefunded = 0: they land on the visible-credit branch, never
 *   double-counted (their lump row is excluded from cash) and never hidden
 *   (the balance goes truthfully negative and displays as customer credit).
 * • NO CLAMPING: a negative balance is a real state — the shop owes the
 *   customer — and surfaces display it as «رصيد دائن لصالح الزبون».
 * ============================================================================
 */

/**
 * Note prefix of the lump credit row [SalesRepository.processReturn] posts
 * into the payments ledger for a return («مرتجع — فاتورة #INV-0001»).
 *
 * This prefix is the ONE discriminator between cash payments and return
 * credits. It is robust because payment notes are written ONLY by the app
 * itself, from fixed templates — checkout writes «دفعة عند البيع - …»,
 * debt settlement writes «تسديد دفعة», returns write this prefix — and no
 * user-facing flow lets a free-text note be entered. PaymentDao's balance
 * SQL excludes rows with `note LIKE 'مرتجع%'` using this same literal;
 * keep the two in step.
 */
const val RETURN_CREDIT_NOTE_PREFIX = "مرتجع"

/** True when this payments-table row is a return's lump credit note, not cash. */
fun PaymentEntity.isReturnCredit(): Boolean = note.startsWith(RETURN_CREDIT_NOTE_PREFIX)

/**
 * One customer's complete ledger position under the shared model.
 * [invoiceRemaining] is the DISPLAY remaining per invoice (FIFO, see
 * [buildCustomerLedger]) — each entry is already clamped at 0; any excess
 * lives here at customer level as [creditAmount], never inside an invoice.
 */
data class CustomerLedger(
    /** Σ invoice totals (المشتريات). */
    val totalPurchases: Double,
    /** Σ returns totals (المرتجعات). */
    val totalReturns: Double,
    /** Σ cash payments only — return credit rows excluded (المدفوع نقدًا). */
    val cashPaid: Double,
    /** Σ returns.cashRefunded (المردود نقدًا). */
    val cashRefunded: Double,
    /** Truthful remaining per invoice id (display-only, each ≥ 0). */
    val invoiceRemaining: Map<Long, Double>
) {
    /** Signed balance: positive = customer owes the shop; negative = shop owes the customer. */
    val balance: Double get() = totalPurchases - totalReturns - cashPaid + cashRefunded

    /** What the customer still owes (0 when in credit). */
    val debtAmount: Double get() = maxOf(0.0, balance)

    /** What the shop owes the customer (0 when in debt). */
    val creditAmount: Double get() = maxOf(0.0, -balance)

    /** Display remaining of one invoice (0 when unknown or fully settled). */
    fun remainingFor(invoiceId: Long): Double = invoiceRemaining[invoiceId] ?: 0.0
}

/**
 * Builds the ledger for ONE customer from their own rows (any order).
 *
 * Per-invoice remaining (display-only truth) — the NET model (dev.7 audit):
 *   netTotal(invoice) = invoice.total − Σ returns against this invoice
 *   pool              = cashPaid − cashRefunded   (ALL the customer's cash,
 *                        sale-time payments included — they are payment rows)
 *   allocate FIFO by invoice date: alloc_i = min(pool, netTotal_i),
 *   remaining_i = netTotal_i − alloc_i.
 * A return kept as credit shrinks its own invoice's netTotal while the cash
 * that paid for it stays in the pool, so the excess flows FIFO into LATER
 * invoices automatically — the credit is absorbed by the next invoice with
 * no separate apply-credit flow anywhere in the app. (The pre-dev.7 model
 * subtracted sale-time invoice.paid from the pool BEFORE allocating, which
 * stranded exactly that excess: the customer header said 20 owed while the
 * invoice card still said 50.) The identity Σ remaining == max(0, balance)
 * holds by construction: Σ netTotal − min(pool, Σ netTotal) ==
 * max(0, (purchases − returns) − (cashPaid − cashRefunded)).
 */
fun buildCustomerLedger(
    invoices: List<InvoiceEntity>,
    payments: List<PaymentEntity>,
    returns: List<ReturnEntity>
): CustomerLedger {
    val totalPurchases = invoices.sumOf { it.total }
    val totalReturns = returns.sumOf { it.total }
    val cashRefunded = returns.sumOf { it.cashRefunded }
    val cashPaid = payments.filterNot { it.isReturnCredit() }.sumOf { it.amount }

    // FIFO allocation of the customer's net cash over NET invoice totals,
    // oldest invoice first.
    val returnsByInvoice = returns.groupBy { it.invoiceId }
        .mapValues { entry -> entry.value.sumOf { it.total } }
    var pool = cashPaid - cashRefunded
    val remaining = LinkedHashMap<Long, Double>()
    for (invoice in invoices.sortedWith(compareBy({ it.createdAt }, { it.id }))) {
        val netTotal = maxOf(0.0, invoice.total - (returnsByInvoice[invoice.id] ?: 0.0))
        val allocated = minOf(maxOf(pool, 0.0), netTotal)
        remaining[invoice.id] = netTotal - allocated
        pool -= allocated
    }

    return CustomerLedger(
        totalPurchases = totalPurchases,
        totalReturns = totalReturns,
        cashPaid = cashPaid,
        cashRefunded = cashRefunded,
        invoiceRemaining = remaining
    )
}

/**
 * Truthful remaining for EVERY invoice (registered customers via their
 * ledgers; walk-ins as total − paid-at-sale − their returns), keyed by
 * invoice id. Used by whole-register surfaces (sales list, Excel sales
 * sheet) that show invoices of many customers at once.
 */
fun computeInvoiceRemainingMap(
    invoices: List<InvoiceEntity>,
    payments: List<PaymentEntity>,
    returns: List<ReturnEntity>
): Map<Long, Double> {
    val result = HashMap<Long, Double>()
    val paymentsByCustomer = payments.groupBy { it.customerId }
    val returnsByCustomer = returns.filter { it.customerId != null }
        .groupBy { it.customerId!! }
    invoices.filter { it.customerId != null }
        .groupBy { it.customerId!! }
        .forEach { (customerId, customerInvoices) ->
            val ledger = buildCustomerLedger(
                customerInvoices,
                paymentsByCustomer[customerId].orEmpty(),
                returnsByCustomer[customerId].orEmpty()
            )
            result.putAll(ledger.invoiceRemaining)
        }
    val returnsByInvoice = returns.groupBy { it.invoiceId }
        .mapValues { entry -> entry.value.sumOf { it.total } }
    invoices.filter { it.customerId == null }.forEach { invoice ->
        result[invoice.id] = maxOf(
            0.0,
            invoice.total - invoice.paid - (returnsByInvoice[invoice.id] ?: 0.0)
        )
    }
    return result
}

/**
 * How one refund splits for the cashier: part of it extinguishes debt the
 * customer still owes, the rest is an excess over that debt.
 */
data class ReturnSplit(val debtExtinguished: Double, val cashBack: Double)

/**
 * Decomposes a refund of [refund] against the customer's SIGNED balance
 * immediately BEFORE this return (the shared [CustomerLedger.balance] —
 * customer-level, because debt payments are customer-level money, not
 * invoice-linked):
 *   A (debtExtinguished) = min(R, max(0, balanceBefore))
 *   B (cashBack)         = R − A
 * B is what the cashier must settle at confirm time — cash in hand now
 * (persisted as returns.cashRefunded = B) or kept as customer credit
 * (cashRefunded = 0 and the balance carries −B). B can never exceed the net
 * cash the shop actually holds from this customer: total returns are
 * quantity-capped at total purchases, so R + priorReturns ≤ purchases,
 * which (expanding the balance formula) gives
 * B ≤ cashPaid − cashRefunded whenever B > 0 — the repository asserts it.
 */
fun computeReturnSplit(customerBalanceBefore: Double, refund: Double): ReturnSplit {
    val debtExtinguished = minOf(refund, maxOf(0.0, customerBalanceBefore))
    return ReturnSplit(debtExtinguished = debtExtinguished, cashBack = refund - debtExtinguished)
}
