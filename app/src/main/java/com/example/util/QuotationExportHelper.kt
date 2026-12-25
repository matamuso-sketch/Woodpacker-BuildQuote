package com.example.util

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.example.data.BusinessSettingsEntity
import com.example.data.QuotationWithItems
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Supports printing to ANY Android printer (Wi-Fi, Mopria, Cloud, USB, Bluetooth print plugins)
 * and exporting quotations as CSV (.csv), Excel (.xlsx), or PDF (.pdf).
 */
object QuotationExportHelper {

    fun printQuotation(
        context: Context,
        quotation: QuotationWithItems,
        settings: BusinessSettingsEntity,
        onError: (String) -> Unit
    ) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
        if (printManager == null) {
            onError("Printing service is unavailable on this device")
            return
        }
        val jobName = "${Formatters.safeFileName(quotation.quotation.quoteNumber)}_${Formatters.safeFileName(quotation.quotation.customerName)}"
        val adapter = object : PrintDocumentAdapter() {
            private var cachedPdf: File? = null

            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                try {
                    val file = QuotationDocumentGenerator.generatePdfBlocking(context, quotation, settings)
                    cachedPdf = file
                    val info = PrintDocumentInfo.Builder("$jobName.pdf")
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                        .build()
                    callback?.onLayoutFinished(info, true)
                } catch (e: Exception) {
                    callback?.onLayoutFailed(e.localizedMessage ?: "Failed to prepare print document")
                }
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                val src = cachedPdf
                val dstFd = destination
                if (src == null || !src.exists() || dstFd == null) {
                    callback?.onWriteFailed("Print file missing")
                    return
                }
                try {
                    FileInputStream(src).use { input ->
                        FileOutputStream(dstFd.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    if (cancellationSignal?.isCanceled == true) {
                        callback?.onWriteCancelled()
                    } else {
                        callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    }
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.localizedMessage ?: "Failed to write print output")
                }
            }
        }

        try {
            val attrs = PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                .build()
            printManager.print(jobName, adapter, attrs)
        } catch (e: Exception) {
            onError(e.localizedMessage ?: "Could not open print dialog")
        }
    }

    suspend fun writeCsvToUri(
        context: Context,
        uri: Uri,
        quotation: QuotationWithItems,
        settings: BusinessSettingsEntity
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                writeCsv(out, quotation, settings)
            } != null
        } catch (_: Exception) {
            false
        }
    }

    suspend fun generateCsvToCache(
        context: Context,
        quotation: QuotationWithItems,
        settings: BusinessSettingsEntity
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "shared_quotes").apply { mkdirs() }
        val fileName = "${Formatters.safeFileName(quotation.quotation.quoteNumber)}_${Formatters.safeFileName(quotation.quotation.customerName)}.csv"
        val file = File(dir, fileName)
        FileOutputStream(file).use { out ->
            writeCsv(out, quotation, settings)
        }
        file
    }

    private fun writeCsv(
        out: OutputStream,
        quotation: QuotationWithItems,
        settings: BusinessSettingsEntity
    ) {
        val q = quotation.quotation
        val bizName = settings.businessName.trim().ifBlank { "My Business" }
        val sb = StringBuilder()
        // UTF-8 BOM so Microsoft Excel detects UTF-8 properly
        sb.append('\uFEFF')
        sb.appendLine(csvRow("Business", bizName))
        if (settings.ownerName.isNotBlank()) sb.appendLine(csvRow("Owner", settings.ownerName))
        if (settings.phone.isNotBlank()) sb.appendLine(csvRow("Phone", settings.phone))
        if (settings.email.isNotBlank()) sb.appendLine(csvRow("Email", settings.email))
        if (settings.address.isNotBlank()) sb.appendLine(csvRow("Address", settings.address))
        sb.appendLine()
        sb.appendLine(csvRow("Quotation #", q.quoteNumber))
        sb.appendLine(csvRow("Status", quotation.statusEnum.label))
        sb.appendLine(csvRow("Date", Formatters.date(q.issueDateMillis)))
        sb.appendLine(csvRow("Valid Until", Formatters.date(q.validUntilMillis)))
        sb.appendLine(csvRow("Customer", q.customerName.ifBlank { "Walk-in Customer" }))
        sb.appendLine(csvRow("Customer Phone", q.customerPhone))
        sb.appendLine(csvRow("Customer Location", q.customerAddress))
        sb.appendLine(csvRow("Currency", settings.currency.ifBlank { "USD" }))
        sb.appendLine()
        sb.appendLine(csvRow("#", "Description", "Category", "Qty", "Unit", "Unit Price (USD)", "Line Total (USD)"))
        quotation.sortedItems.forEachIndexed { idx, item ->
            sb.appendLine(
                csvRow(
                    (idx + 1).toString(),
                    item.description,
                    item.category,
                    Formatters.quantity(item.quantity),
                    item.unit,
                    fmtNum(item.unitPrice),
                    fmtNum(item.lineTotal)
                )
            )
        }
        sb.appendLine()
        sb.appendLine(csvRow("", "", "", "", "", "Subtotal", fmtNum(quotation.subtotal)))
        if (q.discountAmount > 0.0) {
            sb.appendLine(csvRow("", "", "", "", "", "Discount", "-${fmtNum(q.discountAmount)}"))
        }
        sb.appendLine(csvRow("", "", "", "", "", "Transport / Delivery", fmtNum(q.transportCost)))
        sb.appendLine(csvRow("", "", "", "", "", "GRAND TOTAL (USD)", fmtNum(quotation.grandTotal)))
        sb.appendLine()
        val notes = q.notesAndTerms.ifBlank { settings.defaultTerms }
        if (notes.isNotBlank()) {
            sb.appendLine(csvRow("Notes & Terms", notes))
        }
        sb.appendLine(csvRow("Generated by", "Wood Packer Build Quote"))
        out.write(sb.toString().toByteArray(StandardCharsets.UTF_8))
    }

    suspend fun writeXlsxToUri(
        context: Context,
        uri: Uri,
        quotation: QuotationWithItems,
        settings: BusinessSettingsEntity
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val bytes = buildXlsxBytes(quotation, settings)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
            } != null
        } catch (_: Exception) {
            false
        }
    }

    suspend fun generateXlsxToCache(
        context: Context,
        quotation: QuotationWithItems,
        settings: BusinessSettingsEntity
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "shared_quotes").apply { mkdirs() }
        val fileName = "${Formatters.safeFileName(quotation.quotation.quoteNumber)}_${Formatters.safeFileName(quotation.quotation.customerName)}.xlsx"
        val file = File(dir, fileName)
        file.writeBytes(buildXlsxBytes(quotation, settings))
        file
    }

    /**
     * Generates a genuine OpenXML .xlsx workbook natively with ZipOutputStream.
     * Opens cleanly in Microsoft Excel, Google Sheets, WPS Office, and LibreOffice.
     */
    private fun buildXlsxBytes(
        quotation: QuotationWithItems,
        settings: BusinessSettingsEntity
    ): ByteArray {
        val rows = buildList {
            val q = quotation.quotation
            val bizName = settings.businessName.trim().ifBlank { "My Business" }
            add(listOf(XCell.str(bizName), XCell.str("QUOTATION")))
            if (settings.ownerName.isNotBlank()) add(listOf(XCell.str("Owner"), XCell.str(settings.ownerName)))
            if (settings.phone.isNotBlank()) add(listOf(XCell.str("Phone"), XCell.str(settings.phone)))
            if (settings.email.isNotBlank()) add(listOf(XCell.str("Email"), XCell.str(settings.email)))
            if (settings.address.isNotBlank()) add(listOf(XCell.str("Address"), XCell.str(settings.address)))
            add(emptyList())
            add(listOf(XCell.str("Quotation #"), XCell.str(q.quoteNumber), XCell.str("Status"), XCell.str(quotation.statusEnum.label)))
            add(listOf(XCell.str("Date"), XCell.str(Formatters.date(q.issueDateMillis)), XCell.str("Valid Until"), XCell.str(Formatters.date(q.validUntilMillis))))
            add(listOf(XCell.str("Customer"), XCell.str(q.customerName.ifBlank { "Walk-in Customer" })))
            add(listOf(XCell.str("Customer Phone"), XCell.str(q.customerPhone), XCell.str("Location"), XCell.str(q.customerAddress)))
            add(emptyList())
            add(
                listOf(
                    XCell.str("#"),
                    XCell.str("Description"),
                    XCell.str("Category"),
                    XCell.str("Qty"),
                    XCell.str("Unit"),
                    XCell.str("Unit Price (USD)"),
                    XCell.str("Line Total (USD)")
                )
            )
            quotation.sortedItems.forEachIndexed { idx, item ->
                add(
                    listOf(
                        XCell.num((idx + 1).toDouble()),
                        XCell.str(item.description),
                        XCell.str(item.category),
                        XCell.num(item.quantity),
                        XCell.str(item.unit),
                        XCell.num(item.unitPrice),
                        XCell.num(item.lineTotal)
                    )
                )
            }
            add(emptyList())
            add(listOf(XCell.str(""), XCell.str(""), XCell.str(""), XCell.str(""), XCell.str(""), XCell.str("Subtotal"), XCell.num(quotation.subtotal)))
            if (q.discountAmount > 0.0) {
                add(listOf(XCell.str(""), XCell.str(""), XCell.str(""), XCell.str(""), XCell.str(""), XCell.str("Discount"), XCell.num(-q.discountAmount)))
            }
            add(listOf(XCell.str(""), XCell.str(""), XCell.str(""), XCell.str(""), XCell.str(""), XCell.str("Transport / Delivery"), XCell.num(q.transportCost)))
            add(listOf(XCell.str(""), XCell.str(""), XCell.str(""), XCell.str(""), XCell.str(""), XCell.str("GRAND TOTAL (USD)"), XCell.num(quotation.grandTotal)))
            val notes = q.notesAndTerms.ifBlank { settings.defaultTerms }
            if (notes.isNotBlank()) {
                add(emptyList())
                add(listOf(XCell.str("Notes & Terms"), XCell.str(notes)))
            }
            add(emptyList())
            add(listOf(XCell.str("Made with Wood Packer Build Quote")))
        }

        val sheetXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
            append("""<cols>""")
            append("""<col min="1" max="1" width="14" customWidth="1"/>""")
            append("""<col min="2" max="2" width="38" customWidth="1"/>""")
            append("""<col min="3" max="3" width="18" customWidth="1"/>""")
            append("""<col min="4" max="4" width="10" customWidth="1"/>""")
            append("""<col min="5" max="5" width="12" customWidth="1"/>""")
            append("""<col min="6" max="6" width="18" customWidth="1"/>""")
            append("""<col min="7" max="7" width="18" customWidth="1"/>""")
            append("""</cols>""")
            append("<sheetData>")
            rows.forEachIndexed { rowIdx, cells ->
                val r = rowIdx + 1
                append("""<row r="$r">""")
                cells.forEachIndexed { colIdx, cell ->
                    val ref = "${colLetter(colIdx)}$r"
                    if (cell.isNumber) {
                        append("""<c r="$ref"><v>${cell.value}</v></c>""")
                    } else {
                        val escaped = xmlEscape(cell.value)
                        append("""<c r="$ref" t="inlineStr"><is><t xml:space="preserve">$escaped</t></is></c>""")
                    }
                }
                append("</row>")
            }
            append("</sheetData></worksheet>")
        }

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""

        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

        val workbookXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Quotation" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""

        val workbookRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>"""

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            addZipEntry(zip, "[Content_Types].xml", contentTypes)
            addZipEntry(zip, "_rels/.rels", rootRels)
            addZipEntry(zip, "xl/workbook.xml", workbookXml)
            addZipEntry(zip, "xl/_rels/workbook.xml.rels", workbookRels)
            addZipEntry(zip, "xl/worksheets/sheet1.xml", sheetXml)
        }
        return baos.toByteArray()
    }

    private data class XCell(val value: String, val isNumber: Boolean) {
        companion object {
            fun str(v: String) = XCell(v, false)
            fun num(v: Double) = XCell(String.format(Locale.US, "%.2f", v), true)
        }
    }

    private fun addZipEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(StandardCharsets.UTF_8))
        zip.closeEntry()
    }

    private fun colLetter(index: Int): String {
        var i = index
        val sb = StringBuilder()
        while (i >= 0) {
            sb.append(('A' + (i % 26)))
            i = i / 26 - 1
        }
        return sb.reverse().toString()
    }

    private fun xmlEscape(raw: String): String =
        raw.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    private fun csvRow(vararg values: String): String =
        values.joinToString(",") { value ->
            val escaped = value.replace("\"", "\"\"")
            if (escaped.contains(',') || escaped.contains('"') || escaped.contains('\n')) {
                "\"$escaped\""
            } else {
                escaped
            }
        }

    private fun fmtNum(v: Double): String = String.format(Locale.US, "%.2f", v)
}
