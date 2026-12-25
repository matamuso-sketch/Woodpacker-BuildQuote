package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.data.BusinessSettingsEntity
import com.example.data.QuotationStatus
import com.example.data.QuotationWithItems
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object QuotationDocumentGenerator {

    private const val A4_WIDTH = 595
    private const val A4_HEIGHT = 842
    private const val MARGIN = 36f
    private const val CONTENT_WIDTH = A4_WIDTH - (MARGIN * 2f)

    // Color palette matching Forest Green, Wood Brown, Cream
    private val COLOR_PRIMARY = Color.parseColor("#0E3B26")
    private val COLOR_PRIMARY_DARK = Color.parseColor("#062819")
    private val COLOR_MUTED = Color.parseColor("#5E5A50")
    private val COLOR_WOOD = Color.parseColor("#8B4513")
    private val COLOR_ROW_ALT = Color.parseColor("#F7F0E2")
    private val COLOR_CARD_BG = Color.parseColor("#F2E9D6")
    private val COLOR_BORDER = Color.parseColor("#D9CCB2")
    private val COLOR_CREAM = Color.parseColor("#FAF4E6")
    private val COLOR_WHITE = Color.WHITE

    suspend fun generatePdfToCache(
        context: Context,
        quotation: QuotationWithItems,
        settings: BusinessSettingsEntity
    ): File = withContext(Dispatchers.IO) {
        generatePdfBlocking(context, quotation, settings)
    }

    fun generatePdfBlocking(
        context: Context,
        quotation: QuotationWithItems,
        settings: BusinessSettingsEntity
    ): File {
        val dir = File(context.cacheDir, "shared_quotes").apply { mkdirs() }
        val fileName = "${Formatters.safeFileName(quotation.quotation.quoteNumber)}_${Formatters.safeFileName(quotation.quotation.customerName)}.pdf"
        val file = File(dir, fileName)
        FileOutputStream(file).use { out ->
            writePdf(context, quotation, settings, out)
        }
        return file
    }

    suspend fun generatePdfToUri(
        context: Context,
        uri: Uri,
        quotation: QuotationWithItems,
        settings: BusinessSettingsEntity
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val stream = context.contentResolver.openOutputStream(uri) ?: return@withContext false
            stream.use { out ->
                writePdf(context, quotation, settings, out)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun generateImageToCache(
        context: Context,
        quotation: QuotationWithItems,
        settings: BusinessSettingsEntity
    ): File = withContext(Dispatchers.IO) {
        val scale = 2f
        val estimatedHeight = computeDynamicHeight(quotation, settings)
        val bitmapWidth = (A4_WIDTH * scale).toInt()
        val bitmapHeight = (estimatedHeight * scale).toInt()
        val bitmap = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)
        canvas.drawColor(COLOR_WHITE)

        val logo = loadLogoBitmap(settings.logoPath)
        drawFullSinglePage(canvas, estimatedHeight, quotation, settings, logo)
        logo?.recycle()

        val dir = File(context.cacheDir, "shared_quotes").apply { mkdirs() }
        val fileName = "${Formatters.safeFileName(quotation.quotation.quoteNumber)}_${Formatters.safeFileName(quotation.quotation.customerName)}.png"
        val file = File(dir, fileName)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        bitmap.recycle()
        file
    }

    private fun writePdf(
        context: Context,
        quotation: QuotationWithItems,
        settings: BusinessSettingsEntity,
        outputStream: java.io.OutputStream
    ) {
        val pdfDocument = PdfDocument()
        val logo = loadLogoBitmap(settings.logoPath)
        val items = quotation.sortedItems

        val pageInfoFirst = PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, 1).create()
        var page = pdfDocument.startPage(pageInfoFirst)
        var canvas = page.canvas
        var pageNumber = 1

        canvas.drawColor(COLOR_WHITE)
        var y = drawHeaderAndCustomer(canvas, quotation, settings, logo)
        y = drawTableHeader(canvas, y)

        val bottomReserved = 185f // Reserve for totals + footer on last page or footer space
        val minBreakY = A4_HEIGHT - 60f

        if (items.isEmpty()) {
            val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_MUTED
                textSize = 10f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
            }
            canvas.drawText("No line items added to this quotation.", MARGIN + 10f, y + 22f, emptyPaint)
            y += 40f
        } else {
            items.forEachIndexed { idx, item ->
                val rowHeight = measureItemRowHeight(item.description, item.category)
                if (y + rowHeight > minBreakY) {
                    drawPageFooter(canvas, A4_HEIGHT.toFloat(), settings, pageNumber)
                    pdfDocument.finishPage(page)

                    pageNumber++
                    val nextPageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNumber).create()
                    page = pdfDocument.startPage(nextPageInfo)
                    canvas = page.canvas
                    canvas.drawColor(COLOR_WHITE)
                    drawTopBar(canvas)
                    y = 32f
                    val contPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = COLOR_PRIMARY
                        textSize = 10f
                        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    }
                    canvas.drawText("${quotation.quotation.quoteNumber} — Continued (Page $pageNumber)", MARGIN, y, contPaint)
                    y += 14f
                    y = drawTableHeader(canvas, y)
                }
                drawItemRow(canvas, y, rowHeight, idx, item)
                y += rowHeight
            }
        }

        // Totals + terms block: check if fits on current page
        val totalsAndTermsHeight = measureTotalsAndTermsHeight(quotation.quotation.notesAndTerms)
        if (y + totalsAndTermsHeight > A4_HEIGHT - 48f) {
            drawPageFooter(canvas, A4_HEIGHT.toFloat(), settings, pageNumber)
            pdfDocument.finishPage(page)

            pageNumber++
            val nextPageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNumber).create()
            page = pdfDocument.startPage(nextPageInfo)
            canvas = page.canvas
            canvas.drawColor(COLOR_WHITE)
            drawTopBar(canvas)
            y = 40f
        }

        drawTotalsAndTerms(canvas, y + 14f, quotation, settings)
        drawPageFooter(canvas, A4_HEIGHT.toFloat(), settings, pageNumber)
        pdfDocument.finishPage(page)

        // Avoid unused warning
        @Suppress("UNUSED_VARIABLE")
        val _ignored = bottomReserved

        try {
            pdfDocument.writeTo(outputStream)
        } finally {
            pdfDocument.close()
            logo?.recycle()
        }
    }

    private fun computeDynamicHeight(
        quotation: QuotationWithItems,
        settings: BusinessSettingsEntity
    ): Float {
        var h = 230f // Header + customer block + table header
        val items = quotation.sortedItems
        if (items.isEmpty()) {
            h += 42f
        } else {
            items.forEach { item ->
                h += measureItemRowHeight(item.description, item.category)
            }
        }
        val notes = quotation.quotation.notesAndTerms.ifBlank { settings.defaultTerms }
        h += measureTotalsAndTermsHeight(notes) + 64f
        return maxOf(A4_HEIGHT.toFloat(), h)
    }

    private fun drawFullSinglePage(
        canvas: Canvas,
        pageHeight: Float,
        quotation: QuotationWithItems,
        settings: BusinessSettingsEntity,
        logo: Bitmap?
    ) {
        var y = drawHeaderAndCustomer(canvas, quotation, settings, logo)
        y = drawTableHeader(canvas, y)
        val items = quotation.sortedItems
        if (items.isEmpty()) {
            val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_MUTED
                textSize = 10f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
            }
            canvas.drawText("No line items added to this quotation.", MARGIN + 10f, y + 22f, emptyPaint)
            y += 40f
        } else {
            items.forEachIndexed { idx, item ->
                val rh = measureItemRowHeight(item.description, item.category)
                drawItemRow(canvas, y, rh, idx, item)
                y += rh
            }
        }
        drawTotalsAndTerms(canvas, y + 14f, quotation, settings)
        drawPageFooter(canvas, pageHeight, settings, 1)
    }

    private fun drawTopBar(canvas: Canvas) {
        val primaryPaint = Paint().apply { color = COLOR_PRIMARY }
        canvas.drawRect(0f, 0f, A4_WIDTH.toFloat(), 10f, primaryPaint)
        val accentPaint = Paint().apply { color = COLOR_WOOD }
        canvas.drawRect(0f, 10f, A4_WIDTH * 0.36f, 14f, accentPaint)
    }

    private fun drawHeaderAndCustomer(
        canvas: Canvas,
        quotation: QuotationWithItems,
        settings: BusinessSettingsEntity,
        logo: Bitmap?
    ): Float {
        drawTopBar(canvas)
        val q = quotation.quotation
        val userBusinessName = settings.businessName.trim().ifBlank { "My Business" }

        // User's own business logo or initials monogram (NEVER Wood Packer logo)
        val logoSize = 48f
        val topY = 34f
        val dst = RectF(MARGIN, topY, MARGIN + logoSize, topY + logoSize)
        if (logo != null) {
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_BORDER
                style = Paint.Style.STROKE
                strokeWidth = 0.8f
            }
            canvas.drawRoundRect(dst, 6f, 6f, borderPaint)
            canvas.save()
            val clipPath = android.graphics.Path().apply {
                addRoundRect(dst, 6f, 6f, android.graphics.Path.Direction.CW)
            }
            canvas.clipPath(clipPath)
            drawBitmapCenterCrop(canvas, logo, dst)
            canvas.restore()
        } else {
            val monogramBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_WOOD }
            canvas.drawRoundRect(dst, 8f, 8f, monogramBg)
            val initials = userBusinessName
                .split(Regex("\\s+"))
                .filter { it.isNotBlank() }
                .take(2)
                .mapNotNull { it.firstOrNull()?.uppercaseChar() }
                .joinToString("")
                .ifBlank { "MB" }
            val initPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_CREAM
                textSize = 18f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            canvas.drawText(initials, dst.centerX(), dst.centerY() + 6.5f, initPaint)
        }
        val textStartX = MARGIN + logoSize + 12f

        // User Business name & contact details
        val bizNamePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_PRIMARY_DARK
            textSize = 15f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bizNameLayout = StaticLayout.Builder.obtain(userBusinessName, 0, userBusinessName.length, bizNamePaint, 230)
            .setMaxLines(2)
            .build()
        canvas.save()
        canvas.translate(textStartX, topY)
        bizNameLayout.draw(canvas)
        canvas.restore()

        val contactPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 8.8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        var contactY = topY + bizNameLayout.height + 3f
        if (settings.ownerName.isNotBlank()) {
            canvas.drawText(settings.ownerName, textStartX, contactY + 7f, contactPaint)
            contactY += 11f
        }
        if (settings.phone.isNotBlank()) {
            canvas.drawText("Tel: ${settings.phone}", textStartX, contactY + 7f, contactPaint)
            contactY += 11f
        }
        if (settings.email.isNotBlank()) {
            canvas.drawText(settings.email, textStartX, contactY + 7f, contactPaint)
            contactY += 11f
        }
        if (settings.address.isNotBlank()) {
            canvas.drawText(settings.address, textStartX, contactY + 7f, contactPaint)
            contactY += 11f
        }

        // Right-aligned QUOTATION heading & metadata
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_PRIMARY
            textSize = 21f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.06f
        }
        canvas.drawText("QUOTATION", A4_WIDTH - MARGIN, topY + 18f, titlePaint)

        val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_WOOD
            textSize = 12f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText(q.quoteNumber, A4_WIDTH - MARGIN, topY + 34f, numPaint)

        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 8.5f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        canvas.drawText("Date: ${Formatters.date(q.issueDateMillis)}", A4_WIDTH - MARGIN, topY + 49f, metaPaint)
        canvas.drawText("Valid until: ${Formatters.date(q.validUntilMillis)}", A4_WIDTH - MARGIN, topY + 61f, metaPaint)

        val statusEnum = quotation.statusEnum
        val statusText = statusEnum.label.uppercase()
        val (statusBg, statusFg) = when (statusEnum) {
            QuotationStatus.DRAFT -> Color.parseColor("#F1F5F9") to Color.parseColor("#475569")
            QuotationStatus.SENT -> Color.parseColor("#DBEAFE") to Color.parseColor("#1D4ED8")
            QuotationStatus.ACCEPTED -> Color.parseColor("#DCFCE7") to Color.parseColor("#166534")
            QuotationStatus.REJECTED -> Color.parseColor("#FEE2E2") to Color.parseColor("#B91C1C")
        }
        val statusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = statusFg
            textSize = 8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val pillWidth = statusPaint.measureText(statusText) + 18f
        val pillRect = RectF(A4_WIDTH - MARGIN - pillWidth, topY + 67f, A4_WIDTH - MARGIN, topY + 82f)
        canvas.drawRoundRect(pillRect, 4f, 4f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = statusBg })
        canvas.drawText(statusText, pillRect.centerX(), pillRect.centerY() + 3f, statusPaint)

        // Divider
        val dividerY = maxOf(contactY, topY + 86f) + 10f
        val linePaint = Paint().apply {
            color = COLOR_BORDER
            strokeWidth = 0.8f
        }
        canvas.drawLine(MARGIN, dividerY, A4_WIDTH - MARGIN, dividerY, linePaint)

        // Prepared For Customer Box
        val boxTop = dividerY + 12f
        val boxHeight = 62f
        val boxRect = RectF(MARGIN, boxTop, A4_WIDTH - MARGIN, boxTop + boxHeight)
        canvas.drawRoundRect(boxRect, 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_CARD_BG })

        val accentBar = RectF(MARGIN, boxTop, MARGIN + 4f, boxTop + boxHeight)
        canvas.drawRoundRect(accentBar, 2f, 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_WOOD })

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_WOOD
            textSize = 7.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        canvas.drawText("PREPARED FOR", MARGIN + 14f, boxTop + 15f, labelPaint)

        val custNamePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_PRIMARY_DARK
            textSize = 12f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(
            q.customerName.ifBlank { "Cash / Walk-in Customer" },
            MARGIN + 14f,
            boxTop + 32f,
            custNamePaint
        )

        val custSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 9f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val phoneText = q.customerPhone.ifBlank { "—" }
        val addrText = q.customerAddress.ifBlank { "—" }
        canvas.drawText("Phone: $phoneText   |   Location: $addrText", MARGIN + 14f, boxTop + 48f, custSubPaint)

        // Currency badge on right of customer box
        val currPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_PRIMARY
            textSize = 8.5f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("CURRENCY: ${settings.currency.ifBlank { "USD" }}", A4_WIDTH - MARGIN - 14f, boxTop + 16f, currPaint)

        return boxTop + boxHeight + 16f
    }

    private fun drawTableHeader(canvas: Canvas, topY: Float): Float {
        val h = 24f
        val rect = RectF(MARGIN, topY, A4_WIDTH - MARGIN, topY + h)
        canvas.drawRect(rect, Paint().apply { color = COLOR_PRIMARY })

        val hdrPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_WHITE
            textSize = 7.8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.05f
        }
        val baseY = topY + 15.5f
        canvas.drawText("#", MARGIN + 8f, baseY, hdrPaint)
        canvas.drawText("DESCRIPTION", MARGIN + 28f, baseY, hdrPaint)

        hdrPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("QTY", MARGIN + 306f, baseY, hdrPaint)
        hdrPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("UNIT", MARGIN + 318f, baseY, hdrPaint)
        hdrPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("UNIT PRICE", MARGIN + 432f, baseY, hdrPaint)
        canvas.drawText("TOTAL (USD)", A4_WIDTH - MARGIN - 8f, baseY, hdrPaint)

        return topY + h
    }

    private fun measureItemRowHeight(description: String, category: String): Float {
        val descPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 9.2f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val layout = StaticLayout.Builder.obtain(description, 0, description.length, descPaint, 232)
            .build()
        val extraCategory = if (category.isNotBlank()) 10f else 0f
        return maxOf(28f, layout.height + extraCategory + 12f)
    }

    private fun drawItemRow(
        canvas: Canvas,
        topY: Float,
        rowHeight: Float,
        index: Int,
        item: com.example.data.QuotationItemEntity
    ) {
        if (index % 2 == 1) {
            canvas.drawRect(MARGIN, topY, A4_WIDTH - MARGIN, topY + rowHeight, Paint().apply { color = COLOR_ROW_ALT })
        }

        val numPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 8.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        canvas.drawText("${index + 1}", MARGIN + 8f, topY + 15f, numPaint)

        val descPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_PRIMARY_DARK
            textSize = 9.2f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val layout = StaticLayout.Builder.obtain(item.description, 0, item.description.length, descPaint, 232)
            .build()
        canvas.save()
        canvas.translate(MARGIN + 28f, topY + 6f)
        layout.draw(canvas)
        canvas.restore()

        if (item.category.isNotBlank()) {
            val catPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_MUTED
                textSize = 7.4f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            canvas.drawText(item.category, MARGIN + 28f, topY + 6f + layout.height + 8f, catPaint)
        }

        val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_PRIMARY_DARK
            textSize = 8.8f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(Formatters.quantity(item.quantity), MARGIN + 306f, topY + 16f, monoPaint)

        val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        canvas.drawText(item.unit, MARGIN + 318f, topY + 16f, unitPaint)

        canvas.drawText(Formatters.money(item.unitPrice), MARGIN + 432f, topY + 16f, monoPaint)

        monoPaint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        canvas.drawText(Formatters.money(item.lineTotal), A4_WIDTH - MARGIN - 8f, topY + 16f, monoPaint)

        val dividerPaint = Paint().apply {
            color = COLOR_BORDER
            strokeWidth = 0.5f
        }
        canvas.drawLine(MARGIN, topY + rowHeight, A4_WIDTH - MARGIN, topY + rowHeight, dividerPaint)
    }

    private fun measureTotalsAndTermsHeight(notesText: String): Float {
        val notesPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val safeNotes = notesText.ifBlank { " " }
        val layout = StaticLayout.Builder.obtain(safeNotes, 0, safeNotes.length, notesPaint, 260)
            .build()
        val leftH = 26f + layout.height
        val rightH = 112f
        return maxOf(leftH, rightH) + 28f
    }

    private fun drawTotalsAndTerms(
        canvas: Canvas,
        startY: Float,
        quotation: QuotationWithItems,
        settings: BusinessSettingsEntity
    ) {
        val q = quotation.quotation

        // Left side: Notes & Terms
        val notesLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_WOOD
            textSize = 7.8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        canvas.drawText("NOTES & TERMS", MARGIN, startY + 10f, notesLabelPaint)

        val notesText = q.notesAndTerms.ifBlank { settings.defaultTerms }
        val notesPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val notesLayout = StaticLayout.Builder.obtain(notesText, 0, notesText.length, notesPaint, 260)
            .setLineSpacing(2f, 1f)
            .build()
        canvas.save()
        canvas.translate(MARGIN, startY + 18f)
        notesLayout.draw(canvas)
        canvas.restore()

        // Right side: Totals summary box
        val rightBoxLeft = A4_WIDTH - MARGIN - 220f
        var ty = startY + 4f

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 9f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_PRIMARY_DARK
            textSize = 9.5f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }

        // Subtotal
        canvas.drawText("Subtotal", rightBoxLeft + 10f, ty + 10f, labelPaint)
        canvas.drawText(Formatters.money(quotation.subtotal), A4_WIDTH - MARGIN - 10f, ty + 10f, valuePaint)
        ty += 20f

        // Discount
        if (q.discountAmount > 0.0) {
            canvas.drawText("Discount", rightBoxLeft + 10f, ty + 10f, labelPaint)
            valuePaint.color = Color.parseColor("#C81E1E")
            canvas.drawText("-${Formatters.money(q.discountAmount)}", A4_WIDTH - MARGIN - 10f, ty + 10f, valuePaint)
            valuePaint.color = COLOR_PRIMARY_DARK
            ty += 20f
        }

        // Transport
        canvas.drawText("Transport / Delivery", rightBoxLeft + 10f, ty + 10f, labelPaint)
        canvas.drawText(Formatters.money(q.transportCost), A4_WIDTH - MARGIN - 10f, ty + 10f, valuePaint)
        ty += 22f

        // Grand total Forest Green banner
        val totalRect = RectF(rightBoxLeft, ty, A4_WIDTH - MARGIN, ty + 34f)
        canvas.drawRoundRect(totalRect, 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_PRIMARY })

        val totalLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D1FAE5")
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.06f
        }
        val totalValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_WHITE
            textSize = 13.5f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText("GRAND TOTAL", rightBoxLeft + 12f, totalRect.centerY() + 3.5f, totalLabelPaint)
        canvas.drawText(Formatters.money(quotation.grandTotal), A4_WIDTH - MARGIN - 12f, totalRect.centerY() + 5f, totalValPaint)
    }

    private fun drawPageFooter(
        canvas: Canvas,
        pageHeight: Float,
        settings: BusinessSettingsEntity,
        pageNumber: Int
    ) {
        val footerY = pageHeight - 28f
        canvas.drawLine(MARGIN, footerY - 12f, A4_WIDTH - MARGIN, footerY - 12f, Paint().apply {
            color = COLOR_BORDER
            strokeWidth = 0.6f
        })
        val userBiz = settings.businessName.trim().ifBlank { "My Business" }
        val footPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 7.4f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        canvas.drawText("Thank you for your business — $userBiz", MARGIN, footerY, footPaint)

        val brandFootPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8B8578")
            textSize = 6.8f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        canvas.drawText("Made with Wood Packer Build Quote", A4_WIDTH / 2f, footerY + 12f, brandFootPaint)

        footPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("Page $pageNumber", A4_WIDTH - MARGIN, footerY, footPaint)
    }

    private fun loadLogoBitmap(logoPath: String?): Bitmap? {
        return try {
            if (!logoPath.isNullOrBlank() && File(logoPath).exists()) {
                BitmapFactory.decodeFile(logoPath)
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun drawBitmapCenterCrop(canvas: Canvas, bitmap: Bitmap, dst: RectF) {
        val bw = bitmap.width.toFloat()
        val bh = bitmap.height.toFloat()
        val scale = maxOf(dst.width() / bw, dst.height() / bh)
        val sw = dst.width() / scale
        val sh = dst.height() / scale
        val left = (bw - sw) / 2f
        val top = (bh - sh) / 2f
        val src = android.graphics.Rect(left.toInt(), top.toInt(), (left + sw).toInt(), (top + sh).toInt())
        canvas.drawBitmap(bitmap, src, dst, Paint(Paint.FILTER_BITMAP_FLAG))
    }
}
