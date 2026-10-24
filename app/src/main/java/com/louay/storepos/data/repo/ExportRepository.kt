package com.louay.storepos.data.repo

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import android.graphics.BitmapFactory
import com.louay.storepos.data.local.AppDatabase
import com.louay.storepos.data.local.InvoiceEntity
import com.louay.storepos.data.local.PaymentModes
import com.louay.storepos.data.session.SessionRepository
import com.louay.storepos.util.Numbers
import com.louay.storepos.util.XlsxCell
import com.louay.storepos.util.XlsxImage
import com.louay.storepos.util.XlsxNumFormat
import com.louay.storepos.util.XlsxSheet
import com.louay.storepos.util.XlsxWriter
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** A generated export: the cache file (for sharing) and its user-facing Downloads location. */
data class ExportedFile(val file: File, val downloadsLabel: String)

/**
 * Builds print-ready .xlsx exports for every section from the existing DAOs.
 * Files are written to filesDir/exports/, mirrored into Downloads/StorePOS via MediaStore
 * (same pattern as BackupRepository), and shared through FileProvider.
 */
class ExportRepository(
    private val context: Context,
    private val db: AppDatabase
) {

    /** المخزون: one sheet with stock levels and values at purchase price. */
    suspend fun exportInventory(): ExportedFile = withContext(Dispatchers.IO) {
        writeAndMirror("inventory_${Numbers.todayFileStamp()}.xlsx", inventorySheets())
    }

    /**
     * قالب الاستيراد (v1.11): the import format as a ready file — the exact
     * canonical headers (ImportHeaders.TEMPLATE_HEADERS, the same names the
     * stock export uses, plus «الباركود») and ONE clearly-marked example
     * row the owner deletes before filling. Written through the same
     * writer/mirror/share path as every other export.
     */
    suspend fun exportImportTemplate(): ExportedFile = withContext(Dispatchers.IO) {
        val sheet = XlsxSheet(
            name = "المنتجات",
            headers = ImportHeaders.TEMPLATE_HEADERS,
            rows = listOf(
                listOf(
                    XlsxCell.Text("مثال: سكر 1كغ — احذف هذا الصف ثم املأ منتجاتك"),
                    XlsxCell.Text("مواد غذائية"),
                    XlsxCell.Text("علبة"),
                    XlsxCell.Num(40.0, XlsxNumFormat.QTY),
                    XlsxCell.Num(8500.0, XlsxNumFormat.MONEY),
                    XlsxCell.Num(10000.0, XlsxNumFormat.MONEY),
                    XlsxCell.Text("6196039001234")
                )
            ),
            columnWidths = listOf(40.0, 16.0, 12.0, 12.0, 15.0, 15.0, 20.0)
        )
        writeAndMirror("products_import_template.xlsx", listOf(sheet))
    }

    /** Sheet builder for المخزون (stock levels and values at purchase price). */
    private suspend fun inventorySheets(): List<XlsxSheet> {
        val products = db.productDao().getAllOnce()
        val inventoryRows = db.inventoryDao().getAllOnce()
        val allVariants = db.variantDao().getAllOnce()
        val categoryName = db.categoryDao().getAllOnce().associate { it.id to it.name }
        val variantsByProduct = allVariants.groupBy { it.productId }
        // ONE shared valuation (dev.7): per-product stock + cost value are
        // sums over the product's pools — the same definition the Inventory
        // header and the Dashboard use.
        val poolsByProduct = stockPools(products, allVariants, inventoryRows)
            .groupBy { it.product.id }
        val rows = products.map { product ->
            val variants = variantsByProduct[product.id].orEmpty()
            val pools = poolsByProduct[product.id].orEmpty()
            val qty = pools.sumOf { it.quantity }
            val value = pools.sumOf { it.costValue }
            val variantsSummary = if (variants.isEmpty()) "—"
            else variants.joinToString(" • ") { v -> "${v.name}: ${Numbers.qty(v.quantity)}" }
            listOf(
                XlsxCell.Text(product.name),
                XlsxCell.Text(product.categoryId?.let { categoryName[it] } ?: "—"),
                XlsxCell.Text(product.unit),
                XlsxCell.Num(qty, XlsxNumFormat.QTY),
                XlsxCell.Num(product.purchasePrice, XlsxNumFormat.MONEY),
                XlsxCell.Num(product.sellPrice, XlsxNumFormat.MONEY),
                // dev.6: the stored USD peg base (DB v8), additive column —
                // «—» for manually priced products.
                product.usdSellPrice?.let { XlsxCell.Num(it, XlsxNumFormat.MONEY) }
                    ?: XlsxCell.Text("—"),
                XlsxCell.Num(value, XlsxNumFormat.MONEY),
                XlsxCell.Text(variantsSummary)
            )
        }
        return listOf(
            XlsxSheet(
                name = "المخزون",
                headers = listOf(
                    "المنتج", "الفئة", "الوحدة", "الكمية", "سعر الشراء", "سعر البيع",
                    "سعر البيع بالدولار", "قيمة المخزون (بسعر الشراء)", "المتغيرات (الاسم: الكمية)"
                ),
                rows = rows,
                columnWidths = listOf(34.0, 16.0, 12.0, 12.0, 15.0, 15.0, 16.0, 24.0, 44.0)
            )
        )
    }

    /** الزبائن: balances sheet + full payments ledger + debts ledger. */
    suspend fun exportCustomers(): ExportedFile = withContext(Dispatchers.IO) {
        writeAndMirror("customers_${Numbers.todayFileStamp()}.xlsx", customersSheets())
    }

    /** Sheet builder for الزبائن: balances + payments ledger + debts ledger. */
    private suspend fun customersSheets(): List<XlsxSheet> {
        val customers = db.customerDao().getAllOnce()
        val invoices = db.invoiceDao().getAllOnce()
        val payments = db.paymentDao().getAllOnce()
        val returns = db.returnDao().getAllOnce()

        val customerName = customers.associate { it.id to it.name }
        // v1.8.1: balances come from the ONE shared ledger model
        // (buildCustomerLedger) — returns are their own column (never folded
        // into «paid»), cash paid excludes the lump مرتجع credit rows, cash
        // handed back is its own column, and the balance is exported SIGNED:
        // a negative is marked «رصيد دائن لصالح الزبون», never clamped to 0.
        val invoicesByCustomer = invoices.filter { it.customerId != null }
            .groupBy { it.customerId!! }
        val paymentsByCustomer = payments.groupBy { it.customerId }
        val returnsByCustomer = returns.filter { it.customerId != null }
            .groupBy { it.customerId!! }
        val ledgerByCustomer = customers.associate { customer ->
            customer.id to buildCustomerLedger(
                invoicesByCustomer[customer.id].orEmpty(),
                paymentsByCustomer[customer.id].orEmpty(),
                returnsByCustomer[customer.id].orEmpty()
            )
        }

        val balanceSheet = XlsxSheet(
            name = "الزبائن",
            headers = listOf(
                "الاسم", "الهاتف", "إجمالي المشتريات", "إجمالي المرتجعات",
                "المدفوع نقدًا", "المردود نقدًا", "الرصيد", "حالة الرصيد"
            ),
            rows = customers.map { customer ->
                val ledger = ledgerByCustomer.getValue(customer.id)
                val status = when {
                    ledger.balance > 0.01 -> "دين على الزبون"
                    ledger.balance < -0.01 -> "رصيد دائن لصالح الزبون"
                    else -> "مسدد بالكامل"
                }
                listOf(
                    XlsxCell.Text(customer.name),
                    XlsxCell.Text(customer.phone),
                    XlsxCell.Num(ledger.totalPurchases, XlsxNumFormat.MONEY),
                    XlsxCell.Num(ledger.totalReturns, XlsxNumFormat.MONEY),
                    XlsxCell.Num(ledger.cashPaid, XlsxNumFormat.MONEY),
                    XlsxCell.Num(ledger.cashRefunded, XlsxNumFormat.MONEY),
                    XlsxCell.Num(ledger.balance, XlsxNumFormat.MONEY),
                    XlsxCell.Text(status)
                )
            },
            columnWidths = listOf(30.0, 18.0, 18.0, 18.0, 18.0, 18.0, 18.0, 24.0)
        )
        val paymentsSheet = XlsxSheet(
            name = "المدفوعات",
            headers = listOf("التاريخ", "الزبون", "المبلغ", "ملاحظات"),
            rows = payments.map { payment ->
                listOf(
                    XlsxCell.Text(Numbers.formatDateTime(payment.createdAt)),
                    XlsxCell.Text(customerName[payment.customerId] ?: "—"),
                    XlsxCell.Num(payment.amount, XlsxNumFormat.MONEY),
                    XlsxCell.Text(payment.note)
                )
            },
            columnWidths = listOf(24.0, 30.0, 16.0, 34.0)
        )
        // dev.7 audit: «الديون» exports the CURRENT shared-ledger balances
        // (only customers who still owe, at the live amount) — the frozen
        // sale-time DebtEntity.amount rows overstated debts that returns or
        // later payments had already settled.
        val debtsSheet = XlsxSheet(
            name = "الديون",
            headers = listOf("الزبون", "الرصيد المستحق الحالي"),
            rows = customers.mapNotNull { customer ->
                val balance = ledgerByCustomer.getValue(customer.id).balance
                if (balance > 0.01) {
                    listOf(
                        XlsxCell.Text(customer.name),
                        XlsxCell.Num(balance, XlsxNumFormat.MONEY)
                    )
                } else null
            },
            columnWidths = listOf(30.0, 22.0)
        )
        return listOf(balanceSheet, paymentsSheet, debtsSheet)
    }

    /** المبيعات: invoice register + line-items register. */
    suspend fun exportSales(): ExportedFile = withContext(Dispatchers.IO) {
        writeAndMirror("sales_${Numbers.todayFileStamp()}.xlsx", salesSheets())
    }

    /** Sheet builder for المبيعات: invoice register + line-items register. */
    private suspend fun salesSheets(): List<XlsxSheet> {
        val invoices = db.invoiceDao().getAllOnce()
        val items = db.invoiceItemDao().getAllOnce()
        val payments = db.paymentDao().getAllOnce()
        val returns = db.returnDao().getAllOnce()
        val serialById = invoices.associate { it.id to it.serial }
        // v1.8.1: «المتبقي» is the truthful shared-model figure (after returns
        // and FIFO-allocated later payments), not the sale-time snapshot.
        val remainingByInvoice = computeInvoiceRemainingMap(invoices, payments, returns)

        // dev.7 audit: «المدفوع» is the DERIVED display-paid (total −
        // returns − live remaining), the same figure the invoice screen,
        // PDF and thermal receipt print — the stored invoice.paid is frozen
        // at sale time and stopped footing after any later payment/return.
        // «المرتجعات» sits between them so the row visibly foots.
        val returnsByInvoice = returns.groupBy { it.invoiceId }
            .mapValues { entry -> entry.value.sumOf { it.total } }
        val salesSheet = XlsxSheet(
            name = "المبيعات",
            // v1.2-dev.3: three currency columns appended additively — the
            // pre-dev.3 columns keep their order and meaning; a SYP invoice
            // shows its own total as the currency total and «—» for the rate.
            headers = listOf(
                "الرقم", "التاريخ", "الزبون", "الإجمالي", "المرتجعات", "المدفوع", "المتبقي", "طريقة الدفع",
                "عملة الفاتورة", "الإجمالي بعملة الفاتورة", "سعر الصرف الملتقط (مبيع)"
            ),
            rows = invoices.map { invoice ->
                val liveRemaining = remainingByInvoice[invoice.id] ?: invoice.remaining
                val invoiceReturns = returnsByInvoice[invoice.id] ?: 0.0
                val paidDisplay = invoice.total - invoiceReturns - liveRemaining
                listOf(
                    XlsxCell.Text(invoice.serial),
                    XlsxCell.Text(Numbers.formatDateTime(invoice.createdAt)),
                    XlsxCell.Text(invoice.customerName),
                    XlsxCell.Num(invoice.total, XlsxNumFormat.MONEY),
                    XlsxCell.Num(invoiceReturns, XlsxNumFormat.MONEY),
                    XlsxCell.Num(paidDisplay, XlsxNumFormat.MONEY),
                    XlsxCell.Num(liveRemaining, XlsxNumFormat.MONEY),
                    XlsxCell.Text(PaymentModes.label(invoice.paymentMode)),
                    XlsxCell.Text(invoice.currency),
                    XlsxCell.Num(invoice.totalCurrency ?: invoice.total, XlsxNumFormat.MONEY),
                    if (invoice.rateSellOld != null) {
                        XlsxCell.Num(invoice.rateSellOld, XlsxNumFormat.MONEY)
                    } else {
                        XlsxCell.Text("—")
                    }
                )
            },
            columnWidths = listOf(16.0, 24.0, 28.0, 15.0, 15.0, 15.0, 15.0, 16.0, 14.0, 20.0, 22.0)
        )
        val itemsSheet = XlsxSheet(
            name = "بنود المبيعات",
            headers = listOf("الفاتورة", "المنتج", "الوحدة", "الكمية", "سعر الوحدة", "المجموع"),
            rows = items.map { item ->
                listOf(
                    XlsxCell.Text(serialById[item.invoiceId] ?: "—"),
                    XlsxCell.Text(item.displayName),
                    XlsxCell.Text(item.unit),
                    XlsxCell.Num(item.quantity, XlsxNumFormat.QTY),
                    XlsxCell.Num(item.unitPrice, XlsxNumFormat.MONEY),
                    XlsxCell.Num(item.lineTotal, XlsxNumFormat.MONEY)
                )
            },
            columnWidths = listOf(16.0, 32.0, 12.0, 12.0, 15.0, 15.0)
        )
        return listOf(salesSheet, itemsSheet, returnsSheet(invoices))
    }

    /** المرتجعات sheet: one row per refund event, items summarized from its snapshots. */
    private suspend fun returnsSheet(invoices: List<InvoiceEntity>): XlsxSheet {
        val returns = db.returnDao().getAllOnce()
        val invoiceById = invoices.associateBy { it.id }
        return XlsxSheet(
            name = "المرتجعات",
            headers = listOf("التاريخ", "الفاتورة", "الزبون", "الإجمالي", "المردود نقدًا", "البنود المرجعة"),
            rows = returns.map { ret ->
                val summary = parseReturnItems(ret.itemsJson)
                    .joinToString("، ") { line -> "${line.name} × ${Numbers.qty(line.qty)}" }
                listOf(
                    XlsxCell.Text(Numbers.formatDateTime(ret.createdAt)),
                    XlsxCell.Text(invoiceById[ret.invoiceId]?.serial ?: "—"),
                    XlsxCell.Text(invoiceById[ret.invoiceId]?.customerName ?: "—"),
                    XlsxCell.Num(ret.total, XlsxNumFormat.MONEY),
                    XlsxCell.Num(ret.cashRefunded, XlsxNumFormat.MONEY),
                    XlsxCell.Text(summary)
                )
            },
            columnWidths = listOf(24.0, 16.0, 28.0, 15.0, 18.0, 60.0)
        )
    }

    /** المشتريات: purchase register + purchase line-items register (v1.2-dev.4). */
    suspend fun exportPurchases(): ExportedFile = withContext(Dispatchers.IO) {
        writeAndMirror("purchases_${Numbers.todayFileStamp()}.xlsx", purchasesSheets())
    }

    /**
     * Sheet builder for المشتريات: invoice register + line-items register,
     * mirroring the sales sheets. The stored per-invoice remaining IS the
     * supplier balance truth on the buying side (no shared ledger there),
     * and the currency columns are appended additively exactly like sales
     * (issue currency, its total, and the captured BUY rate — the rate the
     * USD costs were converted at).
     */
    private suspend fun purchasesSheets(): List<XlsxSheet> {
        val purchases = db.purchaseDao().getAllOnce()
        val items = db.purchaseItemDao().getAllOnce()
        val serialById = purchases.associate { it.id to it.serial }

        val purchasesSheet = XlsxSheet(
            name = "المشتريات",
            headers = listOf(
                "الرقم", "التاريخ", "المورّد", "الإجمالي", "المدفوع", "المتبقي للمورّد", "طريقة الدفع",
                "عملة الفاتورة", "الإجمالي بعملة الفاتورة", "سعر الصرف الملتقط (شراء)"
            ),
            rows = purchases.map { purchase ->
                listOf(
                    XlsxCell.Text(purchase.serial),
                    XlsxCell.Text(Numbers.formatDateTime(purchase.createdAt)),
                    XlsxCell.Text(purchase.supplierName),
                    XlsxCell.Num(purchase.total, XlsxNumFormat.MONEY),
                    XlsxCell.Num(purchase.paid, XlsxNumFormat.MONEY),
                    XlsxCell.Num(purchase.remaining, XlsxNumFormat.MONEY),
                    XlsxCell.Text(PaymentModes.label(purchase.paymentMode)),
                    XlsxCell.Text(purchase.currency),
                    XlsxCell.Num(purchase.totalCurrency ?: purchase.total, XlsxNumFormat.MONEY),
                    if (purchase.rateBuyOld != null) {
                        XlsxCell.Num(purchase.rateBuyOld, XlsxNumFormat.MONEY)
                    } else {
                        XlsxCell.Text("—")
                    }
                )
            },
            columnWidths = listOf(16.0, 24.0, 28.0, 15.0, 15.0, 17.0, 16.0, 14.0, 20.0, 22.0)
        )
        val itemsSheet = XlsxSheet(
            name = "بنود المشتريات",
            headers = listOf("الفاتورة", "المنتج", "الوحدة", "الكمية", "سعر الشراء", "المجموع"),
            rows = items.map { item ->
                listOf(
                    XlsxCell.Text(serialById[item.invoiceId] ?: "—"),
                    XlsxCell.Text(item.displayName),
                    XlsxCell.Text(item.unit),
                    XlsxCell.Num(item.quantity, XlsxNumFormat.QTY),
                    XlsxCell.Num(item.unitCost, XlsxNumFormat.MONEY),
                    XlsxCell.Num(item.lineTotal, XlsxNumFormat.MONEY)
                )
            },
            columnWidths = listOf(16.0, 32.0, 12.0, 12.0, 15.0, 15.0)
        )
        return listOf(purchasesSheet, itemsSheet)
    }

    /**
     * التصدير الشامل: ONE workbook with every section — a «ملخص» headline sheet first,
     * then المخزون, الزبائن/المدفوعات/الديون, المبيعات/بنود المبيعات and (v1.2-dev.4)
     * المشتريات/بنود المشتريات (the same sheet builders the per-section exports use).
     */
    suspend fun exportAll(): ExportedFile = withContext(Dispatchers.IO) {
        val sheets = summarySheets() + inventorySheets() + customersSheets() + salesSheets() +
            purchasesSheets()
        writeAndMirror("storepos_all_${Numbers.todayFileStamp()}.xlsx", sheets)
    }

    /** «ملخص» sheet: two-column label/value headline figures from one-shot DAO reads. */
    private suspend fun summarySheets(): List<XlsxSheet> {
        val products = db.productDao().getAllOnce()
        val inventory = db.inventoryDao().getAllOnce()
        val customers = db.customerDao().getAllOnce()
        val invoices = db.invoiceDao().getAllOnce()
        val payments = db.paymentDao().getAllOnce()
        val returnsTotal = db.returnDao().sumAllOnce()

        // ONE shared valuation (dev.7): the same pools the Inventory header
        // and the Dashboard sum — variants value themselves, at their own
        // purchase prices when set.
        val stockValue = stockPools(
            products, db.variantDao().getAllOnce(), inventory
        ).sumOf { it.costValue }
        // v1.8.1 shared model (buildCustomerLedger): outstanding debts are
        // the POSITIVE side of the per-customer balances, customer credits
        // the negative side, and «paid» is cash only — the lump مرتجع credit
        // rows in payments never counted (they used to inflate this figure).
        val returns = db.returnDao().getAllOnce()
        val invoicesByCustomer = invoices.filter { it.customerId != null }
            .groupBy { it.customerId!! }
        val paymentsByCustomer = payments.groupBy { it.customerId }
        val returnsByCustomer = returns.filter { it.customerId != null }
            .groupBy { it.customerId!! }
        val ledgers = customers.map { customer ->
            buildCustomerLedger(
                invoicesByCustomer[customer.id].orEmpty(),
                paymentsByCustomer[customer.id].orEmpty(),
                returnsByCustomer[customer.id].orEmpty()
            )
        }
        val outstanding = ledgers.sumOf { it.debtAmount }
        val customerCredits = ledgers.sumOf { it.creditAmount }
        // dev.7 audit: «المدفوع نقدًا» must include WALK-IN cash — ledgers
        // only cover registered customers, and a walk-in's paid lives solely
        // in invoices.paid (checkout writes no payment row for them).
        val cashCollected = ledgers.sumOf { it.cashPaid } +
            invoices.filter { it.customerId == null }.sumOf { it.paid }

        fun row(label: String, value: XlsxCell) = listOf(XlsxCell.Text(label), value)
        val summaryRows = mutableListOf(
            row("تاريخ التقرير", XlsxCell.Text(Numbers.formatDateTime(System.currentTimeMillis()))),
            row("عدد المنتجات", XlsxCell.Num(products.size.toDouble())),
            row("قيمة المخزون بسعر الشراء (ل.س)", XlsxCell.Num(stockValue, XlsxNumFormat.MONEY)),
            row("عدد الزبائن", XlsxCell.Num(customers.size.toDouble())),
            row("إجمالي الفواتير", XlsxCell.Num(invoices.size.toDouble())),
            row("إجمالي المبيعات (ل.س)", XlsxCell.Num(invoices.sumOf { it.total }, XlsxNumFormat.MONEY)),
            row("إجمالي المرتجعات (ل.س)", XlsxCell.Num(returnsTotal, XlsxNumFormat.MONEY)),
            row(
                "صافي المبيعات (ل.س)",
                XlsxCell.Num(invoices.sumOf { it.total } - returnsTotal, XlsxNumFormat.MONEY)
            ),
            row("إجمالي المدفوع نقدًا (ل.س)", XlsxCell.Num(cashCollected, XlsxNumFormat.MONEY)),
            row("الديون المستحقة الحالية (ل.س)", XlsxCell.Num(outstanding, XlsxNumFormat.MONEY))
        )
        if (customerCredits > 0.0) {
            summaryRows += row("أرصدة دائنة للزبائن (ل.س)", XlsxCell.Num(customerCredits, XlsxNumFormat.MONEY))
        }
        // v1.2-dev.4 (additive rows, appended last): the buying side's
        // headline figures — purchase count, total bought in, and what the
        // shop still owes its suppliers (Σ stored per-invoice remaining,
        // the buying side's balance truth).
        val purchases = db.purchaseDao().getAllOnce()
        summaryRows += row("عدد فواتير الشراء", XlsxCell.Num(purchases.size.toDouble()))
        summaryRows += row(
            "إجمالي المشتريات (ل.س)",
            XlsxCell.Num(purchases.sumOf { it.total }, XlsxNumFormat.MONEY)
        )
        summaryRows += row(
            "المستحق الحالي للمورّدين (ل.س)",
            XlsxCell.Num(purchases.sumOf { it.remaining }, XlsxNumFormat.MONEY)
        )
        val sheet = XlsxSheet(
            name = "ملخص",
            headers = listOf("البند", "القيمة"),
            rows = summaryRows,
            columnWidths = listOf(36.0, 24.0)
        )
        return listOf(sheet)
    }

    /** Share intent for a generated export file (FileProvider, xlsx MIME type). */
    fun shareIntent(file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    /**
     * The owner's logo as an embeddable image (v1.9): the stored PNG's bytes
     * + pixel size, or null when no logo is set / the file is unreadable —
     * in which case every workbook is EXACTLY the pre-v1.9 file.
     */
    private suspend fun logoImage(): XlsxImage? = runCatching {
        val path = SessionRepository(context).session.first().logoPath
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        XlsxImage(file.readBytes(), bounds.outWidth, bounds.outHeight)
    }.getOrNull()

    /** Writes the workbook into filesDir/exports/ and mirrors it into Downloads/StorePOS. */
    private suspend fun writeAndMirror(fileName: String, sheets: List<XlsxSheet>): ExportedFile {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        // v1.9: the logo rides at the top of each workbook's FIRST sheet.
        val logo = logoImage()
        val branded = if (logo != null && sheets.isNotEmpty()) {
            sheets.mapIndexed { index, sheet ->
                if (index == 0) sheet.copy(headerImage = logo) else sheet
            }
        } else sheets
        XlsxWriter.write(file, branded)
        val label = copyToDownloads(file, fileName)
        return ExportedFile(file, label)
    }

    /** Same MediaStore pattern as BackupRepository.exportToDownloads. */
    private fun copyToDownloads(file: File, displayName: String): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                put(
                    MediaStore.Downloads.MIME_TYPE,
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                )
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/StorePOS")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("تعذر إنشاء ملف التصدير")
            resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                ?: error("تعذر كتابة ملف التصدير")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "StorePOS"
            ).apply { mkdirs() }
            file.copyTo(File(dir, displayName), overwrite = true)
        }
        return "Downloads/StorePOS/$displayName"
    }
}
