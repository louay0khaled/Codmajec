package com.louay.storepos.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint

/** Snapshot of one closed shift passed to [ThermalZReportRenderer]. */
data class ZReportData(
    val storeName: String,
    val cashierName: String,
    val openedAt: Long,
    val closedAt: Long,
    val invoiceCount: Int,
    val totalSalesSyp: Double,
    val cashCollectedSyp: Double,
    val returnsTotalSyp: Double,
    val openingFloatSyp: Double,
    val expectedCashSyp: Double,
    val actualCashSyp: Double,
    val varianceSyp: Double
)

/**
 * Monochrome bitmap renderer for 58mm (384 dots) & 80mm (576 dots) Arabic
 * thermal Z-Report receipts (v2.1). Uses the app's Thmanyah typefaces and
 * Android StaticLayout so Arabic shapes cleanly on any Bluetooth ESC/POS printer.
 */
object ThermalZReportRenderer {

    fun render(
        report: ZReportData,
        widthDots: Int,
        displayUnit: DisplayUnit = DisplayUnit.OLD,
        regularTypeface: Typeface = Typeface.DEFAULT,
        emphasisTypeface: Typeface = Typeface.DEFAULT_BOLD,
        shopNameTypeface: Typeface = Typeface.DEFAULT_BOLD
    ): Bitmap {
        val wide = widthDots >= 500
        val pad = if (wide) 18f else 12f
        val contentW = (widthDots - pad * 2).toInt().coerceAtLeast(120)

        val shopPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = if (wide) 30f else 25f
            typeface = shopNameTypeface
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = if (wide) 20f else 18f
            typeface = emphasisTypeface
        }
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = if (wide) 22f else 19f
            typeface = regularTypeface
        }
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = if (wide) 22f else 19f
            typeface = emphasisTypeface
        }
        val totalPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = if (wide) 26f else 22f
            typeface = emphasisTypeface
        }
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = if (wide) 18f else 16f
            typeface = regularTypeface
        }
        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            strokeWidth = 2f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(8f, 6f), 0f)
        }
        val solidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            strokeWidth = 3f
        }

        fun money(syp: Double): String = Currency.displayMoney(syp, displayUnit)

        val varianceLabel = when {
            report.varianceSyp > 0.5 -> "فائض: +${money(report.varianceSyp)}"
            report.varianceSyp < -0.5 -> "عجز: -${money(-report.varianceSyp)}"
            else -> "مطابق تماماً (0)"
        }

        val rows: List<Pair<String, String>> = listOf(
            "الكاشير" to report.cashierName.ifBlank { "المدير" },
            "فتح الوردية" to Numbers.formatDateTime(report.openedAt),
            "إغلاق الوردية" to Numbers.formatDateTime(report.closedAt),
            "---" to "",
            "عدد الفواتير" to Numbers.int(report.invoiceCount),
            "إجمالي المبيعات" to money(report.totalSalesSyp),
            "المقبوضات النقدية" to money(report.cashCollectedSyp),
            "المرتجعات" to money(report.returnsTotalSyp),
            "---" to "",
            "عهدة البداية" to money(report.openingFloatSyp),
            "المتوقع في الصندوق" to money(report.expectedCashSyp),
            "الجرد الفعلي" to money(report.actualCashSyp)
        )

        // Two-pass measurement so the bitmap height fits exact content.
        val rowGap = if (wide) 12f else 10f
        val headerPadY = if (wide) 18f else 14f
        val shopLayout = buildLayout(report.storeName.ifBlank { "متجري" }, shopPaint, contentW, Layout.Alignment.ALIGN_CENTER)
        val subLayout = buildLayout("تقرير إغلاق الوردية (Z-Report)", subtitlePaint, contentW, Layout.Alignment.ALIGN_CENTER)
        val headerH = headerPadY * 2 + shopLayout.height + 6f + subLayout.height

        var totalH = headerH + 18f
        val valueColW = (contentW * 0.48f).toInt()
        val labelColW = contentW - valueColW - 8

        val measuredRows = rows.map { (k, v) ->
            if (k == "---") {
                totalH += 16f
                Triple<StaticLayout?, StaticLayout?, Boolean>(null, null, true)
            } else {
                val ll = buildLayout(k, labelPaint, labelColW, Layout.Alignment.ALIGN_OPPOSITE)
                val vl = buildLayout(v, valuePaint, valueColW, Layout.Alignment.ALIGN_NORMAL)
                totalH += maxOf(ll.height, vl.height) + rowGap
                Triple(ll, vl, false)
            }
        }

        val varLayout = buildLayout("الفرق: $varianceLabel", totalPaint, contentW, Layout.Alignment.ALIGN_CENTER)
        val footerLayout = buildLayout("متجري POS — جرد الصندوق", footerPaint, contentW, Layout.Alignment.ALIGN_CENTER)
        totalH += 18f + varLayout.height + 22f + footerLayout.height + 28f

        val bitmap = Bitmap.createBitmap(widthDots, totalH.toInt().coerceAtLeast(100), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        // Black top brand banner
        canvas.drawRect(0f, 0f, widthDots.toFloat(), headerH, Paint().apply { color = Color.BLACK })
        var y = headerPadY
        drawAt(canvas, shopLayout, pad, y)
        y += shopLayout.height + 6f
        drawAt(canvas, subLayout, pad, y)
        y = headerH + 18f

        measuredRows.forEach { (ll, vl, isDiv) ->
            if (isDiv) {
                canvas.drawLine(pad, y + 6f, widthDots - pad, y + 6f, dashPaint)
                y += 16f
            } else if (ll != null && vl != null) {
                // RTL thermal layout: Arabic label on RIGHT, numeric value on LEFT
                drawAt(canvas, ll, widthDots - pad - labelColW, y)
                drawAt(canvas, vl, pad, y)
                y += maxOf(ll.height, vl.height) + rowGap
            }
        }

        canvas.drawLine(pad, y + 4f, widthDots - pad, y + 4f, solidPaint)
        y += 16f
        drawAt(canvas, varLayout, pad, y)
        y += varLayout.height + 20f
        drawAt(canvas, footerLayout, pad, y)

        return bitmap
    }

    private fun buildLayout(
        text: String,
        paint: TextPaint,
        width: Int,
        align: Layout.Alignment
    ): StaticLayout = StaticLayout.Builder
        .obtain(text, 0, text.length, paint, width.coerceAtLeast(1))
        .setAlignment(align)
        .setIncludePad(false)
        .build()

    private fun drawAt(canvas: Canvas, layout: StaticLayout, x: Float, y: Float) {
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }
}
