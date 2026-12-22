package com.example.core

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.model.BarcodeFormatType
import com.example.data.model.Business
import com.example.data.model.LabelFooterAlign
import com.example.data.model.LabelPresets
import com.example.data.model.LabelTemplate
import com.example.data.model.Product
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

enum class PdfLayoutMode(val label: String) {
    THERMAL("Thermal Roll"),
    A4_GRID("A4 Multi-Up Sheet")
}

data class LabelPrintItem(
    val product: Product,
    val quantity: Int
)

object PdfEngine {
    // Exact PostScript points per millimeter (72 pt / 25.4 mm)
    private const val PT_PER_MM = 72f / 25.4f
    private const val A4_WIDTH_MM = 210f
    private const val A4_HEIGHT_MM = 297f

    fun generateLabelPdf(
        context: Context,
        business: Business,
        template: LabelTemplate,
        items: List<LabelPrintItem>,
        layoutMode: PdfLayoutMode,
        businessLogo: Bitmap? = null,
        outputName: String = "labelpro_${System.currentTimeMillis()}.pdf"
    ): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, outputName)
        val banglaTypeface = try {
            ResourcesCompat.getFont(context, R.font.noto_sans_bengali) ?: Typeface.DEFAULT
        } catch (_: Exception) {
            Typeface.DEFAULT
        }
        val boldTypeface = Typeface.create(banglaTypeface, Typeface.BOLD)
        val monoTypeface = Typeface.MONOSPACE

        val expanded = buildList {
            items.forEach { item ->
                repeat(item.quantity.coerceIn(1, 500)) { add(item.product) }
            }
        }.ifEmpty { return file }

        val pdf = PdfDocument()
        try {
            val lwPt = (template.widthMm.coerceIn(15L, 210L) * PT_PER_MM)
            val lhPt = (template.heightMm.coerceIn(10L, 297L) * PT_PER_MM)

            if (layoutMode == PdfLayoutMode.THERMAL) {
                val pageW = lwPt.roundToInt().coerceAtLeast(42)
                val pageH = lhPt.roundToInt().coerceAtLeast(28)
                expanded.forEachIndexed { idx, prod ->
                    val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, idx + 1).create()
                    val page = pdf.startPage(pageInfo)
                    drawLabelOnCanvas(
                        page.canvas,
                        RectF(0f, 0f, pageW.toFloat(), pageH.toFloat()),
                        business,
                        template,
                        prod,
                        banglaTypeface,
                        boldTypeface,
                        monoTypeface,
                        businessLogo
                    )
                    pdf.finishPage(page)
                }
            } else {
                val pageW = (A4_WIDTH_MM * PT_PER_MM).roundToInt() // 595 pt
                val pageH = (A4_HEIGHT_MM * PT_PER_MM).roundToInt() // 842 pt
                val margin = 8f * PT_PER_MM
                val gap = 3f * PT_PER_MM
                val cols = max(1, floor((pageW - 2 * margin + gap) / (lwPt + gap)).toInt())
                val rows = max(1, floor((pageH - 2 * margin + gap) / (lhPt + gap)).toInt())
                val perPage = cols * rows
                val chunks = expanded.chunked(perPage)
                chunks.forEachIndexed { pageIdx, batch ->
                    val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, pageIdx + 1).create()
                    val page = pdf.startPage(pageInfo)
                    val canvas = page.canvas
                    canvas.drawColor(Color.WHITE)
                    batch.forEachIndexed { i, prod ->
                        val c = i % cols
                        val r = i / cols
                        val left = margin + c * (lwPt + gap)
                        val top = margin + r * (lhPt + gap)
                        drawLabelOnCanvas(
                            canvas,
                            RectF(left, top, left + lwPt, top + lhPt),
                            business,
                            template,
                            prod,
                            banglaTypeface,
                            boldTypeface,
                            monoTypeface,
                            businessLogo
                        )
                    }
                    pdf.finishPage(page)
                }
            }

            FileOutputStream(file).use { out -> pdf.writeTo(out) }
        } finally {
            pdf.close()
        }
        return file
    }

    /**
     * Exports one PDF per product inside a shareable ZIP archive for bulk workflows.
     */
    fun generateSeparatePdfsZip(
        context: Context,
        business: Business,
        template: LabelTemplate,
        items: List<LabelPrintItem>,
        layoutMode: PdfLayoutMode,
        businessLogo: Bitmap? = null,
        zipName: String = "labelpro_bulk_${System.currentTimeMillis()}.zip"
    ): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val zipFile = File(dir, zipName)
        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            items.forEachIndexed { idx, item ->
                val safeSku = item.product.sku.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "item_${idx + 1}" }
                val pdfFile = generateLabelPdf(
                    context = context,
                    business = business,
                    template = template,
                    items = listOf(item),
                    layoutMode = layoutMode,
                    businessLogo = businessLogo,
                    outputName = "${safeSku}_${item.quantity}x.pdf"
                )
                zos.putNextEntry(ZipEntry(pdfFile.name))
                FileInputStream(pdfFile).use { it.copyTo(zos) }
                zos.closeEntry()
                pdfFile.delete()
            }
        }
        return zipFile
    }

    private fun parseHex(hex: String, fallback: Int): Int = try {
        Color.parseColor(hex)
    } catch (_: Exception) {
        fallback
    }

    private fun drawLabelOnCanvas(
        canvas: Canvas,
        bounds: RectF,
        business: Business,
        template: LabelTemplate,
        product: Product,
        regularFont: Typeface,
        boldFont: Typeface,
        monoFont: Typeface,
        logoBitmap: Bitmap?
    ) {
        val colors = LabelPresets.resolveColors(template)
        val preset = colors.preset

        val hasHeader = (template.showBusinessName && business.name.isNotBlank()) ||
            (template.showLogo && logoBitmap != null)
        val footerText = buildFooterText(template, business)
        val hasFooter = footerText.isNotBlank()

        val spec = LabelLayoutEngine.compute(template, hasHeader = hasHeader, hasFooter = hasFooter)
        val sx = bounds.width() / spec.totalWidthMm
        val sy = bounds.height() / spec.totalHeightMm
        val scaleMin = minOf(sx, sy)

        fun toRect(r: LabelRect): RectF = RectF(
            bounds.left + r.left * sx,
            bounds.top + r.top * sy,
            bounds.left + r.right * sx,
            bounds.top + r.bottom * sy
        )

        val bgInt = parseHex(colors.bgHex, Color.WHITE)
        val textInt = parseHex(colors.textHex, Color.parseColor("#0F172A"))
        val secondaryInt = parseHex(colors.secondaryTextHex, Color.parseColor("#475569"))
        val accentInt = parseHex(colors.accentHex, Color.parseColor("#0EA5E9"))
        val borderInt = parseHex(colors.borderHex, Color.parseColor("#CBD5E1"))
        val headerBgInt = parseHex(colors.headerBgHex, accentInt)
        val headerTextInt = parseHex(colors.headerTextHex, Color.WHITE)
        val footerBgInt = parseHex(colors.footerBgHex, bgInt)
        val footerTextInt = parseHex(colors.footerTextHex, secondaryInt)
        val barcodeBgInt = parseHex(colors.barcodeBgHex, Color.WHITE)
        val qrBgInt = parseHex(colors.qrBgHex, Color.WHITE)

        // 1. Background (optional gradient — NEVER applied directly to barcode or QR!)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            if (colors.gradientEndHex != null) {
                shader = LinearGradient(
                    bounds.left, bounds.top, bounds.right, bounds.bottom,
                    bgInt, parseHex(colors.gradientEndHex, bgInt),
                    Shader.TileMode.CLAMP
                )
            } else {
                color = bgInt
            }
        }
        canvas.drawRect(bounds, bgPaint)

        // Border stroke
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = borderInt
            style = Paint.Style.STROKE
            strokeWidth = max(0.5f, preset.borderWidthMm * scaleMin)
        }
        canvas.drawRect(bounds, borderPaint)

        // 2. HEADER SECTION
        spec.headerRect?.let { hRectMm ->
            val hr = toRect(hRectMm)
            if (spec.hasHeaderBand) {
                val bandRect = RectF(bounds.left, bounds.top, bounds.right, hr.bottom)
                canvas.drawRect(bandRect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = headerBgInt })
            }
            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (spec.hasHeaderBand) headerTextInt else accentInt
                typeface = boldFont
                textSize = (hr.height() * 0.60f).coerceIn(4.2f, 9.5f)
            }
            var tx = hr.left + spec.marginsMm.innerPadding * sx * 0.4f
            if (template.showLogo && logoBitmap != null) {
                val ls = (hr.height() * 0.78f).coerceIn(5f, 16f)
                val scaled = Bitmap.createScaledBitmap(logoBitmap, ls.roundToInt().coerceAtLeast(1), ls.roundToInt().coerceAtLeast(1), true)
                canvas.drawBitmap(scaled, tx, hr.centerY() - ls / 2f, null)
                tx += ls + spec.marginsMm.innerPadding * sx * 0.5f
            }
            if (template.showBusinessName && business.name.isNotBlank()) {
                val title = if (preset.uppercaseHeader) business.name.uppercase() else business.name
                val fm = headerPaint.fontMetrics
                val baseY = hr.centerY() - (fm.ascent + fm.descent) / 2f
                canvas.drawText(ellipsize(title, headerPaint, (hr.right - tx).coerceAtLeast(6f)), tx, baseY, headerPaint)
            }
        }

        // 3. BODY SECTION (Product Name, SKU, Selling Price + Discount, optional Batch/Dates)
        val br = toRect(spec.bodyRect)
        val innerPadPx = spec.marginsMm.innerPadding * sx * 0.35f
        val bodyLeft = br.left + innerPadPx
        val bodyW = (br.width() - innerPadPx * 2f).coerceAtLeast(6f)
        var cursorY = br.top

        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textInt
            typeface = boldFont
            textSize = (bounds.height() * 0.105f).coerceIn(5.2f, 13f)
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryInt
            typeface = regularFont
            textSize = (bounds.height() * 0.068f).coerceIn(3.8f, 8.2f)
        }
        val pricePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentInt
            typeface = boldFont
            textSize = (bounds.height() * 0.118f).coerceIn(6.0f, 14f)
        }

        // Product name
        val lineGap = max(1.0f, spec.marginsMm.elementGap * sy * 0.35f)
        val nmFm = namePaint.fontMetrics
        if (cursorY + namePaint.textSize <= br.bottom + 2f) {
            canvas.drawText(ellipsize(product.name, namePaint, bodyW), bodyLeft, cursorY - nmFm.ascent, namePaint)
            cursorY += (nmFm.descent - nmFm.ascent) + lineGap
        }

        // Optional SKU line
        if (template.showSku && product.sku.isNotBlank() && cursorY + metaPaint.textSize <= br.bottom + 2f) {
            val mFm = metaPaint.fontMetrics
            canvas.drawText(ellipsize("SKU: ${product.sku}", metaPaint, bodyW), bodyLeft, cursorY - mFm.ascent, metaPaint)
            cursorY += (mFm.descent - mFm.ascent) + lineGap
        }

        // Price + optional discount
        if (template.showPrice && cursorY + pricePaint.textSize * 0.85f <= br.bottom + 2f) {
            val showDisc = template.showDiscount && product.discountPercent > 0.0
            val finalPrice = if (showDisc) product.discountedPrice else product.sellingPrice
            val priceStr = CurrencyFormatter.format(finalPrice, business.currency)
            val pFm = pricePaint.fontMetrics
            val baseline = cursorY - pFm.ascent
            canvas.drawText(priceStr, bodyLeft, baseline, pricePaint)
            if (showDisc) {
                val oldPaint = Paint(metaPaint).apply {
                    flags = flags or Paint.STRIKE_THRU_TEXT_FLAG
                }
                val oldStr = CurrencyFormatter.format(product.sellingPrice, business.currency)
                val oldX = bodyLeft + pricePaint.measureText(priceStr) + 3.5f
                if (oldX + oldPaint.measureText(oldStr) < bodyLeft + bodyW) {
                    canvas.drawText(oldStr, oldX, baseline, oldPaint)
                    val discX = oldX + oldPaint.measureText(oldStr) + 3.5f
                    val discStr = "-${product.discountPercent.toInt()}%"
                    if (discX + metaPaint.measureText(discStr) < bodyLeft + bodyW) {
                        canvas.drawText(discStr, discX, baseline, Paint(metaPaint).apply {
                            color = Color.parseColor("#DC2626")
                            typeface = boldFont
                        })
                    }
                }
            }
            cursorY += (pFm.descent - pFm.ascent) + lineGap
        }

        // Batch / MFG / EXP
        val metaParts = buildList {
            if (template.showBatch && product.batchNumber.isNotBlank()) add("B:${product.batchNumber}")
            if (template.showMfgDate && product.mfgDate.isNotBlank()) add("M:${product.mfgDate}")
            if (template.showExpiryDate && product.expiryDate.isNotBlank()) add("E:${product.expiryDate}")
        }
        if (metaParts.isNotEmpty() && cursorY + metaPaint.textSize <= br.bottom + 2f) {
            val mFm = metaPaint.fontMetrics
            canvas.drawText(ellipsize(metaParts.joinToString(" • "), metaPaint, bodyW), bodyLeft, cursorY - mFm.ascent, metaPaint)
        }

        // 4. BARCODE SECTION (solid crisp background, preserved aspect ratio)
        spec.barcodeRect?.let { bSlotMm ->
            val bSlot = toRect(bSlotMm)
            canvas.drawRect(bSlot, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = barcodeBgInt })
            val imgRect = spec.barcodeImageRect?.let(::toRect) ?: bSlot
            val fmt = BarcodeFormatType.fromRaw(product.barcodeFormat)
            val barBitmap = BarcodeEngine.renderBarcodeBitmap(
                value = product.barcode.ifBlank { product.sku.ifBlank { "LP-000001" } },
                type = fmt,
                widthPx = (imgRect.width() * 4f).roundToInt().coerceAtLeast(220),
                heightPx = (imgRect.height() * 4f).roundToInt().coerceAtLeast(60),
                fgColor = Color.BLACK,
                bgColor = barcodeBgInt
            )
            if (barBitmap != null) {
                canvas.drawBitmap(barBitmap, null, imgRect, null)
            }
            val codePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                typeface = monoFont
                textAlign = Paint.Align.CENTER
                textSize = (bounds.height() * 0.062f).coerceIn(3.8f, 7.0f)
            }
            val cFm = codePaint.fontMetrics
            val textBase = (bSlot.bottom - 1.2f).coerceAtLeast(imgRect.bottom - cFm.ascent * 0.8f)
            canvas.drawText(ellipsize(product.barcode, codePaint, bSlot.width() - 2f), bSlot.centerX(), textBase, codePaint)
        }

        // 5. QR SECTION (strictly square, solid crisp background, never overlaps text/barcode)
        spec.qrRect?.let { qSlotMm ->
            val qr = toRect(qSlotMm)
            val side = minOf(qr.width(), qr.height())
            val sq = RectF(
                qr.centerX() - side / 2f,
                qr.centerY() - side / 2f,
                qr.centerX() + side / 2f,
                qr.centerY() + side / 2f
            )
            canvas.drawRect(sq, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = qrBgInt })
            val padPx = max(1f, side * 0.05f)
            val innerSq = RectF(sq.left + padPx, sq.top + padPx, sq.right - padPx, sq.bottom - padPx)
            val payload = product.qrPayload.ifBlank { "${product.sku} | ${product.name} | ${product.barcode}" }
            val qrBitmap = BarcodeEngine.renderQrBitmap(
                content = payload,
                sizePx = 280,
                fgColor = Color.BLACK,
                bgColor = qrBgInt
            )
            if (qrBitmap != null) {
                canvas.drawBitmap(qrBitmap, null, innerSq, null)
            }
        }

        // 6. FOOTER SECTION (wrapped, Left / Center / Right aligned, inside printable bounds)
        spec.footerRect?.let { fRectMm ->
            val fr = toRect(fRectMm)
            if (spec.hasFooterBand) {
                canvas.drawRect(
                    RectF(bounds.left, fr.top, bounds.right, bounds.bottom),
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { color = footerBgInt }
                )
            }
            val align = when (spec.footerAlign) {
                LabelFooterAlign.LEFT -> Layout.Alignment.ALIGN_NORMAL
                LabelFooterAlign.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
                LabelFooterAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
            }
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = footerTextInt
                typeface = regularFont
                textSize = (fr.height() * 0.50f).coerceIn(3.6f, 7.2f)
            }
            val textW = (fr.width() - 2f).roundToInt().coerceAtLeast(10)
            val sl = StaticLayout.Builder.obtain(footerText, 0, footerText.length, tp, textW)
                .setAlignment(align)
                .setMaxLines(2)
                .build()
            canvas.save()
            canvas.clipRect(fr)
            val topY = fr.centerY() - sl.height / 2f
            canvas.translate(fr.left + 1f, topY.coerceAtLeast(fr.top))
            sl.draw(canvas)
            canvas.restore()
        }
    }

    fun buildFooterText(template: LabelTemplate, business: Business): String {
        val parts = buildList {
            if (template.customText.isNotBlank()) add(template.customText.trim())
            if (template.showFooterPhone && business.phone.isNotBlank()) add(business.phone.trim())
            if (template.showFooterWebsite && business.website.isNotBlank()) add(business.website.trim())
            if (template.showFooterEmail && business.email.isNotBlank()) add(business.email.trim())
            if (template.showFooterAddress && business.address.isNotBlank()) add(business.address.trim())
        }
        return parts.joinToString(" • ")
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var t = text
        while (t.length > 2 && paint.measureText("$t…") > maxWidth) {
            t = t.dropLast(1)
        }
        return "$t…"
    }

    fun sharePdf(context: Context, pdfFile: File) {
        val mime = if (pdfFile.name.endsWith(".zip", ignoreCase = true)) "application/zip" else "application/pdf"
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, if (mime == "application/zip") "Share PDFs (ZIP)" else "Share Label PDF"))
    }

    fun printPdf(context: Context, pdfFile: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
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
                val info = PrintDocumentInfo.Builder(jobName)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                if (destination == null) {
                    callback?.onWriteFailed("Missing print destination")
                    return
                }
                try {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(jobName, adapter, null)
    }
}
