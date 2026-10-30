package com.louay.storepos.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.louay.storepos.data.local.InvoiceWithItems
import com.louay.storepos.data.local.PaymentModes

/**
 * Thermal receipt renderer (v1.6): draws the invoice as a monochrome BITMAP at
 * the printer's roll width (384 dots = 58mm, 576 = 80mm). Arabic is rendered by
 * the Android text stack into pixels — raw ESC/POS text bytes could never shape
 * or bidi Arabic correctly on these printers, pixels always can.
 * Layout mirrors the PDF invoice's language (identity band, serial/date,
 * customer, items, totals, tafqeet, thanks footer) in thermal idiom: a black
 * band with white type, hairline dividers, two-line items.
 */
object ThermalInvoiceRenderer {

    fun render(
        data: InvoiceWithItems,
        storeName: String,
        storePhone: String,
        widthDots: Int,
        remainingOverride: Double? = null,
        logo: Bitmap? = null,
        paidOverride: Double? = null,
        returnsTotal: Double = 0.0,
        displayUnit: DisplayUnit = DisplayUnit.OLD,
        // Thmanyah faces from the caller (util.AppFonts via
        // ThermalPrinter); null keeps the platform defaults.
        // dev.6 calibration: emphasisTypeface carries the Medium file
        // (all bold paints); shopNameTypeface carries the Black file
        // and feeds the identity band's name line ONLY.
        regularTypeface: Typeface? = null,
        emphasisTypeface: Typeface? = null,
        shopNameTypeface: Typeface? = null
    ): Bitmap {
        val invoice = data.invoice
        // v1.8.1 outputs audit: «المتبقي» prints the truthful shared-ledger
        // figure the invoice screen shows — never the stale sale-time
        // snapshot. Null = no live figure (a just-issued invoice, where the
        // snapshot IS the truth). Layout is untouched: same rows, same order.
        val displayRemaining = remainingOverride ?: invoice.remaining
        // dev.7 audit: «المدفوع» is the same DERIVED figure as everywhere
        // else (total − returns − live remaining), and a returns row prints
        // when the invoice has any, so the receipt foots visibly.
        val displayPaid = paidOverride ?: invoice.paid
        val s = widthDots / 384f
        val pad = (12 * s).toInt()
        val contentW = widthDots - 2 * pad

        val black = Paint().apply { color = Color.BLACK }
        val linePaint = Paint().apply {
            color = Color.BLACK; strokeWidth = (1.6f * s).coerceAtLeast(1f)
        }
        fun textPaint(size: Float, bold: Boolean = false, white: Boolean = false) =
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (white) Color.WHITE else Color.BLACK
                textSize = size * s
                typeface = if (bold) emphasisTypeface ?: Typeface.DEFAULT_BOLD
                else regularTypeface ?: Typeface.DEFAULT
            }
        // The shop name alone keeps the Black file (dev.6 reservation).
        val storePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 30f * s
            typeface = shopNameTypeface ?: Typeface.DEFAULT_BOLD
        }
        val bandSubPaint = textPaint(19f, white = true)
        val boldPaint = textPaint(23f, bold = true)
        val bodyPaint = textPaint(22f)
        val smallPaint = textPaint(19f)
        val totalPaint = textPaint(27f, bold = true)

        // Estimate, then crop: generous per-item allowance (wrapped name + detail).
        // A logo adds its fitted height (≤170·s) plus breathing room.
        val logoAllowance = if (logo != null) 200f else 0f
        // v1.2-dev.3: a USD invoice's currency block (3 rows + divider).
        val usdAllowance = if (invoice.isUsd) 130f else 0f
        // dev.7: the returns row, when the invoice has returns.
        val returnsAllowance = if (returnsTotal > 0.0) 34f else 0f
        val estHeight = ((760f + logoAllowance + usdAllowance + returnsAllowance + data.items.size * 118f) * s)
            .toInt().coerceIn(400, 16000)
        val bitmap = Bitmap.createBitmap(widthDots, estHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        var y = 0f

        fun layoutOf(text: String, paint: TextPaint, align: Layout.Alignment, width: Int = contentW) =
            StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                .setAlignment(align)
                .setLineSpacing(0f, 1.12f)
                .build()

        fun drawWrapped(
            text: String, paint: TextPaint,
            align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
            width: Int = contentW, x: Int = pad
        ) {
            val layout = layoutOf(text, paint, align, width)
            canvas.save()
            canvas.translate(x.toFloat(), y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height.toFloat()
        }

        /** One row: [right] block flush right (Arabic labels), [left] flush left (values). */
        fun row(right: String, left: String, paint: TextPaint) {
            val rightLayout = layoutOf(right, paint, Layout.Alignment.ALIGN_NORMAL)
            val leftW = (contentW * 0.42f).toInt()
            val leftLayout = layoutOf(left, paint, Layout.Alignment.ALIGN_OPPOSITE, leftW)
            val h = maxOf(rightLayout.height, leftLayout.height)
            canvas.save(); canvas.translate(pad.toFloat(), y); rightLayout.draw(canvas); canvas.restore()
            canvas.save()
            canvas.translate((widthDots - pad - leftW).toFloat(), y)
            leftLayout.draw(canvas)
            canvas.restore()
            y += h.toFloat()
        }

        fun divider(gap: Float = 8f) {
            y += gap * s
            canvas.drawLine(pad.toFloat(), y, (widthDots - pad).toFloat(), y, linePaint)
            y += gap * s
        }

        fun gap(v: Float) { y += v * s }

        // ---- Identity band: black block, white store name / subtitle / phone ----
        val nameLayout = layoutOf(storeName, storePaint, Layout.Alignment.ALIGN_CENTER)
        val subLayout = layoutOf("فاتورة مبيعات", bandSubPaint, Layout.Alignment.ALIGN_CENTER)
        val phoneLayout = if (storePhone.isNotBlank()) {
            layoutOf(storePhone, bandSubPaint, Layout.Alignment.ALIGN_CENTER)
        } else null
        val bandH = nameLayout.height + subLayout.height + (phoneLayout?.height ?: 0) + (26 * s)
        canvas.drawRect(0f, 0f, widthDots.toFloat(), bandH, black)
        var by = 10 * s
        for (layout in listOfNotNull(nameLayout, subLayout, phoneLayout)) {
            canvas.save()
            canvas.translate(pad.toFloat(), by)
            layout.draw(canvas)
            canvas.restore()
            by += layout.height.toFloat()
        }
        y = bandH + 8 * s

        // ---- Owner logo (v1.9): centered under the identity band, fitted to
        // at most half the roll width and 170·s tall, aspect preserved. It is
        // drawn onto this same bitmap, so the printer's monochrome raster
        // threshold treats it exactly like everything else; transparent
        // areas show the receipt's white. No logo → identical layout. ----
        if (logo != null && logo.width > 0 && logo.height > 0) {
            val fit = minOf(
                (contentW * 0.5f) / logo.width,
                (170f * s) / logo.height
            ).coerceAtLeast(0.01f)
            val dstW = logo.width * fit
            val dstH = logo.height * fit
            val dstX = (widthDots - dstW) / 2f
            val logoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(
                logo, null,
                RectF(dstX, y, dstX + dstW, y + dstH),
                logoPaint
            )
            y += dstH + 8 * s
        }

        // ---- Serial / date / customer ----
        row("رقم الفاتورة:", invoice.serial, boldPaint)
        row("التاريخ:", Numbers.formatDateTime(invoice.createdAt), bodyPaint)
        drawWrapped("الزبون: ${invoice.customerName}", boldPaint)
        if (invoice.customerPhone.isNotBlank()) {
            drawWrapped("الهاتف: ${invoice.customerPhone}", bodyPaint)
        }

        // ---- Items ----
        divider()
        row("المنتج", "المجموع", boldPaint)
        divider(4f)
        data.items.forEach { item ->
            drawWrapped(item.displayName, bodyPaint)
            row(
                "${Numbers.qty(item.quantity)} ${item.unit} × ${Currency.displayNumber(item.unitPrice, displayUnit)}",
                Currency.displayNumber(item.lineTotal, displayUnit),
                smallPaint
            )
            gap(4f)
        }

        // ---- Totals + tafqeet ----
        divider()
        row("المجموع", Currency.displayMoney(invoice.total, displayUnit), bodyPaint)
        if (returnsTotal > 0.0) {
            row("مرتجعات", Currency.displayMoney(returnsTotal, displayUnit), bodyPaint)
        }
        row("المدفوع", Currency.displayMoney(displayPaid, displayUnit), bodyPaint)
        row("المتبقي", Currency.displayMoney(displayRemaining, displayUnit), bodyPaint)
        gap(4f)
        row("الإجمالي المستحق", Currency.displayMoney(invoice.total, displayUnit), totalPaint)
        row("طريقة الدفع:", PaymentModes.label(invoice.paymentMode), smallPaint)
        if (invoice.isUsd) {
            // Currency block (v1.2-dev.3), USD-issued invoices ONLY — the
            // frozen dollar total + captured sell rate; the SYP equivalent
            // is the canonical total printed above. SYP receipts unchanged.
            divider(4f)
            val usdTotal = invoice.totalCurrency
                ?: Currency.sypToUsd(invoice.total, invoice.rateSellOld)
            if (usdTotal != null) {
                row("الإجمالي بالدولار", Currency.moneyUsd(usdTotal), bodyPaint)
            }
            if (invoice.rateSellOld != null) {
                row("سعر الصرف (مبيع)", Currency.displayMoney(invoice.rateSellOld, displayUnit) + "/$", smallPaint)
            }
        }
        // v1.3: the words spell the amount on the printed (display) scale.
        val words = Tafqeet.amountWords(Currency.toDisplay(invoice.total, displayUnit))
        if (words != null) {
            gap(6f)
            drawWrapped("المبلغ بالأحرف: $words فقط لا غير", smallPaint, Layout.Alignment.ALIGN_CENTER)
        }

        // ---- Footer ----
        divider()
        drawWrapped("شكراً لتعاملكم معنا", boldPaint, Layout.Alignment.ALIGN_CENTER)
        drawWrapped(storeName, smallPaint, Layout.Alignment.ALIGN_CENTER)
        gap(26f)

        val finalHeight = y.toInt().coerceIn(1, bitmap.height)
        if (finalHeight == bitmap.height) return bitmap
        return Bitmap.createBitmap(bitmap, 0, 0, widthDots, finalHeight).also {
            if (it !== bitmap) bitmap.recycle()
        }
    }

    /** Small self-test receipt (Settings → «طباعة تجريبية»). */
    fun renderTest(
        storeName: String,
        widthDots: Int,
        regularTypeface: Typeface? = null,
        emphasisTypeface: Typeface? = null,
        shopNameTypeface: Typeface? = null
    ): Bitmap {
        val s = widthDots / 384f
        val pad = (12 * s).toInt()
        val contentW = widthDots - 2 * pad
        val height = (430 * s).toInt()
        val bitmap = Bitmap.createBitmap(widthDots, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        fun paint(size: Float, bold: Boolean = false, white: Boolean = false) =
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (white) Color.WHITE else Color.BLACK
                textSize = size * s
                typeface = if (bold) emphasisTypeface ?: Typeface.DEFAULT_BOLD
                else regularTypeface ?: Typeface.DEFAULT
            }
        // The shop name alone keeps the Black file (dev.6 reservation).
        val storePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 30f * s
            typeface = shopNameTypeface ?: Typeface.DEFAULT_BOLD
        }
        var y = 0f
        fun centered(text: String, p: TextPaint) {
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, p, contentW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER).build()
            canvas.save(); canvas.translate(pad.toFloat(), y); layout.draw(canvas); canvas.restore()
            y += layout.height.toFloat()
        }
        val black = Paint().apply { color = Color.BLACK }
        val nameLayout = StaticLayout.Builder.obtain(
            storeName, 0, storeName.length, storePaint, contentW
        ).setAlignment(Layout.Alignment.ALIGN_CENTER).build()
        val bandH = nameLayout.height + 20 * s
        canvas.drawRect(0f, 0f, widthDots.toFloat(), bandH, black)
        canvas.save(); canvas.translate(pad.toFloat(), 8 * s); nameLayout.draw(canvas); canvas.restore()
        y = bandH + 18 * s
        centered("صفحة اختبار الطباعة الحرارية", paint(24f, bold = true))
        y += 10 * s
        centered("إذا قرأت هذه السطور بوضوح فالطابعة جاهزة.", paint(20f))
        y += 10 * s
        centered(Numbers.formatDateTime(System.currentTimeMillis()), paint(19f))
        return bitmap
    }
}
