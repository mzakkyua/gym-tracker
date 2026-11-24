package com.cycoel.gymtracker.data.export

import java.io.BufferedOutputStream
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.io.Writer
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Zero-dependency streaming OOXML (.xlsx) workbook writer using `java.util.zip.ZipOutputStream`
 * (PRD §5.16, §10.6; TA §10; Decision ENG-29).
 *
 * Writes standards-compliant ECMA-376 SpreadsheetML with:
 * - Exact 6 PRD sheets (`Workout History`, `Workout Plans`, `Exercises`, `Categories`, `Set Details`, `Personal Records`)
 * - Bold header row (`styles.xml` style index 1)
 * - True numeric `<v>` cells and XML-escaped `inlineStr` text cells
 * - Constant O(1) streaming heap footprint (no DOM tree, no in-memory sharedStrings table)
 */
object XlsxExportWriter {

    fun write(workbook: ExportWorkbookData, outputStream: OutputStream) {
        val sheets = workbook.sheets
        ZipOutputStream(BufferedOutputStream(outputStream, 32 * 1024)).use { zos ->
            zos.setLevel(6)
            writeXmlEntry(zos, "[Content_Types].xml", contentTypesXml(sheets.size))
            writeXmlEntry(zos, "_rels/.rels", ROOT_RELS_XML)
            writeXmlEntry(zos, "xl/workbook.xml", workbookXml(sheets))
            writeXmlEntry(zos, "xl/_rels/workbook.xml.rels", workbookRelsXml(sheets.size))
            writeXmlEntry(zos, "xl/styles.xml", STYLES_XML)

            sheets.forEachIndexed { idx, sheet ->
                streamWorksheet(
                    zos = zos,
                    entryPath = "xl/worksheets/sheet${idx + 1}.xml",
                    sheet = sheet,
                )
            }
            zos.flush()
        }
    }

    private fun streamWorksheet(
        zos: ZipOutputStream,
        entryPath: String,
        sheet: ExportSheetData,
    ) {
        zos.putNextEntry(ZipEntry(entryPath))
        val w = OutputStreamWriter(zos, StandardCharsets.UTF_8)
        w.write(XML_HEADER)
        w.write("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>")

        // Row 1: Styled bold headers
        w.write("<row r=\"1\">")
        sheet.headers.forEachIndexed { colIdx, header ->
            writeInlineStringCell(w, colIdx, row = 1, value = header, styleIndex = 1)
        }
        w.write("</row>")

        // Rows 2..N+1: Data rows
        sheet.rows.forEachIndexed { rowOffset, rowCells ->
            val rowNum = rowOffset + 2
            w.write("<row r=\"")
            w.write(rowNum.toString())
            w.write("\">")
            rowCells.forEachIndexed { colIdx, cell ->
                when (cell) {
                    ExportCell.Blank -> Unit
                    is ExportCell.Text -> writeInlineStringCell(w, colIdx, rowNum, cell.value, styleIndex = null)
                    is ExportCell.IntNum -> writeNumericCell(w, colIdx, rowNum, cell.value.toString())
                    is ExportCell.DecimalNum -> {
                        if (cell.value.isFinite()) {
                            val bd = BigDecimal.valueOf(cell.value).stripTrailingZeros()
                            val numStr = if (bd.scale() <= 0) bd.toBigInteger().toString() else bd.toPlainString()
                            writeNumericCell(w, colIdx, rowNum, numStr)
                        }
                    }
                }
            }
            w.write("</row>")
        }

        w.write("</sheetData></worksheet>")
        w.flush()
        zos.closeEntry()
    }

    private fun writeInlineStringCell(
        w: Writer,
        colIdx: Int,
        row: Int,
        value: String,
        styleIndex: Int?,
    ) {
        w.write("<c r=\"")
        w.write(columnReference(colIdx))
        w.write(row.toString())
        w.write("\"")
        if (styleIndex != null) {
            w.write(" s=\"")
            w.write(styleIndex.toString())
            w.write("\"")
        }
        w.write(" t=\"inlineStr\"><is><t")
        if (value.startsWith(" ") || value.endsWith(" ")) {
            w.write(" xml:space=\"preserve\"")
        }
        w.write(">")
        writeXmlEscaped(w, value)
        w.write("</t></is></c>")
    }

    private fun writeNumericCell(
        w: Writer,
        colIdx: Int,
        row: Int,
        numericText: String,
    ) {
        w.write("<c r=\"")
        w.write(columnReference(colIdx))
        w.write(row.toString())
        w.write("\"><v>")
        w.write(numericText)
        w.write("</v></c>")
    }

    internal fun columnReference(zeroBasedIndex: Int): String {
        val sb = StringBuilder(3)
        var n = zeroBasedIndex
        while (n >= 0) {
            sb.append(('A'.code + (n % 26)).toChar())
            n = (n / 26) - 1
        }
        return sb.reverse().toString()
    }

    private fun writeXmlEscaped(w: Writer, raw: String) {
        for (i in raw.indices) {
            when (val ch = raw[i]) {
                '&' -> w.write("&amp;")
                '<' -> w.write("&lt;")
                '>' -> w.write("&gt;")
                '"' -> w.write("&quot;")
                '\'' -> w.write("&apos;")
                '\t', '\n', '\r' -> w.write(ch.code)
                else -> {
                    // Strip XML 1.0 illegal control characters (< 0x20)
                    if (ch.code >= 0x20 && ch.code != 0xFFFE && ch.code != 0xFFFF) {
                        w.write(ch.code)
                    }
                }
            }
        }
    }

    private fun writeXmlEntry(zos: ZipOutputStream, entryPath: String, xml: String) {
        zos.putNextEntry(ZipEntry(entryPath))
        zos.write(xml.toByteArray(StandardCharsets.UTF_8))
        zos.closeEntry()
    }

    private fun contentTypesXml(sheetCount: Int): String = buildString {
        append(XML_HEADER)
        append("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">")
        append("<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>")
        append("<Default Extension=\"xml\" ContentType=\"application/xml\"/>")
        append("<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>")
        append("<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>")
        for (i in 1..sheetCount) {
            append("<Override PartName=\"/xl/worksheets/sheet$i.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>")
        }
        append("</Types>")
    }

    private fun workbookXml(sheets: List<ExportSheetData>): String = buildString {
        append(XML_HEADER)
        append("<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" ")
        append("xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>")
        sheets.forEachIndexed { idx, sheet ->
            val safeName = sheet.sheetName
                .replace("&", "&amp;")
                .replace("\"", "&quot;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
            append("<sheet name=\"$safeName\" sheetId=\"${idx + 1}\" r:id=\"rId${idx + 1}\"/>")
        }
        append("</sheets></workbook>")
    }

    private fun workbookRelsXml(sheetCount: Int): String = buildString {
        append(XML_HEADER)
        append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">")
        for (i in 1..sheetCount) {
            append("<Relationship Id=\"rId$i\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet$i.xml\"/>")
        }
        append("<Relationship Id=\"rId${sheetCount + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>")
        append("</Relationships>")
    }

    private const val XML_HEADER = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"

    private const val ROOT_RELS_XML =
        XML_HEADER +
            "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>" +
            "</Relationships>"

    private const val STYLES_XML =
        XML_HEADER +
            "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">" +
            "<fonts count=\"2\">" +
            "<font><sz val=\"11\"/><name val=\"Calibri\"/></font>" +
            "<font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font>" +
            "</fonts>" +
            "<fills count=\"2\">" +
            "<fill><patternFill patternType=\"none\"/></fill>" +
            "<fill><patternFill patternType=\"gray125\"/></fill>" +
            "</fills>" +
            "<borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>" +
            "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>" +
            "<cellXfs count=\"2\">" +
            "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>" +
            "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\"/>" +
            "</cellXfs>" +
            "</styleSheet>"
}
