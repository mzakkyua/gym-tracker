package com.cycoel.gymtracker.data.export

import java.io.BufferedOutputStream
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.math.BigDecimal
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Streams 6 RFC 4180 CSV files (one per data type) packaged into a single ZIP archive
 * (PRD §5.16; TA §10).
 */
object CsvZipExportWriter {

    fun write(workbook: ExportWorkbookData, outputStream: OutputStream) {
        ZipOutputStream(BufferedOutputStream(outputStream, 32 * 1024)).use { zos ->
            workbook.sheets.forEach { sheet ->
                zos.putNextEntry(ZipEntry(sheet.csvFileName))
                val writer = OutputStreamWriter(zos, StandardCharsets.UTF_8)

                // Header row
                sheet.headers.forEachIndexed { idx, header ->
                    if (idx > 0) writer.write(",")
                    writer.write(escapeCsvField(header))
                }
                writer.write("\r\n")

                // Data rows
                sheet.rows.forEach { row ->
                    row.forEachIndexed { idx, cell ->
                        if (idx > 0) writer.write(",")
                        writer.write(formatCsvCell(cell))
                    }
                    writer.write("\r\n")
                }

                writer.flush()
                zos.closeEntry()
            }
            zos.flush()
        }
    }

    internal fun formatCsvCell(cell: ExportCell): String = when (cell) {
        ExportCell.Blank -> ""
        is ExportCell.Text -> escapeCsvField(cell.value)
        is ExportCell.IntNum -> cell.value.toString()
        is ExportCell.DecimalNum -> formatPlainDecimal(cell.value)
    }

    internal fun escapeCsvField(raw: String): String {
        val needsQuotes = raw.indexOfAny(charArrayOf(',', '"', '\n', '\r')) >= 0
        if (!needsQuotes) return raw
        val sb = StringBuilder(raw.length + 4)
        sb.append('"')
        for (ch in raw) {
            if (ch == '"') sb.append("\"\"") else sb.append(ch)
        }
        sb.append('"')
        return sb.toString()
    }

    private fun formatPlainDecimal(value: Double): String {
        if (!value.isFinite()) return ""
        val bd = BigDecimal.valueOf(value).stripTrailingZeros()
        return if (bd.scale() <= 0) bd.toBigInteger().toString() else bd.toPlainString()
    }
}
