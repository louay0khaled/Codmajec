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
import com.louay.storepos.data.local.PaymentModes
import com.louay.storepos.data.local.PurchaseWithItems

/**
 * Thermal receipt renderer for PURCHASE invoices (v1.2-dev.4) — the
 * mirror of [ThermalInvoiceRenderer] on the buying side: same thermal
 * idiom (monochrome bitmap at the roll width, black identity band, hairline
 * dividers, two-line items, tafqeet, thanks footer), with supplier meta and
 * a «فاتورة شراء» subtitle. Arabic is rendered into pixels by the Android
 * text stack, exactly like the sales receipt — raw ESC/POS bytes could
 * never shape it.
 */
object ThermalPurchaseRenderer {

    fun render(
        data: PurchaseWithItems,
        storeName: String,
        storePhone: String,
        widthDots: Int,
        logo: Bitmap? = null,
        remainingOverride: Double? = null,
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
        val purchase = data.purchase
        // DB v11: «المتبقي» prints the truthful shared-ledger figure the
        // purchase screen shows when the caller passes it; the stored
        // purchase-time value is only the fallback. «المدفوع» derives as
        // total − displayRemaining so the receipt foots, like sales.
        val displayRemaining = remainingOverride ?: purchase.remaining
        val displayPaid = if (remainingOverride != null) {
            purchase.total - displayRemaining
        } else {
            purchase.paid
        }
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

        // Estimate, then crop — same approach as the sales renderer.
        val logoAllowance = if (logo != null) 200f else 0f
        // A USD purchase's currency block (2 rows + divider).
        val usdAllowance = if (purchase.isUsd) 110f else 0f
        val estHeight = ((760f + logoAllowance + usdAllowance + data.items.size * 118f) * s)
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
        val subLayout = layoutOf("فاتورة شراء", bandSubPaint, Layout.Alignment.ALIGN_CENTER)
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

        // ---- Owner logo: centered under the band, same fit as sales ----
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

        // ---- Serial / date / supplier ----
        row("رقم فاتورة الشراء:", purchase.serial, boldPaint)
        row("التاريخ:", Numbers.formatDateTime(purchase.createdAt), bodyPaint)
        drawWrapped("المورّد: ${purchase.supplierName}", boldPaint)
        if (purchase.supplierPhone.isNotBlank()) {
            drawWrapped("الهاتف: ${purchase.supplierPhone}", bodyPaint)
        }

        // ---- Items ----
        divider()
        row("المنتج", "المجموع", boldPaint)
        divider(4f)
        data.items.forEach { item ->
            drawWrapped(item.displayName, bodyPaint)
            row(
                "${Numbers.qty(item.quantity)} ${item.unit} × ${Currency.displayNumber(item.unitCost, displayUnit)}",
                Currency.displayNumber(item.lineTotal, displayUnit),
                smallPaint
            )
            gap(4f)
        }

        // ---- Totals + tafqeet ----
        divider()
        row("المجموع", Currency.displayMoney(purchase.total, displayUnit), bodyPaint)
        row("المدفوع", Currency.displayMoney(displayPaid, displayUnit), bodyPaint)
        row("المتبقي للمورّد", Currency.displayMoney(displayRemaining, displayUnit), bodyPaint)
        gap(4f)
        row("إجمالي الشراء", Currency.displayMoney(purchase.total, displayUnit), totalPaint)
        row("طريقة الدفع:", PaymentModes.label(purchase.paymentMode), smallPaint)
        if (purchase.isUsd) {
            // Currency block, USD-issued purchases ONLY — the frozen dollar
            // total + captured BUY rate; the SYP equivalent is the
            // canonical total printed above. SYP receipts unchanged.
            divider(4f)
            val usdTotal = purchase.totalCurrency
                ?: purchase.rateBuyOld?.let { rate ->
                    if (rate > 0.0) Currency.roundUsd(purchase.total / rate) else null
                }
            if (usdTotal != null) {
                row("الإجمالي بالدولار", Currency.moneyUsd(usdTotal), bodyPaint)
            }
            if (purchase.rateBuyOld != null) {
                row("سعر الصرف (شراء)", Currency.displayMoney(purchase.rateBuyOld, displayUnit) + "/$", smallPaint)
            }
        }
        // v1.3: the words spell the amount on the printed (display) scale.
        val words = Tafqeet.amountWords(Currency.toDisplay(purchase.total, displayUnit))
        if (words != null) {
            gap(6f)
            drawWrapped("المبلغ بالأحرف: $words فقط لا غير", smallPaint, Layout.Alignment.ALIGN_CENTER)
        }

        // ---- Footer ----
        divider()
        drawWrapped("فاتورة شراء — شكراً لتعاملكم معنا", boldPaint, Layout.Alignment.ALIGN_CENTER)
        drawWrapped(storeName, smallPaint, Layout.Alignment.ALIGN_CENTER)
        gap(26f)

        val finalHeight = y.toInt().coerceIn(1, bitmap.height)
        if (finalHeight == bitmap.height) return bitmap
        return Bitmap.createBitmap(bitmap, 0, 0, widthDots, finalHeight).also {
            if (it !== bitmap) bitmap.recycle()
        }
    }
}
