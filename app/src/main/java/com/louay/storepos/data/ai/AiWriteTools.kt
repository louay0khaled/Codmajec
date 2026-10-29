package com.louay.storepos.data.ai

import android.content.Context
import android.net.Uri
import com.louay.storepos.data.local.AiActionEntity
import com.louay.storepos.data.local.AppDatabase
import com.louay.storepos.data.local.Currencies
import com.louay.storepos.data.local.CustomerEntity
import com.louay.storepos.data.local.PaymentModes
import com.louay.storepos.data.repo.CartLine
import com.louay.storepos.data.repo.SalesRepository
import com.louay.storepos.data.repo.StockLineKey
import com.louay.storepos.data.repo.computeReturnSplit
import com.louay.storepos.data.repo.returnedQuantities
import com.louay.storepos.data.session.SessionRepository
import com.louay.storepos.data.session.SettingsRepository
import com.louay.storepos.util.Currency
import com.louay.storepos.util.DisplayUnit
import com.louay.storepos.util.ImageStore
import com.louay.storepos.util.InvoicePdfGenerator
import com.louay.storepos.util.Numbers
import com.louay.storepos.util.ThermalPrinter
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** One human line of a confirmation card: what + its value, pre-formatted. */
data class CardLine(val label: String, val value: String)

/**
 * The confirmation card's content, built APP-SIDE from the database —
 * never from model text (spec §5): title, the item/total/payment lines,
 * and the EFFECT line («سيصبح دين «X»: …») computed from the real ledger
 * plus this action's delta.
 */
data class ActionCard(
    val title: String,
    val lines: List<CardLine>,
    val effectLine: String? = null
)

/** A validated, app-computed write proposal awaiting the owner's tap. */
sealed class Proposal {
    abstract val toolName: String
    abstract val argsJson: String
    abstract val card: ActionCard

    data class Sale(
        override val argsJson: String,
        override val card: ActionCard,
        val lines: List<CartLine>,
        val customer: CustomerEntity?,
        val paymentMode: String,
        /** SYP-canonical paid amount — consumed by checkout only for PARTIAL. */
        val paidOld: Double,
        val totalOld: Double,
        /** Live quote's buy rate for checkout's cost snapshots (null = manual costs). */
        val buyOldRate: Double?
    ) : Proposal() {
        override val toolName: String = TOOL_CREATE_SALE
    }

    data class CustomerPayment(
        override val argsJson: String,
        override val card: ActionCard,
        val customer: CustomerEntity,
        val amountOld: Double,
        val balanceBefore: Double
    ) : Proposal() {
        override val toolName: String = TOOL_RECORD_CUSTOMER_PAYMENT
    }

    data class Return(
        override val argsJson: String,
        override val card: ActionCard,
        val invoiceId: Long,
        val invoiceSerial: String,
        val quantities: Map<StockLineKey, Double>,
        val refundTotalOld: Double
    ) : Proposal() {
        override val toolName: String = TOOL_CREATE_RETURN
    }

    data class Print(
        override val argsJson: String,
        override val card: ActionCard,
        val invoiceId: Long,
        val invoiceSerial: String,
        val channel: String
    ) : Proposal() {
        override val toolName: String = TOOL_PRINT_INVOICE
    }
}

/** Dry-run verdict: a card-ready [Proposal], or a model-visible error. */
sealed class Validation {
    data class Valid(val proposal: Proposal) : Validation()

    /** Fed back as the tool's functionResponse so the MODEL asks the owner. */
    data class Invalid(val modelError: JSONObject) : Validation()
}

/** What executing a confirmed proposal produced. */
data class Execution(
    /** Arabic human outcome — the card's status line and the audit summary. */
    val summary: String,
    val relatedId: Long?,
    val reversibleJson: String?,
    /** Fed back to the model verbatim (it summarizes from these numbers only). */
    val modelResult: JSONObject,
    /** A presentation intent only the chat screen can fire (share sheet / WhatsApp). */
    val uiAction: UiAction? = null
)

/** Presentation intents the executor prepares but the screen must launch. */
sealed class UiAction {
    data class SharePdf(val file: File) : UiAction()
    data class OpenWhatsApp(val uri: Uri) : UiAction()
}

const val TOOL_CREATE_SALE = "create_sale"
const val TOOL_RECORD_CUSTOMER_PAYMENT = "record_customer_payment"
const val TOOL_CREATE_RETURN = "create_return"
const val TOOL_PRINT_INVOICE = "print_invoice"

/**
 * The AI assistant's WRITE tool layer (Wave 2, spec §4/§5): Arabic
 * function declarations, dry-run proposal validation, and executors.
 *
 * The anti-hallucination money rule is structural here: the model
 * supplies ONLY ids, quantities and the amounts the owner SAID (with
 * the denomination he said them in — "NEW"/"OLD"); every price, total
 * and canonical old-lira figure is computed in this class from the DB
 * through the SAME repository functions the screens call —
 * [SalesRepository.checkout] (the POS till), [SalesRepository
 * .recordPayment] (the customer file's «تسديد دفعة»),
 * [SalesRepository.processReturn] (the invoice return flow) and the
 * InvoiceScreen print paths ([ThermalPrinter.printInvoice] /
 * [InvoicePdfGenerator]). Nothing here writes to the DB directly
 * except the audit log itself.
 */
class AiWriteTools(
    private val appContext: Context,
    private val db: AppDatabase,
    private val salesRepository: SalesRepository,
    private val settingsRepository: SettingsRepository,
    private val sessionRepository: SessionRepository,
    private val pdfGenerator: InvoicePdfGenerator,
    private val imageStore: ImageStore
) {

    companion object {
        val WRITE_TOOLS: Set<String> = setOf(
            TOOL_CREATE_SALE, TOOL_RECORD_CUSTOMER_PAYMENT,
            TOOL_CREATE_RETURN, TOOL_PRINT_INVOICE
        )
    }

    fun isWriteTool(name: String): Boolean = name in WRITE_TOOLS

    // ------------------------------------------------------------------
    // Function declarations (mini-docs, like the read layer's)
    // ------------------------------------------------------------------

    fun declarations(): JSONArray {
        fun params(props: JSONObject, required: List<String>): JSONObject {
            val o = JSONObject().put("type", "OBJECT").put("properties", props)
            if (required.isNotEmpty()) o.put("required", JSONArray(required))
            return o
        }
        fun str(desc: String) = JSONObject().put("type", "STRING").put("description", desc)
        fun num(desc: String) = JSONObject().put("type", "NUMBER").put("description", desc)
        fun int(desc: String) = JSONObject().put("type", "INTEGER").put("description", desc)
        fun decl(name: String, desc: String, parameters: JSONObject) = JSONObject()
            .put("name", name).put("description", desc).put("parameters", parameters)
        fun currencyProp(what: String) = JSONObject()
            .put("type", "STRING")
            .put("enum", JSONArray().put("NEW").put("OLD"))
            .put(
                "description",
                "عملة $what كما نطقها صاحب المحل: NEW إن قصد الليرة الجديدة، OLD إن قصد القديمة. " +
                    "مرّر الرقم كما قاله تمامًا — التحويل إلى الليرة القديمة القانونية يتم في التطبيق، ولا تحوّل أنت."
            )
        val saleItem = JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties", JSONObject()
                    .put("productId", int("معرّف المنتج من search_products — لا تخترعه"))
                    .put("variantId", int("معرّف المتغيّر من search_products إن كان للمنتج متغيّرات (مقاس/لون) — إلزامي حينها"))
                    .put("quantity", num("الكمية المباعة بوحدة المنتج (تقبل الكسور لمنتجات الوزن مثل 2.5 كيلو)"))
            )
            .put("required", JSONArray().put("productId").put("quantity"))
        val returnItem = JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties", JSONObject()
                    .put("productId", int("معرّف المنتج كما في بنود الفاتورة (من get_invoice)"))
                    .put("variantId", int("معرّف المتغيّر إن كان البند بمتغيّر"))
                    .put("quantity", num("الكمية المراد إرجاعها — لا تتجاوز المباع ناقص المُرجع سابقًا"))
            )
            .put("required", JSONArray().put("productId").put("quantity"))

        return JSONArray()
            .put(decl(
                "create_sale",
                "يقترح بيعة جديدة (لا ينفّذها — يعرض التطبيق بطاقة تأكيد أولًا). مرّر المعرّفات والكميات فقط: " +
                    "الأسعار والمجموع يحسبهما التطبيق من قاعدة البيانات. customerId اختياري (غيابه = زبون عابر يدفع كاملًا). " +
                    "paymentType: FULL نقدًا كاملًا، CREDIT على الدين بالكامل، PARTIAL جزئي (حينها paidAmount + paidCurrency إلزاميان).",
                params(
                    JSONObject()
                        .put("customerId", int("معرّف الزبون من search_customers (اختياري — احذفه للزبون العابر)"))
                        .put("items", JSONObject()
                            .put("type", "ARRAY")
                            .put("items", saleItem)
                            .put("description", "بنود البيعة: منتج/متغيّر + كمية لكل بند"))
                        .put("paymentType", JSONObject()
                            .put("type", "STRING")
                            .put("enum", JSONArray().put("FULL").put("PARTIAL").put("CREDIT"))
                            .put("description", "طريقة الدفع: FULL كامل، PARTIAL جزئي، CREDIT آجل بالكامل"))
                        .put("paidAmount", num("المبلغ المدفوع فعلًا كما نطقه صاحب المحل (للدفع الجزئي فقط)"))
                        .put("paidCurrency", currencyProp("المبلغ المدفوع")),
                    listOf("items", "paymentType")
                )
            ))
            .put(decl(
                "record_customer_payment",
                "يقترح تسجيل دفعة تسديد دين لزبون (لا ينفّذها — بطاقة تأكيد أولًا). المبلغ كما نطقه صاحب المحل " +
                    "مع عملته (amount + currency) — التحويل يتم في التطبيق.",
                params(
                    JSONObject()
                        .put("customerId", int("معرّف الزبون من search_customers"))
                        .put("amount", num("مبلغ الدفعة كما نطقه صاحب المحل تمامًا"))
                        .put("currency", currencyProp("الدفعة")),
                    listOf("customerId", "amount", "currency")
                )
            ))
            .put(decl(
                "create_return",
                "يقترح مرتجعًا من فاتورة بيع موجودة (لا ينفّذه — بطاقة تأكيد أولًا). البنود بمعرّفاتها من " +
                    "get_invoice، والكمية لكل بند لا تتجاوز المباع ناقص ما أُرجع سابقًا (يتحقق التطبيق ويُعلمك). " +
                    "قيمة المرتجع من أسعار الفاتورة نفسها، وتقسيمها (إطفاء دين/ردّ نقدي) يحسبه التطبيق ويظهر في البطاقة.",
                params(
                    JSONObject()
                        .put("invoiceId", int("معرّف فاتورة البيع من list_invoices / get_invoice"))
                        .put("items", JSONObject()
                            .put("type", "ARRAY")
                            .put("items", returnItem)
                            .put("description", "البنود المرجعة وكمياتها")),
                    listOf("invoiceId", "items")
                )
            ))
            .put(decl(
                "print_invoice",
                "يقترح طباعة/مشاركة فاتورة بيع موجودة (لا ينفّذها — بطاقة تأكيد أولًا). channel: thermal للطابعة " +
                    "الحرارية المضبوطة، pdf لإنشاء ملف PDF وفتح مشاركته، whatsapp لفتح واتساب بملخص الفاتورة النصي.",
                params(
                    JSONObject()
                        .put("invoiceId", int("معرّف فاتورة البيع من list_invoices"))
                        .put("channel", JSONObject()
                            .put("type", "STRING")
                            .put("enum", JSONArray().put("thermal").put("pdf").put("whatsapp"))
                            .put("description", "قناة الإخراج: thermal حرارية، pdf ملف، whatsapp واتساب")),
                    listOf("invoiceId", "channel")
                )
            ))
    }

    // ------------------------------------------------------------------
    // Shared formatting / conversion helpers (the read layer's contract:
    // canonical OLD lira for arithmetic + a display string to quote).
    // ------------------------------------------------------------------

    private suspend fun displayUnit(): DisplayUnit = settingsRepository.displayUnit.first()

    private fun moneyJson(valueOld: Double, unit: DisplayUnit): JSONObject = JSONObject()
        .put("amountOldLira", Math.round(valueOld * 100.0) / 100.0)
        .put("display", Currency.displayMoney(valueOld, unit))

    /** The effective quote, gated by the USD switch exactly like the POS. */
    private suspend fun rateQuote() =
        if (settingsRepository.usdEnabled.first()) settingsRepository.lastRateQuote.first() else null

    /**
     * An amount the owner SAID, in the denomination he said it in →
     * canonical OLD lira, via the app's own [Currency.fromDisplay]
     * (NEW = the new-lira denomination, OLD = already canonical).
     * Null on an unknown denomination code.
     */
    private fun saidToOld(amount: Double, currency: String): Double? = when (currency.uppercase()) {
        "NEW" -> Currency.fromDisplay(amount, DisplayUnit.NEW)
        "OLD" -> Currency.fromDisplay(amount, DisplayUnit.OLD)
        else -> null
    }

    private fun invalid(tool: String, message: String): Validation =
        Validation.Invalid(
            JSONObject()
                .put("error", message)
                .put("tool", tool)
                .put(
                    "instruction",
                    "هذا الاقتراح لم يصل إلى بطاقة التأكيد ولم يُنفَّذ شيء. اسأل صاحب المحل " +
                        "السؤال التوضيحي المناسب أو اعرض عليه البديل المذكور، ولا تخترع قيمًا."
                )
        )

    // ------------------------------------------------------------------
    // Proposal validation (dry-run) — resolves ids, checks stock /
    // prices / returnable quantities, builds the card. Writes NOTHING.
    // ------------------------------------------------------------------

    suspend fun validate(name: String, args: JSONObject): Validation = when (name) {
        TOOL_CREATE_SALE -> validateSale(args)
        TOOL_RECORD_CUSTOMER_PAYMENT -> validateCustomerPayment(args)
        TOOL_CREATE_RETURN -> validateReturn(args)
        TOOL_PRINT_INVOICE -> validatePrint(args)
        else -> invalid(name, "أداة كتابة غير معروفة: $name")
    }

    private suspend fun validateSale(args: JSONObject): Validation {
        val unit = displayUnit()
        val itemsArr = args.optJSONArray("items")
        if (itemsArr == null || itemsArr.length() == 0) {
            return invalid(TOOL_CREATE_SALE, "الاقتراح بلا بنود — اذكر المنتجات وكمياتها.")
        }
        val customerId = if (args.has("customerId") && !args.isNull("customerId")) {
            args.optLong("customerId", 0L)
        } else null
        val customer = customerId?.let {
            db.customerDao().getById(it)
                ?: return invalid(
                    TOOL_CREATE_SALE,
                    "الزبون صاحب المعرّف $it غير موجود — ابحث بـ search_customers أولًا، واسأل صاحب المحل إن تعددت النتائج."
                )
        }
        val paymentType = args.optString("paymentType", PaymentModes.FULL).uppercase()
        if (paymentType !in setOf(PaymentModes.FULL, PaymentModes.PARTIAL, PaymentModes.CREDIT)) {
            return invalid(TOOL_CREATE_SALE, "paymentType غير صالحة: $paymentType (المسموح FULL/PARTIAL/CREDIT).")
        }
        if (customer == null && paymentType != PaymentModes.FULL) {
            return invalid(
                TOOL_CREATE_SALE,
                "بيع آجل أو جزئي يحتاج زبونًا مسجلًا (الزبون العابر يدفع كاملًا) — اسأل صاحب المحل عن اسم الزبون وابحث عنه بـ search_customers."
            )
        }

        val quote = rateQuote()
        // Merge duplicate pools exactly like the POS cart (lines keyed by
        // product+variant), resolving every id and price from the DB.
        val merged = LinkedHashMap<StockLineKey, CartLine>()
        for (i in 0 until itemsArr.length()) {
            val o = itemsArr.optJSONObject(i)
                ?: return invalid(TOOL_CREATE_SALE, "بند غير مفهوم في الاقتراح.")
            val productId = o.optLong("productId", 0L)
            val product = db.productDao().getById(productId)
                ?: return invalid(
                    TOOL_CREATE_SALE,
                    "منتج بالمعرّف $productId غير موجود — ابحث بـ search_products أولًا ولا تخترع معرّفات."
                )
            val variants = db.variantDao().getByProduct(productId)
            val variantId = if (o.has("variantId") && !o.isNull("variantId")) {
                o.optLong("variantId", 0L)
            } else null
            val variant = if (variantId != null) {
                variants.firstOrNull { it.id == variantId }
                    ?: return invalid(
                        TOOL_CREATE_SALE,
                        "المتغيّر $variantId ليس من متغيّرات «${product.name}» — خذ المتغيّرات من search_products."
                    )
            } else if (variants.isNotEmpty()) {
                return invalid(
                    TOOL_CREATE_SALE,
                    "للمنتج «${product.name}» متغيّرات (${variants.joinToString("، ") { it.name }}) — اسأل صاحب المحل أيّها يقصد ومرّر variantId."
                )
            } else null
            val qty = o.optDouble("quantity", 0.0)
            if (qty <= 0.0) {
                return invalid(TOOL_CREATE_SALE, "كمية غير صالحة للمنتج «${product.name}» — الكمية يجب أن تكون أكبر من صفر.")
            }
            // The POS price resolution (variant's own pair wins, else the
            // product's; USD peg at the live quote's sell rate).
            val price = Currency.effectiveSellPrice(product, variant, quote?.sellOld)
            if (price <= 0.0) {
                return invalid(
                    TOOL_CREATE_SALE,
                    "المنتج «${product.name}» بلا سعر بيع مضبوط — لا يمكن بيعه قبل تسعيره من شاشة المنتج في التطبيق."
                )
            }
            val key = StockLineKey(productId, variantId)
            val line = CartLine(
                productId = productId,
                productName = product.name,
                unit = product.unit,
                unitPrice = price,
                quantity = qty,
                variantId = variantId,
                variantName = variant?.name
            )
            val previous = merged[key]
            merged[key] = if (previous == null) line else previous.copy(
                quantity = previous.quantity + qty
            )
        }
        val lines = merged.values.toList()

        // Stock per pool, aggregated — the same check checkout re-runs
        // inside its transaction (this dry-run only shapes the card).
        for (line in lines) {
            val available = if (line.variantId != null) {
                db.variantDao().getById(line.variantId)?.quantity ?: 0.0
            } else {
                db.inventoryDao().getQuantity(line.productId) ?: 0.0
            }
            if (line.quantity > available + 1e-9) {
                return invalid(
                    TOOL_CREATE_SALE,
                    "الكمية المطلوبة من «${line.displayName}» (${Numbers.qty(line.quantity)}) أكبر من المتوفر " +
                        "(${Numbers.qty(available)}) — أعلم صاحب المحل واسأله إن أراد المتوفر فقط."
                )
            }
        }

        val total = lines.sumOf { it.lineTotal }
        val paidOld: Double = when (paymentType) {
            PaymentModes.FULL -> total
            PaymentModes.CREDIT -> 0.0
            else -> { // PARTIAL
                if (!args.has("paidAmount") || args.isNull("paidAmount")) {
                    return invalid(
                        TOOL_CREATE_SALE,
                        "الدفع الجزئي يحتاج المبلغ المدفوع كما نطقه صاحب المحل (paidAmount + paidCurrency)."
                    )
                }
                val said = args.optDouble("paidAmount", 0.0)
                val currency = args.optString("paidCurrency", "")
                val converted = saidToOld(said, currency)
                    ?: return invalid(
                        TOOL_CREATE_SALE,
                        "عملة المبلغ المدفوع غير مفهومة — مرّر paidCurrency بقيمة NEW (ليرة جديدة) أو OLD (قديمة)."
                    )
                if (converted <= 0.0 || converted >= total) {
                    return invalid(
                        TOOL_CREATE_SALE,
                        "المبلغ المدفوع جزئيًا يجب أن يكون أكبر من صفر وأصغر من مجموع البيعة — إن كان يساوي المجموع فاستخدم FULL."
                    )
                }
                converted
            }
        }
        val remaining = total - paidOld

        val cardLines = ArrayList<CardLine>()
        cardLines += CardLine("الزبون", customer?.name ?: SalesRepository.WALK_IN_NAME)
        for (line in lines) {
            cardLines += CardLine(
                "${line.displayName} × ${Numbers.qty(line.quantity)} ${line.unit}",
                Currency.displayMoney(line.lineTotal, unit)
            )
        }
        cardLines += CardLine("المجموع", Currency.displayMoney(total, unit))
        cardLines += CardLine(
            "الدفع", when (paymentType) {
                PaymentModes.FULL -> "نقدًا كاملًا"
                PaymentModes.CREDIT -> "على الدين بالكامل"
                else -> "جزئي — دُفع ${Currency.displayMoney(paidOld, unit)} والباقي دين ${Currency.displayMoney(remaining, unit)}"
            }
        )
        val effect = if (customer != null && remaining > 0.0) {
            val balanceBefore = salesRepository.loadCustomerLedger(customer.id).balance
            "سيصبح دين «${customer.name}»: ${Currency.displayMoney(balanceBefore + remaining, unit)}"
        } else null

        return Validation.Valid(
            Proposal.Sale(
                argsJson = args.toString(),
                card = ActionCard("بيعة جديدة", cardLines, effect),
                lines = lines,
                customer = customer,
                paymentMode = paymentType,
                paidOld = paidOld,
                totalOld = total,
                buyOldRate = quote?.buyOld
            )
        )
    }

    private suspend fun validateCustomerPayment(args: JSONObject): Validation {
        val unit = displayUnit()
        val customerId = args.optLong("customerId", 0L)
        val customer = db.customerDao().getById(customerId)
            ?: return invalid(
                TOOL_RECORD_CUSTOMER_PAYMENT,
                "الزبون صاحب المعرّف $customerId غير موجود — ابحث بـ search_customers أولًا."
            )
        val said = args.optDouble("amount", 0.0)
        if (said <= 0.0) {
            return invalid(TOOL_RECORD_CUSTOMER_PAYMENT, "مبلغ الدفعة يجب أن يكون أكبر من صفر.")
        }
        val amountOld = saidToOld(said, args.optString("currency", ""))
            ?: return invalid(
                TOOL_RECORD_CUSTOMER_PAYMENT,
                "عملة الدفعة غير مفهومة — مرّر currency بقيمة NEW (ليرة جديدة) أو OLD (قديمة) كما نطقها صاحب المحل."
            )
        val balanceBefore = salesRepository.loadCustomerLedger(customer.id).balance
        val balanceAfter = balanceBefore - amountOld
        val effect = when {
            balanceBefore <= 0.0 ->
                "لا دين عليه حاليًا — ستصبح الدفعة رصيدًا دائنًا له: ${Currency.displayMoney(amountOld - balanceBefore, unit)}"
            balanceAfter > 0.0 ->
                "دينه الآن ${Currency.displayMoney(balanceBefore, unit)} ← سيصبح ${Currency.displayMoney(balanceAfter, unit)}"
            balanceAfter < 0.0 ->
                "سيُختم دينه (${Currency.displayMoney(balanceBefore, unit)}) ويصبح له رصيد دائن ${Currency.displayMoney(-balanceAfter, unit)}"
            else ->
                "سيُختم دينه بالكامل (${Currency.displayMoney(balanceBefore, unit)})"
        }
        return Validation.Valid(
            Proposal.CustomerPayment(
                argsJson = args.toString(),
                card = ActionCard(
                    "تسديد دفعة دين",
                    listOf(
                        CardLine("الزبون", customer.name),
                        CardLine("المبلغ", Currency.displayMoney(amountOld, unit))
                    ),
                    effect
                ),
                customer = customer,
                amountOld = amountOld,
                balanceBefore = balanceBefore
            )
        )
    }

    private suspend fun validateReturn(args: JSONObject): Validation {
        val unit = displayUnit()
        val invoiceId = args.optLong("invoiceId", 0L)
        val invoice = db.invoiceDao().getById(invoiceId)
            ?: return invalid(
                TOOL_CREATE_RETURN,
                "فاتورة البيع $invoiceId غير موجودة — اعرض الفواتير بـ list_invoices أولًا."
            )
        val itemsArr = args.optJSONArray("items")
        if (itemsArr == null || itemsArr.length() == 0) {
            return invalid(TOOL_CREATE_RETURN, "الاقتراح بلا بنود — اذكر بنود المرتجع وكمياتها.")
        }
        // Returnable per pool = sold − already returned, computed with
        // the invoice screen's own helpers (returnedQuantities over the
        // invoice's returns) — processReturn re-validates the same
        // figures inside its transaction at execution time.
        val soldItems = db.invoiceItemDao().getByInvoice(invoiceId)
        val soldByKey = soldItems.groupBy { StockLineKey(it.productId, it.variantId) }
            .mapValues { entry -> entry.value.sumOf { it.quantity } }
        val snapshotByKey = soldItems.associateBy { StockLineKey(it.productId, it.variantId) }
        val alreadyReturned = returnedQuantities(db.returnDao().getByInvoice(invoiceId))

        val quantities = LinkedHashMap<StockLineKey, Double>()
        for (i in 0 until itemsArr.length()) {
            val o = itemsArr.optJSONObject(i)
                ?: return invalid(TOOL_CREATE_RETURN, "بند غير مفهوم في الاقتراح.")
            val key = StockLineKey(
                o.optLong("productId", 0L),
                if (o.has("variantId") && !o.isNull("variantId")) o.optLong("variantId", 0L) else null
            )
            val snapshot = snapshotByKey[key]
                ?: return invalid(
                    TOOL_CREATE_RETURN,
                    "بند (منتج ${key.productId}) ليس من بنود الفاتورة ${invoice.serial} — خذ البنود من get_invoice."
                )
            val qty = o.optDouble("quantity", 0.0)
            if (qty <= 0.0) {
                return invalid(TOOL_CREATE_RETURN, "كمية إرجاع غير صالحة للبند «${snapshot.displayName}».")
            }
            val returnable = (soldByKey[key] ?: 0.0) - (alreadyReturned[key] ?: 0.0)
            val mergedQty = (quantities[key] ?: 0.0) + qty
            if (mergedQty > returnable + 1e-9) {
                return invalid(
                    TOOL_CREATE_RETURN,
                    "الكمية القابلة للإرجاع من «${snapshot.displayName}» هي ${Numbers.qty(returnable)} فقط " +
                        "(بيعت ${Numbers.qty(soldByKey[key] ?: 0.0)} وأُرجع ${Numbers.qty(alreadyReturned[key] ?: 0.0)} سابقًا) — اسأل صاحب المحل."
                )
            }
            quantities[key] = mergedQty
        }

        val refundTotal = quantities.entries.sumOf { (key, qty) ->
            qty * (snapshotByKey[key]?.unitPrice ?: 0.0)
        }
        val cardLines = ArrayList<CardLine>()
        cardLines += CardLine("الفاتورة", "${invoice.serial} — ${invoice.customerName}")
        for ((key, qty) in quantities) {
            val snapshot = snapshotByKey.getValue(key)
            cardLines += CardLine(
                "${snapshot.displayName} × ${Numbers.qty(qty)} ${snapshot.unit}",
                Currency.displayMoney(qty * snapshot.unitPrice, unit)
            )
        }
        cardLines += CardLine("مجموع المرتجع", Currency.displayMoney(refundTotal, unit))
        // The split preview uses the repository's own computeReturnSplit
        // against the customer's live ledger balance — the same figures
        // processReturn will persist (execution settles the excess as
        // cash, the till's default; see execute()).
        val effect = if (invoice.customerId != null) {
            val ledgerBefore = salesRepository.loadCustomerLedger(invoice.customerId)
            val split = computeReturnSplit(ledgerBefore.balance, refundTotal)
            buildString {
                append("يطفئ دينًا بقدر ${Currency.displayMoney(split.debtExtinguished, unit)}")
                if (split.cashBack > 0.0) {
                    append(" — والباقي ${Currency.displayMoney(split.cashBack, unit)} يُردّ نقدًا للزبون")
                }
                if (split.debtExtinguished > 0.0) {
                    append(" — دينه سيصبح ${Currency.displayMoney(ledgerBefore.balance - split.debtExtinguished, unit)}")
                }
            }
        } else {
            "يُردّ المبلغ كاملًا نقدًا للزبون العابر"
        }
        return Validation.Valid(
            Proposal.Return(
                argsJson = args.toString(),
                card = ActionCard("مرتجع بيع", cardLines, effect),
                invoiceId = invoiceId,
                invoiceSerial = invoice.serial,
                quantities = quantities,
                refundTotalOld = refundTotal
            )
        )
    }

    private suspend fun validatePrint(args: JSONObject): Validation {
        val unit = displayUnit()
        val invoiceId = args.optLong("invoiceId", 0L)
        val data = salesRepository.loadInvoice(invoiceId)
            ?: return invalid(
                TOOL_PRINT_INVOICE,
                "فاتورة البيع $invoiceId غير موجودة — اعرض الفواتير بـ list_invoices أولًا."
            )
        val channel = args.optString("channel", "thermal").lowercase()
        if (channel !in setOf("thermal", "pdf", "whatsapp")) {
            return invalid(TOOL_PRINT_INVOICE, "قناة غير صالحة: $channel (المسموح thermal/pdf/whatsapp).")
        }
        if (channel == "thermal" && !settingsRepository.thermalPrinter.first().configured) {
            return invalid(
                TOOL_PRINT_INVOICE,
                "لا طابعة حرارية مضبوطة في إعدادات التطبيق — اقترح على صاحب المحل قناة pdf أو whatsapp بدلًا منها."
            )
        }
        val invoice = data.invoice
        return Validation.Valid(
            Proposal.Print(
                argsJson = args.toString(),
                card = ActionCard(
                    "طباعة فاتورة",
                    listOf(
                        CardLine("الفاتورة", "${invoice.serial} — ${invoice.customerName}"),
                        CardLine("المجموع", Currency.displayMoney(invoice.total, unit)),
                        CardLine(
                            "القناة", when (channel) {
                                "pdf" -> "ملف PDF — مشاركة"
                                "whatsapp" -> "واتساب — ملخص نصي"
                                else -> "الطابعة الحرارية"
                            }
                        )
                    ),
                    null
                ),
                invoiceId = invoiceId,
                invoiceSerial = invoice.serial,
                channel = channel
            )
        )
    }

    // ------------------------------------------------------------------
    // Execution — only ever called AFTER the owner tapped «نفّذ».
    // Every path is the screen's own repository call; failures throw
    // with an Arabic, owner-facing message.
    // ------------------------------------------------------------------

    suspend fun execute(proposal: Proposal): Execution = when (proposal) {
        is Proposal.Sale -> executeSale(proposal)
        is Proposal.CustomerPayment -> executeCustomerPayment(proposal)
        is Proposal.Return -> executeReturn(proposal)
        is Proposal.Print -> executePrint(proposal)
    }

    private suspend fun executeSale(p: Proposal.Sale): Execution {
        val unit = displayUnit()
        // THE till path: SalesRepository.checkout — the exact call
        // PosViewModel.checkout makes (SYP-canonical; the live quote's
        // buy rate rides along for cost snapshots, like the POS passes).
        val invoiceId = salesRepository.checkout(
            lines = p.lines,
            customer = p.customer,
            paymentMode = p.paymentMode,
            paidInput = p.paidOld,
            currency = Currencies.SYP,
            buyOldRate = p.buyOldRate
        )
        val invoice = db.invoiceDao().getById(invoiceId)
            ?: throw IllegalStateException("أُنشئت البيعة لكن تعذّرت قراءة فاتورتها")
        val summary = buildString {
            append("فاتورة ${invoice.serial} بمجموع ${Currency.displayMoney(invoice.total, unit)}")
            if (invoice.remaining > 0.0 && p.customer != null) {
                val balanceAfter = salesRepository.loadCustomerLedger(p.customer.id).balance
                append(" — دين «${p.customer.name}» الآن ${Currency.displayMoney(balanceAfter, unit)}")
            }
        }
        val modelResult = JSONObject()
            .put("ok", true)
            .put("invoiceId", invoiceId)
            .put("serial", invoice.serial)
            .put("total", moneyJson(invoice.total, unit))
            .put("paid", moneyJson(invoice.paid, unit))
            .put("remaining", moneyJson(invoice.remaining, unit))
        if (p.customer != null) {
            modelResult.put("customerName", p.customer.name)
            modelResult.put(
                "customerBalanceAfter",
                moneyJson(salesRepository.loadCustomerLedger(p.customer.id).balance, unit)
            )
        }
        return Execution(
            summary = summary,
            relatedId = invoiceId,
            reversibleJson = JSONObject()
                .put("kind", "sale")
                .put("invoiceId", invoiceId)
                .toString(),
            modelResult = modelResult
        )
    }

    private suspend fun executeCustomerPayment(p: Proposal.CustomerPayment): Execution {
        val unit = displayUnit()
        // The customer file's own settlement call.
        salesRepository.recordPayment(p.customer.id, p.amountOld)
        val balanceAfter = salesRepository.loadCustomerLedger(p.customer.id).balance
        val summary = "دفعة ${Currency.displayMoney(p.amountOld, unit)} من دين «${p.customer.name}»" +
            " — دينه الآن ${Currency.displayMoney(balanceAfter, unit)}"
        return Execution(
            summary = summary,
            relatedId = null,
            // recordPayment returns no row id; the undo (Wave 4) targets
            // the payment by (customer, amount, execution time) — the
            // same triple the payments ledger can match.
            reversibleJson = JSONObject()
                .put("kind", "customer_payment")
                .put("customerId", p.customer.id)
                .put("amountOld", p.amountOld)
                .put("executedAtMs", System.currentTimeMillis())
                .toString(),
            modelResult = JSONObject()
                .put("ok", true)
                .put("customerName", p.customer.name)
                .put("amount", moneyJson(p.amountOld, unit))
                .put("balanceAfter", moneyJson(balanceAfter, unit))
        )
    }

    private suspend fun executeReturn(p: Proposal.Return): Execution {
        val unit = displayUnit()
        // The invoice return flow's own call. The excess-over-debt half
        // settles as CASH — processReturn's own default and the till's
        // physical default; the card's effect line showed this split
        // before the owner confirmed.
        val returnId = salesRepository.processReturn(
            invoiceId = p.invoiceId,
            quantities = p.quantities,
            settleExcessAsCash = true
        )
        return Execution(
            summary = "مرتجع بقيمة ${Currency.displayMoney(p.refundTotalOld, unit)} من فاتورة ${p.invoiceSerial}",
            relatedId = returnId,
            reversibleJson = JSONObject()
                .put("kind", "return")
                .put("returnId", returnId)
                .put("invoiceId", p.invoiceId)
                .toString(),
            modelResult = JSONObject()
                .put("ok", true)
                .put("returnId", returnId)
                .put("invoiceSerial", p.invoiceSerial)
                .put("refundTotal", moneyJson(p.refundTotalOld, unit))
        )
    }

    private suspend fun executePrint(p: Proposal.Print): Execution {
        val unit = displayUnit()
        val data = salesRepository.loadInvoice(p.invoiceId)
            ?: throw IllegalStateException("الفاتورة غير موجودة")
        val invoice = data.invoice
        // The InvoiceScreen figures, derived identically: truthful live
        // remaining (ledger FIFO for a registered customer, else
        // total − paid − returns) and the derived display-paid
        // (total − returns − remaining) every output of that screen uses.
        val returnsTotal = salesRepository.loadReturns(p.invoiceId).sumOf { it.total }
        val remaining = if (invoice.customerId != null) {
            salesRepository.loadCustomerLedger(invoice.customerId).remainingFor(p.invoiceId)
        } else {
            maxOf(0.0, invoice.total - invoice.paid - returnsTotal)
        }
        val displayPaid = invoice.total - returnsTotal - remaining
        val session = sessionRepository.session.first()
        val logo = session.logoPath.takeIf { it.isNotBlank() }?.let { path ->
            withContext(Dispatchers.IO) { imageStore.loadLogoBitmap(path) }
        }
        return when (p.channel) {
            "pdf" -> {
                val file = withContext(Dispatchers.IO) {
                    pdfGenerator.generate(
                        data, session.storeName, session.ownerPhone,
                        remainingOverride = remaining, logo = logo,
                        paidOverride = displayPaid, returnsTotal = returnsTotal,
                        displayUnit = unit
                    )
                }
                Execution(
                    summary = "أُنشئ PDF الفاتورة ${invoice.serial} — اختر وجهة المشاركة",
                    relatedId = p.invoiceId,
                    reversibleJson = null,
                    modelResult = JSONObject()
                        .put("ok", true)
                        .put("channel", "pdf")
                        .put("serial", invoice.serial)
                        .put("note", "أُنشئ ملف PDF وفُتحت مشاركته على الشاشة."),
                    uiAction = UiAction.SharePdf(file)
                )
            }
            "whatsapp" -> {
                val uri = InvoicePdfGenerator.whatsAppSummaryUri(
                    data, session.storeName,
                    remainingOverride = remaining,
                    paidOverride = displayPaid, returnsTotal = returnsTotal,
                    displayUnit = unit
                ) ?: throw IllegalStateException("لا يوجد رقم هاتف صحيح لزبون هذه الفاتورة")
                Execution(
                    summary = "فُتح واتساب بملخص الفاتورة ${invoice.serial}",
                    relatedId = p.invoiceId,
                    reversibleJson = null,
                    modelResult = JSONObject()
                        .put("ok", true)
                        .put("channel", "whatsapp")
                        .put("serial", invoice.serial)
                        .put("note", "فُتح واتساب بملخص الفاتورة النصي على الشاشة."),
                    uiAction = UiAction.OpenWhatsApp(uri)
                )
            }
            else -> { // thermal — the InvoiceScreen thermal path verbatim
                val settings = settingsRepository.thermalPrinter.first()
                ThermalPrinter.printInvoice(
                    appContext, settings, data, session.storeName, session.ownerPhone,
                    remaining, logo = logo,
                    paidOverride = displayPaid, returnsTotal = returnsTotal,
                    displayUnit = unit
                ).getOrElse { e ->
                    throw IllegalStateException(e.message ?: "فشلت الطباعة الحرارية")
                }
                Execution(
                    summary = "طُبعت الفاتورة ${invoice.serial} على الطابعة الحرارية",
                    relatedId = p.invoiceId,
                    reversibleJson = null,
                    modelResult = JSONObject()
                        .put("ok", true)
                        .put("channel", "thermal")
                        .put("serial", invoice.serial)
                )
            }
        }
    }

    // ------------------------------------------------------------------
    // Audit log (spec §5) — one row per EXECUTED / CANCELLED / FAILED
    // decision, written by the chat ViewModel at decision time.
    // ------------------------------------------------------------------

    suspend fun logAudit(
        commandText: String,
        toolName: String,
        argsJson: String,
        status: String,
        summary: String = "",
        relatedId: Long? = null,
        reversibleJson: String? = null
    ): Long = db.aiActionDao().insert(
        AiActionEntity(
            commandText = commandText,
            toolName = toolName,
            argsJson = argsJson,
            resultSummary = summary,
            status = status,
            reversibleJson = reversibleJson,
            relatedId = relatedId
        )
    )
}
