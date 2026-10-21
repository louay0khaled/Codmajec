package com.louay.storepos.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import com.louay.storepos.data.local.InvoiceWithItems
import java.io.File
import java.io.FileOutputStream

/**
 * Invoice rendering + printing (v1.1 rewrite).
 *
 * ONE renderer ([InvoiceRenderer]) draws an invoice for ANY page size in points:
 *  - the share/save PDF generator uses it at A4 (595×842),
 *  - the print adapter uses it at the printer's ACTUAL selected paper size and margins,
 *    and reports the real page count in onLayout.
 * v1 copied the A4 file verbatim to the printer — that is why printing came out wrong.
 * All numerals go through [Numbers] — English digits only, everywhere.
 */
object InvoiceRenderer {

    private const val BAND_H = 88f
    private const val TOP_GAP = 16f
    private const val META_H = 48f
    private const val TABLE_HEADER_H = 26f
    private const val ROW_H = 25f
    private const val TOTALS_H = 128f
    private const val FOOTER_RESERVE = 30f

    private const val INK = 0xFF0F1B24.toInt()
    private const val MUTED = 0xFF5A6B76.toInt()
    private const val HAIRLINE = 0xFFE2E8EE.toInt()
    private const val ZEBRA = 0xFFF0F5F2.toInt()
    private const val HEADER_BG = 0xFF263238.toInt()
    private const val TEAL = 0xFF0B7A5C.toInt()
    private const val TEAL_DEEP = 0xFF065C44.toInt()
    private const val DEBT_RED = 0xFFC62828.toInt()

    private class Slice(val from: Int, val to: Int, val totals: Boolean)

    private fun tableTop(pageIndex: Int): Float =
        BAND_H + TOP_GAP + if (pageIndex == 0) META_H else 0f

    private fun bottomLimit(pageHeight: Float, margin: Float): Float =
        pageHeight - margin - FOOTER_RESERVE

    /** Deterministic pagination shared by [pageCount] and [renderPage] — they can never disagree. */
    private fun layout(itemCount: Int, pageHeight: Float, margin: Float): List<Slice> {
        val slices = mutableListOf<Slice>()
        var from = 0
        var page = 0
        while (true) {
            val avail = bottomLimit(pageHeight, margin) - tableTop(page) - TABLE_HEADER_H
            val capacity = (avail / ROW_H).toInt().coerceAtLeast(0)
            val remaining = itemCount - from
            when {
                remaining <= 0 -> {
                    slices += Slice(from, from, totals = true)
                    break
                }
                remaining <= capacity -> {
                    if (avail - remaining * ROW_H >= TOTALS_H) {
                        slices += Slice(from, itemCount, totals = true)
                        break
                    }
                    val withTotals = ((avail - TOTALS_H) / ROW_H).toInt().coerceAtLeast(0)
                    if (withTotals in 1 until remaining) {
                        slices += Slice(from, from + withTotals, totals = false)
                        from += withTotals
                        page++
                    } else {
                        // No room for totals next to any items: fill the page, totals overflow.
                        val fill = capacity.coerceAtLeast(1)
                        slices += Slice(from, minOf(itemCount, from + fill), totals = false)
                        from += fill
                        page++
                        if (from >= itemCount) {
                            slices += Slice(from, from, totals = true)
                            break
                        }
                    }
                }
                else -> {
                    val fill = capacity.coerceAtLeast(1)
                    slices += Slice(from, from + fill, totals = false)
                    from += fill
                    page++
                }
            }
        }
        return slices
    }

    /** Total page count for the given page size — used by the print adapter's onLayout. */
    fun pageCount(
        data: InvoiceWithItems,
        pageWidth: Float,
        pageHeight: Float,
        margin: Float
    ): Int = layout(data.items.size, pageHeight, margin).size

    fun renderPage(
        canvas: Canvas,
        data: InvoiceWithItems,
        storeName: String,
        storePhone: String,
        pageIndex: Int,
        totalPages: Int,
        pageWidth: Float,
        pageHeight: Float,
        margin: Float
    ) {
        val slices = layout(data.items.size, pageHeight, margin)
        val slice = slices.getOrElse(pageIndex) { slices.last() }
        val invoice = data.invoice

        val right = pageWidth - margin
        val left = margin
        val width = right - left

        val bandPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, pageWidth, 0f, TEAL_DEEP, TEAL, Shader.TileMode.CLAMP
            )
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 24f; typeface = Typeface.DEFAULT_BOLD
        }
        val subOnBand = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 12f }
        val serialPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 15f; typeface = Typeface.DEFAULT_BOLD
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; textSize = 12.5f }
        val metaBold = Paint(metaPaint).apply { typeface = Typeface.DEFAULT_BOLD }
        val headerCell = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 11.5f; typeface = Typeface.DEFAULT_BOLD
        }
        val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; textSize = 11.5f }
        val totalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; textSize = 13f }
        val grandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEAL; textSize = 16f; typeface = Typeface.DEFAULT_BOLD
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = MUTED; textSize = 10.5f; textAlign = Paint.Align.CENTER
        }
        val pagePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MUTED; textSize = 9.5f }
        val linePaint = Paint().apply { color = HAIRLINE; strokeWidth = 1f }
        val headerPaint = Paint().apply { color = HEADER_BG }
        val zebraPaint = Paint().apply { color = ZEBRA }

        canvas.drawColor(Color.WHITE)

        // ---- Gradient header band (store identity + serial) ----
        canvas.drawRect(0f, 0f, pageWidth, BAND_H, bandPaint)
        titlePaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(storeName, right, 42f, titlePaint)
        subOnBand.textAlign = Paint.Align.RIGHT
        val phoneLine = if (storePhone.isBlank()) "فاتورة مبيعات" else "فاتورة مبيعات  •  $storePhone"
        canvas.drawText(phoneLine, right, 66f, subOnBand)
        serialPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(invoice.serial, left, 52f, serialPaint)

        var y = BAND_H + TOP_GAP

        // ---- Meta block (first page only): customer + phone measured, date ----
        if (pageIndex == 0) {
            val baseline = y + 14f
            metaBold.textAlign = Paint.Align.RIGHT
            canvas.drawText("الزبون:", right, baseline, metaBold)
            val labelW = metaBold.measureText("الزبون:")
            metaPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText(invoice.customerName, right - labelW - 6f, baseline, metaPaint)
            if (invoice.customerPhone.isNotBlank()) {
                metaBold.textAlign = Paint.Align.LEFT
                canvas.drawText("الهاتف:", left, baseline, metaBold)
                val phoneLabelW = metaBold.measureText("الهاتف:")
                metaPaint.textAlign = Paint.Align.LEFT
                canvas.drawText(invoice.customerPhone, left + phoneLabelW + 6f, baseline, metaPaint)
            }
            metaPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText(
                "التاريخ: ${Numbers.formatDateTime(invoice.createdAt)}",
                right, baseline + 22f, metaPaint
            )
            y += META_H
        }

        // ---- Items table: 5 columns, name right-anchored, values measured to column edges ----
        val nameRight = right
        val unitRight = right - width * 0.40f
        val qtyRight = unitRight - width * 0.11f
        val priceRight = qtyRight - width * 0.13f
        val totalRight = priceRight - width * 0.18f

        val headerRect = RectF(left, y, right, y + TABLE_HEADER_H)
        canvas.drawRoundRect(headerRect, 6f, 6f, headerPaint)
        val hy = y + 17.5f
        headerCell.textAlign = Paint.Align.RIGHT
        canvas.drawText("المنتج", nameRight - 6f, hy, headerCell)
        canvas.drawText("الوحدة", unitRight - 6f, hy, headerCell)
        canvas.drawText("الكمية", qtyRight - 6f, hy, headerCell)
        canvas.drawText("سعر الوحدة", priceRight - 6f, hy, headerCell)
        canvas.drawText("المجموع", totalRight - 6f, hy, headerCell)
        y += TABLE_HEADER_H

        for (index in slice.from until slice.to) {
            val item = data.items[index]
            if (index % 2 == 1) canvas.drawRect(left, y, right, y + ROW_H, zebraPaint)
            val ty = y + 17f
            cellPaint.textAlign = Paint.Align.RIGHT
            val nameMaxWidth = (nameRight - unitRight) - 12f
            canvas.drawText(
                ellipsize(cellPaint, item.productName, nameMaxWidth),
                nameRight - 6f, ty, cellPaint
            )
            canvas.drawText(item.unit, unitRight - 6f, ty, cellPaint)
            canvas.drawText(Numbers.qty(item.quantity), qtyRight - 6f, ty, cellPaint)
            canvas.drawText(Numbers.money(item.unitPrice), priceRight - 6f, ty, cellPaint)
            canvas.drawText(Numbers.money(item.lineTotal), totalRight - 6f, ty, cellPaint)
            canvas.drawLine(left, y + ROW_H, right, y + ROW_H, linePaint)
            y += ROW_H
        }

        // ---- Totals block (last page only), labels placed by measured value width ----
        if (slice.totals) {
            y += 16f
            fun totalLine(label: String, value: String, paint: Paint, valuePaint: Paint = paint) {
                valuePaint.textAlign = Paint.Align.RIGHT
                canvas.drawText(value, right, y, valuePaint)
                val valueW = valuePaint.measureText(value)
                paint.textAlign = Paint.Align.RIGHT
                canvas.drawText(label, right - valueW - 26f, y, paint)
            }
            totalLine("المجموع الكلي:", Numbers.money(invoice.total), totalPaint)
            y += 22f
            totalLine("المدفوع:", Numbers.money(invoice.paid), totalPaint)
            y += 22f
            val remainingPaint = Paint(totalPaint).apply {
                color = if (invoice.remaining > 0) DEBT_RED else INK
                typeface = Typeface.DEFAULT_BOLD
            }
            totalLine("المتبقي:", Numbers.money(invoice.remaining), totalPaint, remainingPaint)
            y += 14f
            canvas.drawLine(right - 215f, y, right, y, linePaint)
            y += 28f
            totalLine("الإجمالي المستحق:", Numbers.money(invoice.total) + " ل.س", grandPaint)
        }

        // ---- Footer ----
        val footerY = pageHeight - (margin * 0.55f).coerceAtLeast(16f)
        canvas.drawText("شكراً لتعاملكم معنا", pageWidth / 2f, footerY, footerPaint)
        pagePaint.textAlign = Paint.Align.LEFT
        canvas.drawText(
            "صفحة ${Numbers.int(pageIndex + 1)} من ${Numbers.int(totalPages)}",
            left, footerY, pagePaint
        )
    }

    private fun ellipsize(paint: Paint, text: String, maxWidth: Float): String {
        if (maxWidth <= 0f || paint.measureText(text) <= maxWidth) return text
        val count = paint.breakText(text, true, maxWidth, null)
        if (count <= 0) return text
        return text.take(count).trimEnd() + "…"
    }
}

/** Share/save PDF generator: renders the invoice at A4 through [InvoiceRenderer]. */
class InvoicePdfGenerator(private val context: Context) {

    fun generate(data: InvoiceWithItems, storeName: String, storePhone: String): File {
        val dir = File(context.filesDir, "invoices").apply { mkdirs() }
        val file = File(dir, "${data.invoice.serial}.pdf")
        val pageWidth = 595
        val pageHeight = 842
        val margin = 40f
        val pages = InvoiceRenderer.pageCount(data, pageWidth.toFloat(), pageHeight.toFloat(), margin)
        val doc = PdfDocument()
        for (pageIndex in 0 until pages) {
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
            val page = doc.startPage(pageInfo)
            InvoiceRenderer.renderPage(
                canvas = page.canvas,
                data = data,
                storeName = storeName,
                storePhone = storePhone,
                pageIndex = pageIndex,
                totalPages = pages,
                pageWidth = pageWidth.toFloat(),
                pageHeight = pageHeight.toFloat(),
                margin = margin
            )
            doc.finishPage(page)
        }
        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    /**
     * Prints through the Android Print Framework at the printer's ACTUAL paper size:
     * the adapter learns the media size in onLayout, reports the true page count,
     * and renders each page with [InvoiceRenderer] at that size and those margins.
     */
    fun print(context: Context, data: InvoiceWithItems, storeName: String, storePhone: String) {
        val manager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val jobName = data.invoice.serial
        manager.print(jobName, InvoicePrintAdapter(data, storeName, storePhone, jobName), null)
    }

    fun shareIntent(file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    companion object {
        /** wa.me deep link with a formatted text summary (English numerals via [Numbers]). */
        fun whatsAppSummaryUri(data: InvoiceWithItems, storeName: String): Uri? {
            val digits = data.invoice.customerPhone.filter { it in '0'..'9' }
            if (digits.length < 7) return null
            val sb = StringBuilder()
            sb.append("فاتورة ").append(data.invoice.serial).append(" — ").append(storeName).append('\n')
            sb.append("التاريخ: ").append(Numbers.formatDateTime(data.invoice.createdAt)).append('\n')
            sb.append("--------------------------").append('\n')
            data.items.forEach { item ->
                sb.append(item.productName).append(" × ").append(Numbers.qty(item.quantity))
                    .append(" = ").append(Numbers.money(item.lineTotal)).append('\n')
            }
            sb.append("--------------------------").append('\n')
            sb.append("المجموع: ").append(Numbers.money(data.invoice.total)).append(" ل.س").append('\n')
            sb.append("المدفوع: ").append(Numbers.money(data.invoice.paid)).append(" ل.س").append('\n')
            sb.append("المتبقي: ").append(Numbers.money(data.invoice.remaining)).append(" ل.س")
            return Uri.parse("https://wa.me/$digits?text=${Uri.encode(sb.toString())}")
        }
    }
}

/**
 * Print adapter that re-renders the invoice at the printer's chosen paper size.
 * onLayout stores the real media size + margins and reports the computed page count;
 * onWrite builds a fresh PdfDocument at exactly that size (never a copied A4 file).
 */
class InvoicePrintAdapter(
    private val data: InvoiceWithItems,
    private val storeName: String,
    private val storePhone: String,
    private val jobName: String
) : PrintDocumentAdapter() {

    private var pageWidthPt = 595
    private var pageHeightPt = 842
    private var contentRect = Rect(0, 0, 595, 842)
    private var pageCount = 1

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }
        val media = newAttributes.mediaSize ?: PrintAttributes.MediaSize.ISO_A4
        pageWidthPt = media.widthMils * 72 / 1000
        pageHeightPt = media.heightMils * 72 / 1000
        val margins = newAttributes.minMargins
        val l = (margins?.leftMils ?: 0) * 72 / 1000
        val t = (margins?.topMils ?: 0) * 72 / 1000
        val r = (margins?.rightMils ?: 0) * 72 / 1000
        val b = (margins?.bottomMils ?: 0) * 72 / 1000
        contentRect = Rect(l, t, pageWidthPt - r, pageHeightPt - b)
        pageCount = InvoiceRenderer.pageCount(
            data,
            contentRect.width().toFloat(),
            contentRect.height().toFloat(),
            CONTENT_MARGIN
        )
        val changed = oldAttributes == null ||
            oldAttributes.mediaSize != newAttributes.mediaSize ||
            oldAttributes.minMargins != newAttributes.minMargins
        val info = PrintDocumentInfo.Builder(jobName)
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(pageCount)
            .build()
        callback.onLayoutFinished(info, changed)
    }

    override fun onWrite(
        pages: Array<out PageRange>,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback
    ) {
        val doc = PdfDocument()
        val written = mutableListOf<PageRange>()
        try {
            for (pageIndex in 0 until pageCount) {
                if (!shouldWrite(pages, pageIndex)) continue
                if (cancellationSignal?.isCanceled == true) {
                    doc.close()
                    callback.onWriteCancelled()
                    return
                }
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidthPt, pageHeightPt, pageIndex + 1)
                    .setContentRect(contentRect)
                    .create()
                val page = doc.startPage(pageInfo)
                val canvas = page.canvas
                canvas.save()
                canvas.translate(contentRect.left.toFloat(), contentRect.top.toFloat())
                InvoiceRenderer.renderPage(
                    canvas = canvas,
                    data = data,
                    storeName = storeName,
                    storePhone = storePhone,
                    pageIndex = pageIndex,
                    totalPages = pageCount,
                    pageWidth = contentRect.width().toFloat(),
                    pageHeight = contentRect.height().toFloat(),
                    margin = CONTENT_MARGIN
                )
                canvas.restore()
                doc.finishPage(page)
                written += PageRange(pageIndex, pageIndex)
            }
            FileOutputStream(destination.fileDescriptor).use { doc.writeTo(it) }
            callback.onWriteFinished(written.toTypedArray())
        } catch (e: Exception) {
            callback.onWriteFailed(e.message)
        } finally {
            doc.close()
        }
    }

    private fun shouldWrite(pages: Array<out PageRange>, pageIndex: Int): Boolean {
        for (range in pages) {
            if (range == PageRange.ALL_PAGES) return true
            if (pageIndex in range.start..range.end) return true
        }
        return false
    }

    private companion object {
        /** Internal padding inside the printer's content rect. */
        const val CONTENT_MARGIN = 20f
    }
}
