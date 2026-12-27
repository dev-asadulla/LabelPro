package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.model.Business
import com.example.data.model.Invoice
import com.example.data.model.InvoiceAlign
import com.example.data.model.InvoiceFontChoice
import com.example.data.model.InvoiceLayoutPreset
import com.example.data.model.InvoiceLogoPlacement
import com.example.data.model.InvoiceNumberPlacement
import com.example.data.model.InvoicePaperSize
import com.example.data.model.InvoiceTableStyle
import com.example.data.model.InvoiceTemplate
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

object InvoicePdfEngine {
    private const val A4_W = 595 // 210mm at 72 dpi
    private const val A4_H = 842 // 297mm at 72 dpi

    /**
     * Backward-compatible overload preserving existing callers.
     */
    fun generateInvoicePdf(
        context: Context,
        business: Business,
        invoice: Invoice,
        businessLogo: Bitmap? = null
    ): File = generateInvoicePdf(
        context = context,
        business = business,
        invoice = invoice,
        businessLogo = businessLogo,
        template = InvoiceTemplate(),
        dynamicQrBitmap = null
    )

    fun generateInvoicePdf(
        context: Context,
        business: Business,
        invoice: Invoice,
        businessLogo: Bitmap? = null,
        template: InvoiceTemplate = InvoiceTemplate(),
        dynamicQrBitmap: Bitmap? = null
    ): File {
        val paper = InvoicePaperSize.fromRaw(template.paperSize)
        val preset = InvoiceLayoutPreset.fromRaw(template.layoutPreset)
        return if (paper.isThermal || preset == InvoiceLayoutPreset.COMPACT_THERMAL) {
            generateThermalPdf(
                context = context,
                business = business,
                invoice = invoice,
                businessLogo = businessLogo,
                template = template,
                paper = if (paper.isThermal) paper else InvoicePaperSize.THERMAL_80MM,
                dynamicQrBitmap = dynamicQrBitmap
            )
        } else {
            generateA4Pdf(
                context = context,
                business = business,
                invoice = invoice,
                businessLogo = businessLogo,
                template = template,
                dynamicQrBitmap = dynamicQrBitmap
            )
        }
    }

    private fun generateA4Pdf(
        context: Context,
        business: Business,
        invoice: Invoice,
        businessLogo: Bitmap?,
        template: InvoiceTemplate,
        dynamicQrBitmap: Bitmap?
    ): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeNum = invoice.invoiceNumber.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "invoice" }
        val file = File(dir, "${safeNum}.pdf")

        val margin = 34f
        val contentW = A4_W - margin * 2f

        val primary = parseColor(template.primaryColorHex, "#0EA5E9")
        val secondary = parseColor(template.secondaryColorHex, "#0F172A")
        val headerBg = parseColor(template.headerBgHex, "#FFFFFF")
        val tableHeaderBg = parseColor(template.tableHeaderBgHex, "#0EA5E9")
        val tableRowBg = parseColor(template.tableRowBgHex, "#F8FAFC")
        val textColor = parseColor(template.textColorHex, "#0F172A")
        val totalColor = parseColor(template.totalHighlightHex, "#0284C7")
        val borderColor = parseColor(template.borderColorHex, "#CBD5E1")
        val footerBg = parseColor(template.footerBgHex, "#FFFFFF")
        val headerOnBg = contrastingText(headerBg, textColor)
        val headerMuted = if (isDark(headerBg)) Color.argb(210, 255, 255, 255) else adjustAlpha(secondary, 190)
        val tableHeaderFg = contrastingText(tableHeaderBg, Color.WHITE)
        val mutedText = adjustAlpha(secondary, 180)
        val footerOnBg = contrastingText(footerBg, mutedText)

        val fonts = loadFonts(context)
        val titleTf = pickFont(fonts, template.titleFont, template.titleBold, invoice.invoiceNumber + template.invoiceTitleText)
        val bizTf = pickFont(fonts, template.businessNameFont, template.businessNameBold, business.name + business.tagline)
        val bodyTf = pickFont(fonts, template.bodyFont, template.bodyBold, business.address + invoice.customerName + invoice.notes)
        val tableTf = pickFont(fonts, template.tableFont, false, invoice.items.joinToString("") { it.productName })
        val tableHdrTf = pickFont(fonts, template.tableFont, template.tableHeaderBold, "")
        val totalTf = pickFont(fonts, template.totalFont, template.totalBold, "")
        val monoTf = fonts.mono

        val preset = InvoiceLayoutPreset.fromRaw(template.layoutPreset)
        val logoPlace = InvoiceLogoPlacement.fromRaw(template.logoPlacement)
        val headerAlign = InvoiceAlign.fromRaw(template.headerAlignment)
        val numPlace = InvoiceNumberPlacement.fromRaw(template.invoiceNumberPlacement)
        val tableStyle = InvoiceTableStyle.fromRaw(template.tableStyle)
        val footerAlign = InvoiceAlign.fromRaw(template.footerAlignment)

        val pdf = PdfDocument()
        try {
            var pageNo = 1
            var page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, pageNo).create())
            var canvas = page.canvas

            fun drawHeader(c: Canvas): Float {
                val hasHeaderBanner = headerBg != Color.WHITE || preset == InvoiceLayoutPreset.PREMIUM_CORPORATE || preset == InvoiceLayoutPreset.COLORFUL_BUSINESS
                val topPad = if (hasHeaderBanner) 20f else margin
                var curY = topPad

                val logoSz = template.logoSizePt.coerceIn(24f, 68f)
                val showLogo = template.showLogo && businessLogo != null && logoPlace != InvoiceLogoPlacement.HIDDEN

                val bizLines = buildBusinessMetaLines(business, template)
                val bodySize = template.bodyFontSizeSp.coerceIn(7.5f, 12f)
                val bizSize = template.businessNameFontSizeSp.coerceIn(12f, 24f)
                val titleSize = template.titleFontSizeSp.coerceIn(14f, 28f)

                val invDateStr = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US)
                    .format(invoice.createdAt?.toDate() ?: Date())

                val estimatedLeftH = (if (template.showBusinessName) bizSize + 6f else 0f) +
                    (if (template.showTagline && business.tagline.isNotBlank()) bodySize + 5f else 0f) +
                    bizLines.size * (bodySize + 3.5f)
                val estimatedTopCenterLogoH = if (showLogo && logoPlace == InvoiceLogoPlacement.TOP_CENTER) logoSz + 8f else 0f
                val estimatedRightH = if (numPlace != InvoiceNumberPlacement.BELOW_HEADER) titleSize + 40f else 0f
                val headerBottom = topPad + max(
                    estimatedTopCenterLogoH + estimatedLeftH,
                    max(estimatedRightH, if (showLogo) logoSz + 6f else 0f)
                ) + (if (hasHeaderBanner) 18f else 10f)

                if (hasHeaderBanner) {
                    c.drawRect(0f, 0f, A4_W.toFloat(), headerBottom, Paint().apply { color = headerBg })
                    if (preset == InvoiceLayoutPreset.ELEGANT) {
                        c.drawRect(0f, headerBottom - 2.5f, A4_W.toFloat(), headerBottom, Paint().apply { color = primary })
                    }
                }

                // Draw logo
                var textStartX = margin
                var textMaxW = contentW - (if (numPlace == InvoiceNumberPlacement.TOP_RIGHT) 170f else 0f)
                if (showLogo && businessLogo != null) {
                    val scaled = Bitmap.createScaledBitmap(businessLogo, logoSz.roundToInt(), logoSz.roundToInt(), true)
                    when (logoPlace) {
                        InvoiceLogoPlacement.LEFT -> {
                            c.drawBitmap(scaled, margin, curY, null)
                            textStartX = margin + logoSz + 12f
                            textMaxW -= (logoSz + 12f)
                        }
                        InvoiceLogoPlacement.RIGHT -> {
                            c.drawBitmap(scaled, A4_W - margin - logoSz, curY, null)
                            textMaxW -= (logoSz + 12f)
                        }
                        InvoiceLogoPlacement.TOP_CENTER -> {
                            c.drawBitmap(scaled, (A4_W - logoSz) / 2f, curY, null)
                            curY += logoSz + 8f
                            textMaxW = contentW
                        }
                        InvoiceLogoPlacement.HIDDEN -> Unit
                    }
                }

                val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = headerOnBg
                    typeface = bizTf
                    textSize = bizSize
                    textAlign = toPaintAlign(headerAlign)
                }
                val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = headerMuted
                    typeface = pickFont(fonts, template.bodyFont, false, business.tagline)
                    textSize = (bodySize + 0.5f)
                    textAlign = toPaintAlign(headerAlign)
                }
                val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = headerMuted
                    typeface = bodyTf
                    textSize = bodySize - 0.5f
                    textAlign = toPaintAlign(headerAlign)
                }

                val bizAnchorX = when (headerAlign) {
                    InvoiceAlign.CENTER -> if (logoPlace == InvoiceLogoPlacement.TOP_CENTER) A4_W / 2f else textStartX + textMaxW / 2f
                    InvoiceAlign.RIGHT -> A4_W - margin
                    InvoiceAlign.LEFT -> if (numPlace == InvoiceNumberPlacement.TOP_LEFT) margin + 175f else textStartX
                }

                if (template.showBusinessName) {
                    c.drawText(ellipsize(business.name.ifBlank { "LabelPro Business" }, namePaint, textMaxW), bizAnchorX, curY + bizSize - 2f, namePaint)
                    curY += bizSize + 5f
                }
                if (template.showTagline && business.tagline.isNotBlank()) {
                    c.drawText(ellipsize(business.tagline, tagPaint, textMaxW), bizAnchorX, curY + bodySize - 2f, tagPaint)
                    curY += bodySize + 5f
                }
                bizLines.forEach { line ->
                    c.drawText(ellipsize(line, metaPaint, textMaxW), bizAnchorX, curY + bodySize - 2f, metaPaint)
                    curY += bodySize + 3.5f
                }

                // Invoice title & number badge
                if (numPlace != InvoiceNumberPlacement.BELOW_HEADER) {
                    val isRight = numPlace == InvoiceNumberPlacement.TOP_RIGHT
                    val badgeX = if (isRight) A4_W - margin else margin
                    val align = if (isRight) Paint.Align.RIGHT else Paint.Align.LEFT
                    val invLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = if (isDark(headerBg)) headerOnBg else primary
                        typeface = titleTf
                        textSize = titleSize
                        textAlign = align
                    }
                    val invMeta = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = headerOnBg
                        typeface = monoTf
                        textSize = 9.5f
                        textAlign = align
                    }
                    val invSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = headerMuted
                        typeface = bodyTf
                        textSize = 8.5f
                        textAlign = align
                    }
                    val by = topPad
                    c.drawText(template.invoiceTitleText.ifBlank { "INVOICE" }, badgeX, by + titleSize - 2f, invLabel)
                    c.drawText(invoice.invoiceNumber, badgeX, by + titleSize + 13f, invMeta)
                    c.drawText(invDateStr, badgeX, by + titleSize + 25f, invSub)
                    c.drawText("${invoice.status} • ${invoice.paymentStatus}", badgeX, by + titleSize + 36f, invSub)
                }

                var afterY = headerBottom
                if (!hasHeaderBanner) {
                    c.drawLine(margin, afterY, A4_W - margin, afterY, Paint().apply {
                        color = primary
                        strokeWidth = if (preset == InvoiceLayoutPreset.CLASSIC) 2f else 1.4f
                    })
                    afterY += 10f
                } else {
                    afterY += 12f
                }

                if (numPlace == InvoiceNumberPlacement.BELOW_HEADER) {
                    val stripPaint = Paint().apply { color = adjustAlpha(tableRowBg, 255) }
                    c.drawRoundRect(RectF(margin, afterY, A4_W - margin, afterY + 26f), 5f, 5f, stripPaint)
                    val leftP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primary; typeface = titleTf; textSize = 11f }
                    val midP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = textColor; typeface = monoTf; textSize = 9.2f; textAlign = Paint.Align.CENTER }
                    val rightP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = mutedText; typeface = bodyTf; textSize = 8.5f; textAlign = Paint.Align.RIGHT }
                    c.drawText(template.invoiceTitleText.ifBlank { "INVOICE" }, margin + 10f, afterY + 17f, leftP)
                    c.drawText(invoice.invoiceNumber, A4_W / 2f, afterY + 17f, midP)
                    c.drawText("$invDateStr • ${invoice.paymentStatus}", A4_W - margin - 10f, afterY + 17f, rightP)
                    afterY += 36f
                }
                return afterY
            }

            var y = drawHeader(canvas)

            // Customer & Payment section
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = mutedText; typeface = pickFont(fonts, template.bodyFont, true, ""); textSize = 8.2f }
            val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = textColor; typeface = bodyTf; textSize = template.bodyFontSizeSp.coerceIn(8f, 11.5f) }
            val boldVal = Paint(valuePaint).apply { typeface = pickFont(fonts, template.bodyFont, true, invoice.customerName) }

            if (template.showCustomerSection || template.showPaymentInfo) {
                val boxH = 48f
                cDrawBillBox(canvas, margin, y, A4_W - margin, y + boxH, tableRowBg, borderColor, preset == InvoiceLayoutPreset.CLASSIC)
                if (template.showCustomerSection) {
                    canvas.drawText("BILL TO", margin + 11f, y + 13f, labelPaint)
                    canvas.drawText(ellipsize(invoice.customerName.ifBlank { "Walk-in Customer" }, boldVal, 260f), margin + 11f, y + 28f, boldVal)
                    if (invoice.customerPhone.isNotBlank()) {
                        canvas.drawText(invoice.customerPhone, margin + 11f, y + 41f, valuePaint)
                    }
                }
                if (template.showPaymentInfo) {
                    val rl = Paint(labelPaint).apply { textAlign = Paint.Align.RIGHT }
                    val rv = Paint(valuePaint).apply { textAlign = Paint.Align.RIGHT }
                    canvas.drawText("PAYMENT", A4_W - margin - 11f, y + 13f, rl)
                    canvas.drawText("${invoice.paymentMethod} (${invoice.paymentStatus})", A4_W - margin - 11f, y + 28f, rv)
                    if (template.showTaxId && business.taxId.isNotBlank()) {
                        canvas.drawText("Tax/VAT: ${business.taxId}", A4_W - margin - 11f, y + 41f, rv)
                    }
                }
                y += boxH + 14f
            }

            // Product table
            val colNameX = margin + 8f
            val colQtyX = margin + contentW * 0.56f
            val colPriceX = margin + contentW * 0.70f
            val colDiscX = margin + contentW * 0.84f
            val colTotalX = A4_W - margin - 8f

            fun drawTableHeader(c: Canvas, topY: Float): Float {
                val h = 23f
                c.drawRect(margin, topY, A4_W - margin, topY + h, Paint().apply { color = tableHeaderBg })
                val th = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tableHeaderFg; typeface = tableHdrTf; textSize = template.tableFontSizeSp.coerceIn(7.5f, 11f) }
                val thR = Paint(th).apply { textAlign = Paint.Align.RIGHT }
                c.drawText("#  Item", colNameX, topY + 15f, th)
                c.drawText("Qty", colQtyX, topY + 15f, thR)
                c.drawText("Price", colPriceX, topY + 15f, thR)
                if (template.showItemDiscount) c.drawText("Disc", colDiscX, topY + 15f, thR)
                c.drawText("Total", colTotalX, topY + 15f, thR)
                return topY + h
            }

            y = drawTableHeader(canvas, y)
            val rowTextSize = template.tableFontSizeSp.coerceIn(7.2f, 11f)
            val rowP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = textColor; typeface = tableTf; textSize = rowTextSize }
            val rowPR = Paint(rowP).apply { textAlign = Paint.Align.RIGHT }
            val skuP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = mutedText; typeface = monoTf; textSize = max(6.5f, rowTextSize - 1.5f) }
            val divP = Paint().apply { color = borderColor; strokeWidth = 0.6f }
            val rowH = if (template.showItemSku) 28f else 21f

            invoice.items.forEachIndexed { idx, line ->
                if (y > A4_H - 130f) {
                    pdf.finishPage(page)
                    pageNo++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, pageNo).create())
                    canvas = page.canvas
                    y = drawHeader(canvas)
                    y = drawTableHeader(canvas, y)
                }
                if (tableStyle == InvoiceTableStyle.STRIPED && idx % 2 == 1) {
                    canvas.drawRect(margin, y, A4_W - margin, y + rowH, Paint().apply { color = tableRowBg })
                }
                if (tableStyle == InvoiceTableStyle.BORDERED) {
                    canvas.drawRect(
                        margin, y, A4_W - margin, y + rowH,
                        Paint().apply { color = borderColor; style = Paint.Style.STROKE; strokeWidth = 0.5f }
                    )
                }
                val itemTf = pickFont(fonts, template.tableFont, false, line.productName)
                rowP.typeface = itemTf
                val title = "${idx + 1}. ${line.productName}" + (if (line.variant.isNotBlank()) " (${line.variant})" else "")
                val nameMaxW = (colQtyX - colNameX) - 24f
                canvas.drawText(ellipsize(title, rowP, nameMaxW), colNameX, y + 12f, rowP)
                if (template.showItemSku) {
                    canvas.drawText(ellipsize(line.sku.ifBlank { "—" }, skuP, nameMaxW), colNameX + 11f, y + 22f, skuP)
                }
                val midY = if (template.showItemSku) y + 15f else y + 14f
                canvas.drawText("${line.quantity}", colQtyX, midY, rowPR)
                canvas.drawText(CurrencyFormatter.format(line.unitPrice, invoice.currency), colPriceX, midY, rowPR)
                if (template.showItemDiscount) {
                    val dStr = if (line.lineDiscountAmount > 0.0) "-${CurrencyFormatter.format(line.lineDiscountAmount, invoice.currency)}" else "—"
                    canvas.drawText(dStr, colDiscX, midY, rowPR)
                }
                canvas.drawText(CurrencyFormatter.format(line.lineTotal, invoice.currency), colTotalX, midY, rowPR)
                y += rowH
                if (tableStyle != InvoiceTableStyle.BORDERED) {
                    canvas.drawLine(margin, y, A4_W - margin, y, divP)
                }
            }

            // Ensure room for totals + QR + terms
            val termsLines = if (template.termsAndConditions.isNotBlank()) {
                wrapText(template.termsAndConditions, valuePaint, 290f).take(5)
            } else emptyList()
            val showQr = template.includeDynamicBusinessQr && dynamicQrBitmap != null
            val neededBottom = max(135f, if (showQr) template.qrSizePt + 55f else 0f) + termsLines.size * 12f + 46f
            if (y > A4_H - neededBottom - 20f) {
                pdf.finishPage(page)
                pageNo++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, pageNo).create())
                canvas = page.canvas
                y = margin
            }
            y += 16f

            // Totals section (right side)
            val totTopY = y
            val boxLeft = A4_W - margin - 224f
            val boxRight = A4_W - margin
            val totLbl = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = mutedText; typeface = bodyTf; textSize = 9.2f }
            val totVal = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = textColor; typeface = bodyTf; textSize = 9.2f; textAlign = Paint.Align.RIGHT }
            val grandSize = template.totalFontSizeSp.coerceIn(10f, 16f)
            val grandP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = totalColor; typeface = totalTf; textSize = grandSize }
            val grandVR = Paint(grandP).apply { textAlign = Paint.Align.RIGHT }

            fun totRow(lbl: String, amt: String) {
                canvas.drawText(lbl, boxLeft, y, totLbl)
                canvas.drawText(amt, boxRight, y, totVal)
                y += 14.5f
            }

            totRow("Subtotal (${invoice.totalQuantity} units)", CurrencyFormatter.format(invoice.subtotal, invoice.currency))
            if (invoice.invoiceDiscountAmount > 0.0) {
                totRow("Invoice Discount", "-${CurrencyFormatter.format(invoice.invoiceDiscountAmount, invoice.currency)}")
            }
            if (invoice.taxAmount > 0.0) {
                totRow("VAT / Tax (${invoice.taxPercent}%)", CurrencyFormatter.format(invoice.taxAmount, invoice.currency))
            }
            if (invoice.deliveryCharge > 0.0) {
                totRow("Delivery Charge", CurrencyFormatter.format(invoice.deliveryCharge, invoice.currency))
            }
            canvas.drawLine(boxLeft, y - 4f, boxRight, y - 4f, Paint().apply { color = totalColor; strokeWidth = 1.1f })
            y += 9f
            canvas.drawRect(boxLeft - 6f, y - grandSize - 1f, boxRight + 2f, y + 6f, Paint().apply { color = adjustAlpha(totalColor, 20) })
            canvas.drawText("Grand Total", boxLeft, y, grandP)
            canvas.drawText(CurrencyFormatter.format(invoice.grandTotal, invoice.currency), boxRight, y, grandVR)
            y += 18f
            totRow("Paid (${invoice.paymentMethod})", CurrencyFormatter.format(invoice.paidAmount, invoice.currency))
            totRow("Due Balance", CurrencyFormatter.format(invoice.dueAmount, invoice.currency))

            // Left column: QR + Notes + Terms
            var leftY = totTopY
            if (showQr && dynamicQrBitmap != null) {
                val qSize = template.qrSizePt.coerceIn(44f, 88f)
                val scaledQr = Bitmap.createScaledBitmap(dynamicQrBitmap, qSize.roundToInt(), qSize.roundToInt(), false)
                canvas.drawRoundRect(
                    RectF(margin, leftY - 4f, margin + qSize + 10f, leftY + qSize + 6f),
                    5f, 5f,
                    Paint().apply { color = Color.WHITE; style = Paint.Style.FILL }
                )
                canvas.drawRoundRect(
                    RectF(margin, leftY - 4f, margin + qSize + 10f, leftY + qSize + 6f),
                    5f, 5f,
                    Paint().apply { color = borderColor; style = Paint.Style.STROKE; strokeWidth = 0.7f }
                )
                canvas.drawBitmap(scaledQr, margin + 5f, leftY + 1f, null)
                val qrCapPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = textColor; typeface = pickFont(fonts, template.bodyFont, true, template.qrCaption); textSize = 8.2f }
                val qrSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = mutedText; typeface = bodyTf; textSize = 7.4f }
                val capLines = wrapText(template.qrCaption.ifBlank { "Scan for business profile" }, qrCapPaint, 185f).take(2)
                var capY = leftY + 18f
                capLines.forEach {
                    canvas.drawText(it, margin + qSize + 18f, capY, qrCapPaint)
                    capY += 11f
                }
                canvas.drawText("Contact • Links • Location", margin + qSize + 18f, capY + 2f, qrSubPaint)
                leftY += qSize + 18f
            }

            if (template.showNotes && invoice.notes.isNotBlank()) {
                canvas.drawText("NOTES", margin, leftY, labelPaint)
                leftY += 11f
                wrapText(invoice.notes, valuePaint, 285f).take(3).forEach { line ->
                    canvas.drawText(line, margin, leftY, valuePaint)
                    leftY += 11.5f
                }
                leftY += 6f
            }

            if (termsLines.isNotEmpty()) {
                canvas.drawText("TERMS & CONDITIONS", margin, leftY, labelPaint)
                leftY += 11f
                termsLines.forEach { line ->
                    canvas.drawText(line, margin, leftY, Paint(valuePaint).apply { textSize = 8.2f; color = mutedText })
                    leftY += 10.5f
                }
            }

            // Footer band
            if (template.showFooter) {
                val footerH = 44f
                val footerTop = A4_H - footerH
                if (footerBg != Color.WHITE) {
                    canvas.drawRect(0f, footerTop, A4_W.toFloat(), A4_H.toFloat(), Paint().apply { color = footerBg })
                }
                canvas.drawLine(margin, footerTop, A4_W - margin, footerTop, divP)
                val fx = when (footerAlign) {
                    InvoiceAlign.LEFT -> margin
                    InvoiceAlign.RIGHT -> A4_W - margin
                    InvoiceAlign.CENTER -> A4_W / 2f
                }
                val thankP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (isDark(footerBg)) footerOnBg else primary
                    typeface = pickFont(fonts, template.bodyFont, true, template.thankYouMessage)
                    textSize = 9.2f
                    textAlign = toPaintAlign(footerAlign)
                }
                val footSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = footerOnBg
                    typeface = bodyTf
                    textSize = 7.6f
                    textAlign = toPaintAlign(footerAlign)
                }
                val thanks = template.thankYouMessage.ifBlank { "Thank you for doing business with ${business.name.ifBlank { "us" }}!" }
                canvas.drawText(ellipsize(thanks, thankP, contentW), fx, footerTop + 17f, thankP)
                val custom = template.footerCustomText.trim()
                if (custom.isNotBlank()) {
                    canvas.drawText(ellipsize(custom, footSub, contentW), fx, footerTop + 30f, footSub)
                }
            }

            pdf.finishPage(page)
            FileOutputStream(file).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return file
    }

    private fun generateThermalPdf(
        context: Context,
        business: Business,
        invoice: Invoice,
        businessLogo: Bitmap?,
        template: InvoiceTemplate,
        paper: InvoicePaperSize,
        dynamicQrBitmap: Bitmap?
    ): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeNum = invoice.invoiceNumber.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "receipt" }
        val file = File(dir, "${safeNum}_receipt.pdf")

        val pageW = paper.widthPt
        val margin = if (paper == InvoicePaperSize.THERMAL_58MM) 8f else 12f
        val contentW = pageW - margin * 2f

        val fonts = loadFonts(context)
        val bodyTf = pickFont(fonts, template.bodyFont, false, business.name + invoice.customerName)
        val boldTf = pickFont(fonts, template.businessNameFont, true, business.name)
        val monoTf = fonts.mono
        val textColor = parseColor(template.textColorHex, "#000000")
        val primary = parseColor(template.primaryColorHex, "#000000")

        val showQr = template.includeDynamicBusinessQr && dynamicQrBitmap != null
        val qrSize = template.qrSizePt.coerceIn(44f, if (paper == InvoicePaperSize.THERMAL_58MM) 70f else 84f)
        val logoSz = template.logoSizePt.coerceIn(22f, 40f)
        val showLogo = template.showLogo && businessLogo != null && template.logoPlacement != InvoiceLogoPlacement.HIDDEN.name
        val metaLines = buildBusinessMetaLines(business, template)
        val dynamicHeight = (
            60f +
                (if (showLogo) logoSz + 8f else 0f) +
                metaLines.size * 10f +
                46f +
                invoice.items.size * 22f +
                96f +
                (if (showQr) qrSize + 24f else 0f) +
                (if (template.termsAndConditions.isNotBlank()) 36f else 0f) +
                40f
            ).roundToInt().coerceAtLeast(240)

        val pdf = PdfDocument()
        try {
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, dynamicHeight, 1).create())
            val c = page.canvas
            c.drawColor(Color.WHITE)

            var y = 14f
            val centerP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = textColor; typeface = bodyTf; textSize = 7.2f; textAlign = Paint.Align.CENTER }
            val boldC = Paint(centerP).apply { typeface = boldTf; textSize = if (paper == InvoicePaperSize.THERMAL_58MM) 9.5f else 11f }
            val leftP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = textColor; typeface = bodyTf; textSize = 6.9f }
            val rightP = Paint(leftP).apply { textAlign = Paint.Align.RIGHT }
            val boldL = Paint(leftP).apply { typeface = boldTf; textSize = 8.2f }
            val boldR = Paint(boldL).apply { textAlign = Paint.Align.RIGHT }
            val dashP = Paint().apply { color = Color.DKGRAY; strokeWidth = 0.6f }

            if (showLogo && businessLogo != null) {
                val scaled = Bitmap.createScaledBitmap(businessLogo, logoSz.roundToInt(), logoSz.roundToInt(), true)
                c.drawBitmap(scaled, (pageW - logoSz) / 2f, y, null)
                y += logoSz + 6f
            }
            if (template.showBusinessName) {
                c.drawText(ellipsize(business.name.ifBlank { "LabelPro" }, boldC, contentW), pageW / 2f, y + 8f, boldC)
                y += 12f
            }
            if (template.showTagline && business.tagline.isNotBlank()) {
                c.drawText(ellipsize(business.tagline, centerP, contentW), pageW / 2f, y + 6f, centerP)
                y += 9f
            }
            metaLines.forEach { line ->
                c.drawText(ellipsize(line, centerP, contentW), pageW / 2f, y + 6f, centerP)
                y += 9f
            }
            y += 4f
            c.drawLine(margin, y, pageW - margin, y, dashP)
            y += 10f

            val dt = SimpleDateFormat("dd/MM/yy HH:mm", Locale.US).format(invoice.createdAt?.toDate() ?: Date())
            c.drawText(invoice.invoiceNumber, margin, y, Paint(leftP).apply { typeface = monoTf })
            c.drawText(dt, pageW - margin, y, rightP)
            y += 10f
            if (template.showCustomerSection) {
                c.drawText(ellipsize("Cust: ${invoice.customerName}", leftP, contentW), margin, y, leftP)
                y += 10f
            }
            c.drawLine(margin, y, pageW - margin, y, dashP)
            y += 10f

            invoice.items.forEach { line ->
                val itemTf = pickFont(fonts, template.tableFont, false, line.productName)
                leftP.typeface = itemTf
                c.drawText(ellipsize(line.productName, leftP, contentW - 44f), margin, y, leftP)
                c.drawText(CurrencyFormatter.format(line.lineTotal, invoice.currency), pageW - margin, y, rightP)
                y += 9f
                val sub = "${line.quantity} x ${CurrencyFormatter.format(line.unitPrice, invoice.currency)}"
                c.drawText(sub, margin + 4f, y, Paint(leftP).apply { color = Color.DKGRAY; textSize = 6.2f })
                y += 11f
            }

            c.drawLine(margin, y - 2f, pageW - margin, y - 2f, dashP)
            y += 9f
            c.drawText("Subtotal", margin, y, leftP)
            c.drawText(CurrencyFormatter.format(invoice.subtotal, invoice.currency), pageW - margin, y, rightP)
            y += 10f
            if (invoice.invoiceDiscountAmount > 0.0) {
                c.drawText("Discount", margin, y, leftP)
                c.drawText("-${CurrencyFormatter.format(invoice.invoiceDiscountAmount, invoice.currency)}", pageW - margin, y, rightP)
                y += 10f
            }
            if (invoice.taxAmount > 0.0) {
                c.drawText("Tax (${invoice.taxPercent}%)", margin, y, leftP)
                c.drawText(CurrencyFormatter.format(invoice.taxAmount, invoice.currency), pageW - margin, y, rightP)
                y += 10f
            }
            if (invoice.deliveryCharge > 0.0) {
                c.drawText("Delivery", margin, y, leftP)
                c.drawText(CurrencyFormatter.format(invoice.deliveryCharge, invoice.currency), pageW - margin, y, rightP)
                y += 10f
            }
            c.drawLine(margin, y - 2f, pageW - margin, y - 2f, Paint().apply { color = primary; strokeWidth = 1f })
            y += 10f
            c.drawText("TOTAL", margin, y, boldL)
            c.drawText(CurrencyFormatter.format(invoice.grandTotal, invoice.currency), pageW - margin, y, boldR)
            y += 11f
            c.drawText("Paid (${invoice.paymentMethod})", margin, y, leftP)
            c.drawText(CurrencyFormatter.format(invoice.paidAmount, invoice.currency), pageW - margin, y, rightP)
            y += 10f
            if (invoice.dueAmount > 0.0) {
                c.drawText("Due", margin, y, boldL)
                c.drawText(CurrencyFormatter.format(invoice.dueAmount, invoice.currency), pageW - margin, y, boldR)
                y += 10f
            }

            if (showQr && dynamicQrBitmap != null) {
                y += 6f
                val scaledQr = Bitmap.createScaledBitmap(dynamicQrBitmap, qrSize.roundToInt(), qrSize.roundToInt(), false)
                c.drawBitmap(scaledQr, (pageW - qrSize) / 2f, y, null)
                y += qrSize + 9f
                c.drawText(ellipsize(template.qrCaption.ifBlank { "Scan for profile" }, centerP, contentW), pageW / 2f, y, centerP)
                y += 6f
            }
            if (template.showFooter) {
                y += 8f
                c.drawText(ellipsize(template.thankYouMessage.ifBlank { "Thank you!" }, centerP, contentW), pageW / 2f, y, centerP)
                if (template.footerCustomText.isNotBlank()) {
                    y += 9f
                    c.drawText(ellipsize(template.footerCustomText, centerP, contentW), pageW / 2f, y, centerP)
                }
            }

            pdf.finishPage(page)
            FileOutputStream(file).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return file
    }

    private fun buildBusinessMetaLines(business: Business, template: InvoiceTemplate): List<String> = buildList {
        val contact = buildList {
            if (template.showPhone && business.phone.isNotBlank()) add(business.phone)
            if (template.showWhatsapp && business.whatsapp.isNotBlank() && business.whatsapp != business.phone) add("WA: ${business.whatsapp}")
            if (template.showEmail && business.email.isNotBlank()) add(business.email)
        }.joinToString("  •  ")
        if (contact.isNotBlank()) add(contact)
        if (template.showAddress) {
            val addr = listOf(business.address, business.city, business.country).filter { it.isNotBlank() }.joinToString(", ")
            if (addr.isNotBlank()) add(addr)
        }
        val web = buildList {
            if (template.showWebsite && business.website.isNotBlank()) add(business.website)
            if (template.showFacebook && business.facebookUrl.isNotBlank()) add("FB: ${business.facebookUrl}")
            if (template.showInstagram && business.instagramUrl.isNotBlank()) add("IG: ${business.instagramUrl}")
            if (template.showYoutube && business.youtubeUrl.isNotBlank()) add("YT: ${business.youtubeUrl}")
            if (template.showTiktok && business.tiktokUrl.isNotBlank()) add("TT: ${business.tiktokUrl}")
            if (template.showMaps && business.mapsUrl.isNotBlank()) add("Map")
        }.joinToString("  •  ")
        if (web.isNotBlank()) add(web)
    }

    private data class FontPack(
        val bengali: Typeface,
        val jakarta: Typeface,
        val inter: Typeface,
        val mono: Typeface
    )

    private fun loadFonts(context: Context): FontPack {
        fun safe(resId: Int, fallback: Typeface): Typeface = try {
            ResourcesCompat.getFont(context, resId) ?: fallback
        } catch (_: Exception) {
            fallback
        }
        return FontPack(
            bengali = safe(R.font.noto_sans_bengali, Typeface.DEFAULT),
            jakarta = safe(R.font.plus_jakarta_sans, Typeface.DEFAULT),
            inter = safe(R.font.inter, Typeface.DEFAULT),
            mono = safe(R.font.jetbrains_mono, Typeface.MONOSPACE)
        )
    }

    private fun containsBengali(text: String): Boolean = text.any { it in '\u0980'..'\u09FF' }

    private fun pickFont(fonts: FontPack, choiceRaw: String, bold: Boolean, sampleText: String): Typeface {
        val base = if (containsBengali(sampleText)) {
            fonts.bengali
        } else when (InvoiceFontChoice.fromRaw(choiceRaw)) {
            InvoiceFontChoice.NOTO_SANS_BENGALI -> fonts.bengali
            InvoiceFontChoice.PLUS_JAKARTA_SANS -> fonts.jakarta
            InvoiceFontChoice.INTER -> fonts.inter
            InvoiceFontChoice.JETBRAINS_MONO -> fonts.mono
        }
        return Typeface.create(base, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun parseColor(hex: String, fallback: String): Int = try {
        Color.parseColor(QrPayloadEngine.sanitizeHexColor(hex, fallback))
    } catch (_: Exception) {
        Color.parseColor(fallback)
    }

    private fun isDark(color: Int): Boolean {
        val lum = (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255.0
        return lum < 0.52
    }

    private fun contrastingText(bg: Int, lightBgFallback: Int): Int =
        if (isDark(bg)) Color.WHITE else lightBgFallback

    private fun adjustAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun toPaintAlign(align: InvoiceAlign): Paint.Align = when (align) {
        InvoiceAlign.LEFT -> Paint.Align.LEFT
        InvoiceAlign.CENTER -> Paint.Align.CENTER
        InvoiceAlign.RIGHT -> Paint.Align.RIGHT
    }

    private fun cDrawBillBox(c: Canvas, l: Float, t: Float, r: Float, b: Float, bg: Int, border: Int, boxed: Boolean) {
        val rect = RectF(l, t, r, b)
        c.drawRoundRect(rect, if (boxed) 0f else 6f, if (boxed) 0f else 6f, Paint().apply { color = bg })
        if (boxed) {
            c.drawRect(rect, Paint().apply { color = border; style = Paint.Style.STROKE; strokeWidth = 0.8f })
        }
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val result = mutableListOf<String>()
        text.split("\n").forEach { para ->
            val words = para.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            if (words.isEmpty()) return@forEach
            var line = words.first()
            for (i in 1 until words.size) {
                val candidate = "$line ${words[i]}"
                if (paint.measureText(candidate) <= maxWidth) {
                    line = candidate
                } else {
                    result.add(line)
                    line = words[i]
                }
            }
            result.add(line)
        }
        return result
    }

    fun generateQrOrBarcodePdf(
        context: Context,
        title: String,
        subtitle: String,
        bitmap: Bitmap,
        outputName: String
    ): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, outputName.ifBlank { "labelpro_code.pdf" })
        val pdf = PdfDocument()
        try {
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, 1).create())
            val c = page.canvas
            c.drawColor(Color.WHITE)

            val titleP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                typeface = Typeface.DEFAULT_BOLD
                textSize = 18f
                textAlign = Paint.Align.CENTER
            }
            val subP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#475569")
                typeface = Typeface.MONOSPACE
                textSize = 11f
                textAlign = Paint.Align.CENTER
            }

            c.drawText(title, A4_W / 2f, 120f, titleP)
            val aspect = bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1)
            val targetW = if (aspect > 1.5f) 420f else 280f
            val targetH = targetW / aspect
            val left = (A4_W - targetW) / 2f
            val top = 160f
            c.drawBitmap(bitmap, null, RectF(left, top, left + targetW, top + targetH), null)
            c.drawText(subtitle.take(80), A4_W / 2f, top + targetH + 34f, subP)
            pdf.finishPage(page)
            FileOutputStream(file).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return file
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var t = text
        while (t.length > 2 && paint.measureText("$t…") > maxWidth) {
            t = t.dropLast(1)
        }
        return "$t…"
    }
}
