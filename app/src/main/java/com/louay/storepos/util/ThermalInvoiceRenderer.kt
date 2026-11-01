package com.louay.storepos.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.louay.storepos.data.local.InvoiceWithItems
import com.louay.storepos.data.local.PaymentModes

/**
 * Floyd–Steinberg dithering for an owner logo on a monochrome thermal
 * roll (1.5 design round, B; shared by both thermal renderers).
 *
 * The printer pipeline thresholds every pixel at luminance 160 — a
 * hard cut that crushes a colour/grey logo's gradients into blotches.
 * Pre-dithering the logo to pure black/white dots at its exact print
 * size makes that threshold a no-op (0 → dot, 255 → blank), so smooth
 * shading survives as dot density instead of mud. Semi-transparent
 * pixels are blended over the receipt's white before dithering. The
 * returned bitmap is a fresh copy the caller owns (and recycles).
 */
internal fun ditherLogoForThermal(src: Bitmap, dstW: Int, dstH: Int): Bitmap {
    val scaled = Bitmap.createScaledBitmap(src, dstW.coerceAtLeast(1), dstH.coerceAtLeast(1), true)
    val w = scaled.width
    val h = scaled.height
    val pixels = IntArray(w * h)
    scaled.getPixels(pixels, 0, w, 0, 0, w, h)
    val gray = FloatArray(w * h)
    for (i in pixels.indices) {
        val p = pixels[i]
        val a = Color.alpha(p) / 255f
        val lum = (Color.red(p) * 299 + Color.green(p) * 587 + Color.blue(p) * 114) / 1000f
        gray[i] = (1f - a) * 255f + a * lum
    }
    val out = IntArray(w * h)
    for (y in 0 until h) {
        for (x in 0 until w) {
            val idx = y * w + x
            val old = gray[idx]
            val new = if (old < 128f) 0f else 255f
            out[idx] = if (new == 0f) Color.BLACK else Color.WHITE
            val err = old - new
            if (x + 1 < w) gray[idx + 1] += err * 7f / 16f
            if (y + 1 < h) {
                if (x > 0) gray[idx + w - 1] += err * 3f / 16f
                gray[idx + w] += err * 5f / 16f
                if (x + 1 < w) gray[idx + w + 1] += err * 1f / 16f
            }
        }
    }
    val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    result.setPixels(out, 0, w, 0, 0, w, h)
    if (scaled !== src) scaled.recycle()
    return result
}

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

        // Two-pass exact height (1.5 B): pass 1 draws onto a 1px-tall
        // probe canvas — every y advance is tracked in code, never read
        // back from the canvas — so the measured height is exact, and
        // pass 2 draws the real bitmap at exactly that height. No
        // estimate, no 16000-dot cap clipping long receipts.
        // The logo is dithered once here, at its exact print size, so
        // both passes draw the same pure black/white dots.
        val ditheredLogo = logo?.let { src ->
            if (src.width <= 0 || src.height <= 0) null
            else {
                val fit = minOf(
                    (contentW * 0.5f) / src.width,
                    (170f * s) / src.height
                ).coerceAtLeast(0.01f)
                val dstW = (src.width * fit).toInt().coerceAtLeast(1)
                val dstH = (src.height * fit).toInt().coerceAtLeast(1)
                ditherLogoForThermal(src, dstW, dstH)
            }
        }
        fun drawTo(canvas: Canvas): Float {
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

        // 1.5 B: dotted separators BETWEEN items (section dividers stay
        // solid) — the eye can tell an item boundary from a section
        // boundary at a glance on a long receipt.
        val dottedPaint = Paint().apply {
            color = Color.BLACK
            strokeWidth = (1.6f * s).coerceAtLeast(1f)
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(4f * s, 4f * s), 0f)
        }

        fun dottedDivider() {
            y += 4f * s
            canvas.drawLine(pad.toFloat(), y, (widthDots - pad).toFloat(), y, dottedPaint)
            y += 4f * s
        }

        /** Grand-total strip: white type on a solid black bar. */
        fun invertedRow(right: String, left: String, paint: TextPaint) {
            val whitePaint = TextPaint(paint).apply { color = Color.WHITE }
            val rightLayout = layoutOf(right, whitePaint, Layout.Alignment.ALIGN_NORMAL)
            val leftW = (contentW * 0.42f).toInt()
            val leftLayout = layoutOf(left, whitePaint, Layout.Alignment.ALIGN_OPPOSITE, leftW)
            val h = maxOf(rightLayout.height, leftLayout.height)
            val padV = 4f * s
            canvas.drawRect(pad.toFloat(), y, (widthDots - pad).toFloat(), y + h + padV * 2, black)
            canvas.save()
            canvas.translate(pad.toFloat(), y + padV)
            rightLayout.draw(canvas)
            canvas.restore()
            canvas.save()
            canvas.translate((widthDots - pad - leftW).toFloat(), y + padV)
            leftLayout.draw(canvas)
            canvas.restore()
            y += h + padV * 2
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

        // ---- Owner logo (v1.9, dithered 1.5 B): centered under the
        // identity band at its exact print size. It is pre-dithered to
        // pure black/white dots, so the printer's 160 luminance
        // threshold preserves its shading instead of crushing it; the
        // bitmap is drawn 1:1 with no filtering, so no dot is blurred.
        // No logo → identical layout. ----
        if (ditheredLogo != null) {
            val dstX = (widthDots - ditheredLogo.width) / 2f
            canvas.drawBitmap(
                ditheredLogo, null,
                RectF(dstX, y, dstX + ditheredLogo.width, y + ditheredLogo.height),
                null
            )
            y += ditheredLogo.height + 8 * s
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
        data.items.forEachIndexed { itemIndex, item ->
            drawWrapped(item.displayName, bodyPaint)
            row(
                "${Numbers.qty(item.quantity)} ${item.unit} × ${Currency.displayNumber(item.unitPrice, displayUnit)}",
                Currency.displayNumber(item.lineTotal, displayUnit),
                smallPaint
            )
            if (itemIndex < data.items.size - 1) dottedDivider() else gap(4f)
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
        invertedRow("الإجمالي المستحق", Currency.displayMoney(invoice.total, displayUnit), totalPaint)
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

        return y
        } // drawTo
        val probe = Bitmap.createBitmap(widthDots, 1, Bitmap.Config.ARGB_8888)
        val exactHeight = Math.ceil(drawTo(Canvas(probe)).toDouble()).toInt().coerceAtLeast(1)
        probe.recycle()
        val bitmap = Bitmap.createBitmap(widthDots, exactHeight, Bitmap.Config.ARGB_8888)
        drawTo(Canvas(bitmap))
        ditheredLogo?.recycle()
        return bitmap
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
