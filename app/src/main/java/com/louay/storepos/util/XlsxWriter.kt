package com.louay.storepos.util

import java.io.File
import java.io.FileOutputStream
import java.math.BigDecimal
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Number presentation for numeric cells, wired to styles.xml number formats. */
enum class XlsxNumFormat { PLAIN, MONEY, QTY }

/** One spreadsheet cell: text (inline string) or a real number (formatted by Excel). */
sealed interface XlsxCell {
    data class Text(val value: String) : XlsxCell
    data class Num(val value: Double, val format: XlsxNumFormat = XlsxNumFormat.PLAIN) : XlsxCell
}

/** One worksheet: name, header labels, data rows and optional column widths (in characters). */
data class XlsxSheet(
    val name: String,
    val headers: List<String>,
    val rows: List<List<XlsxCell>>,
    val columnWidths: List<Double>? = null
)

/**
 * Minimal hand-rolled OOXML (.xlsx) writer — ZipOutputStream + XML strings, no dependencies.
 * Print-ready output: bold white header row on the primary teal fill, frozen top row,
 * landscape + fit-to-page setup, and print titles repeating the header row on every page.
 * Opens in Microsoft Excel and Google Sheets.
 */
object XlsxWriter {

    // Style indices in styles.xml cellXfs.
    private const val STYLE_DEFAULT = 0
    private const val STYLE_HEADER = 1
    private const val STYLE_NUMBER = 2 // #,##0
    private const val STYLE_QTY = 3    // #,##0.##

    fun write(file: File, sheets: List<XlsxSheet>) {
        require(sheets.isNotEmpty()) { "لا توجد أوراق للتصدير" }
        file.parentFile?.mkdirs()
        ZipOutputStream(FileOutputStream(file)).use { zip ->
            zip.putEntry("[Content_Types].xml", contentTypes(sheets.size))
            zip.putEntry("_rels/.rels", rootRels())
            zip.putEntry("docProps/core.xml", coreProps())
            zip.putEntry("docProps/app.xml", appProps(sheets))
            zip.putEntry("xl/workbook.xml", workbook(sheets))
            zip.putEntry("xl/_rels/workbook.xml.rels", workbookRels(sheets.size))
            zip.putEntry("xl/styles.xml", styles())
            sheets.forEachIndexed { index, sheet ->
                zip.putEntry("xl/worksheets/sheet${index + 1}.xml", worksheet(sheet))
            }
        }
    }

    private fun ZipOutputStream.putEntry(name: String, content: String) {
        putNextEntry(ZipEntry(name))
        write(content.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private fun contentTypes(sheetCount: Int): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        sb.append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        sb.append("""<Default Extension="xml" ContentType="application/xml"/>""")
        sb.append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        for (i in 1..sheetCount) {
            sb.append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        }
        sb.append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        sb.append("""<Override PartName="/docProps/core.xml" ContentType="application/vnd.openxmlformats-package.core-properties+xml"/>""")
        sb.append("""<Override PartName="/docProps/app.xml" ContentType="application/vnd.openxmlformats-officedocument.extended-properties+xml"/>""")
        sb.append("</Types>")
        return sb.toString()
    }

    private fun rootRels(): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
            """<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties" Target="docProps/core.xml"/>""" +
            """<Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/extended-properties" Target="docProps/app.xml"/>""" +
            """</Relationships>"""

    private fun coreProps(): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties" xmlns:dc="http://purl.org/dc/elements/1.1/">""" +
            """<dc:creator>StorePOS</dc:creator><cp:lastModifiedBy>StorePOS</cp:lastModifiedBy>""" +
            """</cp:coreProperties>"""

    private fun appProps(sheets: List<XlsxSheet>): String {
        val titles = sheets.joinToString("") { "<vt:lpstr>${escape(it.name)}</vt:lpstr>" }
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Properties xmlns="http://schemas.openxmlformats.org/officeDocument/2006/extended-properties" xmlns:vt="http://schemas.openxmlformats.org/officeDocument/2006/docPropsVTypes">""" +
            """<Application>StorePOS</Application>""" +
            """<TitlesOfParts><vt:vector size="${sheets.size}" baseType="lpstr">$titles</vt:vector></TitlesOfParts>""" +
            """</Properties>"""
    }

    private fun workbook(sheets: List<XlsxSheet>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        sb.append("""<bookViews><workbookView xWindow="0" yWindow="0" windowWidth="20000" windowHeight="10000" rightToLeft="1"/></bookViews>""")
        sb.append("<sheets>")
        sheets.forEachIndexed { index, sheet ->
            sb.append("""<sheet name="${escape(sheet.name)}" sheetId="${index + 1}" r:id="rId${index + 1}"/>""")
        }
        sb.append("</sheets>")
        // Print titles: repeat row 1 (the header) on every printed page of every sheet.
        sb.append("<definedNames>")
        sheets.forEachIndexed { index, sheet ->
            sb.append(
                """<definedName name="_xlnm.Print_Titles" localSheetId="$index">'${escape(sheet.name)}'!${'$'}1:${'$'}1</definedName>"""
            )
        }
        sb.append("</definedNames>")
        sb.append("</workbook>")
        return sb.toString()
    }

    private fun workbookRels(sheetCount: Int): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..sheetCount) {
            sb.append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        }
        sb.append("""<Relationship Id="rId${sheetCount + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        sb.append("</Relationships>")
        return sb.toString()
    }

    private fun styles(): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""" +
            """<numFmts count="2">""" +
            """<numFmt numFmtId="164" formatCode="#,##0"/>""" +
            """<numFmt numFmtId="165" formatCode="#,##0.##"/>""" +
            """</numFmts>""" +
            """<fonts count="2">""" +
            """<font><sz val="11"/><name val="Calibri"/></font>""" +
            """<font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>""" +
            """</fonts>""" +
            """<fills count="3">""" +
            """<fill><patternFill patternType="none"/></fill>""" +
            """<fill><patternFill patternType="gray125"/></fill>""" +
            """<fill><patternFill patternType="solid"><fgColor rgb="FF0B7A5C"/><bgColor rgb="FF0B7A5C"/></patternFill></fill>""" +
            """</fills>""" +
            """<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>""" +
            """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
            """<cellXfs count="4">""" +
            """<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>""" +
            """<xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>""" +
            """<xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>""" +
            """<xf numFmtId="165" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>""" +
            """</cellXfs>""" +
            """<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>""" +
            """</styleSheet>"""

    private fun worksheet(sheet: XlsxSheet): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        sb.append("""<sheetPr><pageSetUpPr fitToPage="1"/></sheetPr>""")
        // Freeze the header row.
        sb.append(
            """<sheetViews><sheetView workbookViewId="0" rightToLeft="1">""" +
                """<pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/>""" +
                """<selection pane="bottomLeft" activeCell="A2" sqref="A2"/>""" +
                """</sheetView></sheetViews>"""
        )
        sb.append("""<sheetFormatPr defaultRowHeight="15"/>""")
        val widths = sheet.columnWidths
        if (widths != null && widths.isNotEmpty()) {
            sb.append("<cols>")
            widths.forEachIndexed { index, width ->
                sb.append("""<col min="${index + 1}" max="${index + 1}" width="${formatNumber(width)}" customWidth="1"/>""")
            }
            sb.append("</cols>")
        }
        sb.append("<sheetData>")
        // Header row
        sb.append("""<row r="1" ht="22" customHeight="1">""")
        sheet.headers.forEachIndexed { col, header ->
            sb.append(inlineStringCell(cellRef(col, 1), header, STYLE_HEADER))
        }
        sb.append("</row>")
        sheet.rows.forEachIndexed { rowIndex, row ->
            val r = rowIndex + 2
            sb.append("""<row r="$r">""")
            row.forEachIndexed { col, cell ->
                sb.append(
                    when (cell) {
                        is XlsxCell.Text -> inlineStringCell(cellRef(col, r), cell.value, STYLE_DEFAULT)
                        is XlsxCell.Num -> numberCell(cellRef(col, r), cell)
                    }
                )
            }
            sb.append("</row>")
        }
        sb.append("</sheetData>")
        sb.append("""<pageMargins left="0.4" right="0.4" top="0.6" bottom="0.6" header="0.3" footer="0.3"/>""")
        sb.append("""<pageSetup paperSize="9" orientation="landscape" fitToWidth="1" fitToHeight="0"/>""")
        sb.append("</worksheet>")
        return sb.toString()
    }

    private fun inlineStringCell(ref: String, value: String, style: Int): String =
        """<c r="$ref" s="$style" t="inlineStr"><is><t xml:space="preserve">${escape(value)}</t></is></c>"""

    private fun numberCell(ref: String, cell: XlsxCell.Num): String {
        val style = when (cell.format) {
            XlsxNumFormat.QTY -> STYLE_QTY
            XlsxNumFormat.PLAIN, XlsxNumFormat.MONEY -> STYLE_NUMBER
        }
        return """<c r="$ref" s="$style"><v>${formatNumber(cell.value)}</v></c>"""
    }

    /** SpreadsheetML cell reference: column letters + 1-based row (0-based col input). */
    private fun cellRef(col: Int, row: Int): String {
        var c = col
        val letters = StringBuilder()
        do {
            letters.append('A' + (c % 26))
            c = c / 26 - 1
        } while (c >= 0)
        return letters.reverse().toString() + row
    }

    /** Plain decimal notation, no scientific form, no trailing zeros. */
    private fun formatNumber(value: Double): String =
        BigDecimal(value.toString()).stripTrailingZeros().toPlainString()

    private fun escape(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
