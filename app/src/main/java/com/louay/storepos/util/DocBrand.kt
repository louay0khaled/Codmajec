package com.louay.storepos.util

/**
 * DocBrand — the ONE Warm Artisan document identity (1.5 design round, A2).
 *
 * Every customer-facing output — the sales PDF ([InvoiceRenderer]), the
 * purchase PDF ([PurchaseRenderer]) and the Excel exports ([XlsxWriter]) —
 * reads its colours from here, so the paper a customer holds always wears
 * the same terracotta/amber/cream family as the app itself. Before this
 * object, both PDF renderers carried their own duplicated copy of the
 * retired v3 teal palette (0xFF0B7A5C…) and the workbook header hardcoded
 * the same teal a third time; the documents no longer looked like the app
 * and every identity fix had to be made in three places.
 *
 * Values are drawn verbatim from the Warm Artisan light scheme in
 * ui/theme/Theme.kt (documents always render on white, so the light
 * family is the document family):
 *  - [BAND]      = theme primary (terracotta) — band end, table headers,
 *                  the grand-total strip, the Excel header fill.
 *  - [BAND_DEEP] = theme inverseSurface (deep earth) — band start.
 *  - [ACCENT]    = theme secondary (amber) — reserved accent.
 *  - [INK]       = theme onSurface — body ink.
 *  - [MUTED]     = theme onSurfaceVariant — secondary text.
 *  - [WORDS_INK] = theme onSecondaryContainer — the tafqeet line.
 *  - [GRID]      = theme outline — table rules.
 *  - [ZEBRA]     = theme background (cream) — alternating rows.
 *  - [META_FILL] = theme surfaceContainer — the meta card.
 *  - [TOTALS_FILL] = theme surfaceContainerLow — the totals box.
 *  - [DEBT_RED]  = theme error — remaining/debt figures only.
 *
 * Android colour ints serve the Canvas painters; [BAND_HEX] is the same
 * [BAND] in OOXML ARGB-hex form for styles.xml.
 */
object DocBrand {
    val BAND: Int = 0xFFA34D1E.toInt()
    val BAND_DEEP: Int = 0xFF7C3A12.toInt()
    val ACCENT: Int = 0xFFD9903F.toInt()

    val INK: Int = 0xFF47260F.toInt()
    val MUTED: Int = 0xFF8A6A52.toInt()
    val WORDS_INK: Int = 0xFF6B3D0E.toInt()
    val GRID: Int = 0xFFDEC9A4.toInt()
    val ZEBRA: Int = 0xFFFAF2E3.toInt()
    val META_FILL: Int = 0xFFF7E9CF.toInt()
    val TOTALS_FILL: Int = 0xFFFCF6E9.toInt()
    val DEBT_RED: Int = 0xFFB23A26.toInt()

    /** [BAND] as an OOXML ARGB hex string (styles.xml fills). */
    const val BAND_HEX: String = "FFA34D1E"
}
