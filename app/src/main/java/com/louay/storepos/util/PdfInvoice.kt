package com.louay.storepos.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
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
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Premium invoice PDF (A4, PdfDocument), printing via the Android Print Framework,
 * sharing via FileProvider, and WhatsApp summaries via wa.me intents.
 * All numerals go through [Numbers] — English digits only, everywhere.
 */
class InvoicePdfGenerator(private val context: Context) {

    fun generate(data: InvoiceWithItems, storeName: String, storePhone: String): File {
        val dir = File(context.filesDir, "invoices").apply { mkdirs() }
        val file = File(dir, "${data.invoice.serial}.pdf")
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 40f
        val contentWidth = pageWidth - margin * 2

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 25f; typeface = Typeface.DEFAULT_BOLD
        }
        val subOnBand = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 12.5f }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(40, 44, 52); textSize = 12.5f }
        val metaBold = Paint(metaPaint).apply { typeface = Typeface.DEFAULT_BOLD }
        val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(33, 36, 42); textSize = 11.5f }
        val cellBold = Paint(cellPaint).apply { typeface = Typeface.DEFAULT_BOLD }
        val headerCell = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 11.5f; typeface = Typeface.DEFAULT_BOLD
        }
        val totalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(33, 36, 42); textSize = 13f }
        val grandPaint = Paint(totalPaint).apply {
            textSize = 17f; typeface = Typeface.DEFAULT_BOLD; color = Color.rgb(30, 110, 243)
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(120, 126, 138); textSize = 11f; textAlign = Paint.Align.CENTER
        }
        val linePaint = Paint().apply { color = Color.rgb(214, 217, 224); strokeWidth = 1f }

        // Columns, left → right: total | unit price | qty | unit | name (name is right-aligned for Arabic)
        val colTotal = margin
        val colPrice = margin + 95f
        val colQty = margin + 195f
        val colUnit = margin + 270f
        val colName = margin + contentWidth
        val rowH = 26f

        val items = data.items
        var pageNumber = 0
        var index = 0
        while (true) {
            pageNumber++
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            val page = doc.startPage(pageInfo)
            val canvas: Canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            // Gradient header band
            val bandPaint = Paint().apply {
                shader = LinearGradient(
                    0f, 0f, pageWidth.toFloat(), 0f,
                    Color.rgb(21, 84, 196), Color.rgb(30, 110, 243), Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, pageWidth.toFloat(), 96f, bandPaint)
            titlePaint.textAlign = Paint.Align.RIGHT
            canvas.drawText(storeName, pageWidth - margin, 46f, titlePaint)
            subOnBand.textAlign = Paint.Align.RIGHT
            val phoneLine = if (storePhone.isBlank()) "فاتورة مبيعات" else "فاتورة مبيعات  •  $storePhone"
            canvas.drawText(phoneLine, pageWidth - margin, 72f, subOnBand)
            subOnBand.textAlign = Paint.Align.LEFT
            canvas.drawText(data.invoice.serial, margin, 58f, subOnBand.apply { textSize = 15f; typeface = Typeface.DEFAULT_BOLD })

            var y = 128f
            if (pageNumber == 1) {
                metaPaint.textAlign = Paint.Align.RIGHT
                metaBold.textAlign = Paint.Align.RIGHT
                canvas.drawText("الزبون:", pageWidth - margin, y, metaBold)
                canvas.drawText(data.invoice.customerName, pageWidth - margin - 55f, y, metaPaint)
                if (data.invoice.customerPhone.isNotBlank()) {
                    canvas.drawText(data.invoice.customerPhone, margin + 150f, y, metaPaint)
                    metaBold.textAlign = Paint.Align.LEFT
                    canvas.drawText("الهاتف:", margin, y, metaBold)
                }
                y += 22f
                metaPaint.textAlign = Paint.Align.RIGHT
                canvas.drawText("التاريخ: ${Numbers.formatDateTime(data.invoice.createdAt)}", pageWidth - margin, y, metaPaint)
                y += 30f
            }

            // Table header
            val headerRect = RectF(margin, y, pageWidth - margin, y + rowH)
            val headerPaint = Paint().apply { color = Color.rgb(44, 52, 66) }
            canvas.drawRoundRect(headerRect, 6f, 6f, headerPaint)
            val hy = y + 18f
            headerCell.textAlign = Paint.Align.LEFT
            canvas.drawText("المجموع", colTotal + 6f, hy, headerCell)
            canvas.drawText("سعر الوحدة", colPrice + 6f, hy, headerCell)
            canvas.drawText("الكمية", colQty + 6f, hy, headerCell)
            canvas.drawText("الوحدة", colUnit + 6f, hy, headerCell)
            headerCell.textAlign = Paint.Align.RIGHT
            canvas.drawText("المنتج", colName - 6f, hy, headerCell)
            y += rowH

            // Rows (paginate as needed)
            val zebra = Paint().apply { color = Color.rgb(245, 246, 249) }
            var rowOnPage = 0
            while (index < items.size) {
                val item = items[index]
                if (y + rowH > pageHeight - 190f) break
                if (rowOnPage % 2 == 1) canvas.drawRect(margin, y, pageWidth - margin, y + rowH, zebra)
                val ty = y + 18f
                cellPaint.textAlign = Paint.Align.LEFT
                canvas.drawText(Numbers.money(item.lineTotal), colTotal + 6f, ty, cellPaint)
                canvas.drawText(Numbers.money(item.unitPrice), colPrice + 6f, ty, cellPaint)
                canvas.drawText(Numbers.qty(item.quantity), colQty + 6f, ty, cellPaint)
                canvas.drawText(item.unit, colUnit + 6f, ty, cellPaint)
                cellPaint.textAlign = Paint.Align.RIGHT
                canvas.drawText(item.productName, colName - 6f, ty, cellPaint)
                canvas.drawLine(margin, y + rowH, pageWidth - margin, y + rowH, linePaint)
                y += rowH
                index++
                rowOnPage++
            }
            if (index < items.size) {
                doc.finishPage(page)
                continue
            }

            // Totals block (right side, grand total emphasized)
            y += 18f
            val labelX = pageWidth - margin - 190f
            val valueX = pageWidth - margin
            totalPaint.textAlign = Paint.Align.LEFT
            grandPaint.textAlign = Paint.Align.LEFT
            canvas.drawText("المجموع الكلي:", labelX, y, totalPaint)
            totalPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText(Numbers.money(data.invoice.total), valueX, y, totalPaint)
            y += 24f
            totalPaint.textAlign = Paint.Align.LEFT
            canvas.drawText("المدفوع:", labelX, y, totalPaint)
            totalPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText(Numbers.money(data.invoice.paid), valueX, y, totalPaint)
            y += 24f
            totalPaint.textAlign = Paint.Align.LEFT
            canvas.drawText("المتبقي:", labelX, y, totalPaint)
            totalPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText(Numbers.money(data.invoice.remaining), valueX, y, totalPaint)
            y += 34f
            canvas.drawLine(labelX, y, valueX, y, linePaint)
            y += 30f
            grandPaint.textAlign = Paint.Align.LEFT
            canvas.drawText("الإجمالي المستحق:", labelX, y, grandPaint)
            grandPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText(Numbers.money(data.invoice.total) + " ل.س", valueX, y, grandPaint)

            canvas.drawText(
                "شكراً لتعاملكم معنا — $storeName",
                pageWidth / 2f, pageHeight - 36f, footerPaint
            )
            doc.finishPage(page)
            break
        }

        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun print(context: Context, file: File, jobName: String) {
        val manager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        manager.print(jobName, PdfPrintAdapter(file, jobName), null)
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

/** Minimal PrintDocumentAdapter that streams an existing PDF file to the print service. */
class PdfPrintAdapter(private val file: File, private val jobName: String) : PrintDocumentAdapter() {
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
        val info = PrintDocumentInfo.Builder(jobName)
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .build()
        callback.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pages: Array<out PageRange>,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback
    ) {
        try {
            FileInputStream(file).use { input ->
                FileOutputStream(destination.fileDescriptor).use { output -> input.copyTo(output) }
            }
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: Exception) {
            callback.onWriteFailed(e.message)
        }
    }
}
