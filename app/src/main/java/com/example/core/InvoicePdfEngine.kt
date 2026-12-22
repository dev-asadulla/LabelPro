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
    private const val MARGIN = 36f

    fun generateInvoicePdf(
        context: Context,
        business: Business,
        invoice: Invoice,
        businessLogo: Bitmap? = null
    ): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeNum = invoice.invoiceNumber.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "invoice" }
        val file = File(dir, "${safeNum}.pdf")

        val baseFont = try {
            ResourcesCompat.getFont(context, R.font.noto_sans_bengali) ?: Typeface.DEFAULT
        } catch (_: Exception) {
            Typeface.DEFAULT
        }
        val boldFont = Typeface.create(baseFont, Typeface.BOLD)
        val monoFont = Typeface.MONOSPACE

        val accent = Color.parseColor("#0EA5E9")
        val darkText = Color.parseColor("#0F172A")
        val mutedText = Color.parseColor("#475569")
        val lineColor = Color.parseColor("#CBD5E1")
        val softBg = Color.parseColor("#F1F5F9")

        val pdf = PdfDocument()
        try {
            var pageNo = 1
            var page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, pageNo).create())
            var canvas = page.canvas
            var y = MARGIN

            fun drawHeader(c: Canvas): Float {
                var cy = MARGIN
                var tx = MARGIN
                if (businessLogo != null) {
                    val sz = 44f
                    val scaled = Bitmap.createScaledBitmap(businessLogo, sz.roundToInt(), sz.roundToInt(), true)
                    c.drawBitmap(scaled, MARGIN, cy, null)
                    tx += sz + 12f
                }
                val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = darkText
                    typeface = boldFont
                    textSize = 18f
                }
                val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = mutedText
                    typeface = baseFont
                    textSize = 9.5f
                }
                c.drawText(business.name.ifBlank { "LabelPro Business" }, tx, cy + 16f, titlePaint)
                var metaY = cy + 29f
                val contactLine = listOfNotNull(
                    business.phone.takeIf { it.isNotBlank() },
                    business.email.takeIf { it.isNotBlank() }
                ).joinToString("  •  ")
                if (contactLine.isNotBlank()) {
                    c.drawText(ellipsize(contactLine, subPaint, 300f), tx, metaY, subPaint)
                    metaY += 12f
                }
                val addrLine = listOf(business.address, business.city, business.country).filter { it.isNotBlank() }.joinToString(", ")
                if (addrLine.isNotBlank()) {
                    c.drawText(ellipsize(addrLine, subPaint, 300f), tx, metaY, subPaint)
                    metaY += 12f
                }
                if (business.website.isNotBlank()) {
                    c.drawText(ellipsize(business.website, subPaint, 300f), tx, metaY, subPaint)
                    metaY += 12f
                }

                // Right-side INVOICE badge
                val invLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accent
                    typeface = boldFont
                    textSize = 20f
                    textAlign = Paint.Align.RIGHT
                }
                val rightSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = darkText
                    typeface = monoFont
                    textSize = 10f
                    textAlign = Paint.Align.RIGHT
                }
                val rightMuted = Paint(subPaint).apply { textAlign = Paint.Align.RIGHT }
                c.drawText("INVOICE", A4_W - MARGIN, cy + 18f, invLabel)
                c.drawText(invoice.invoiceNumber, A4_W - MARGIN, cy + 32f, rightSub)
                val dt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(invoice.createdAt?.toDate() ?: Date())
                c.drawText(dt, A4_W - MARGIN, cy + 44f, rightMuted)
                c.drawText("Status: ${invoice.status} / ${invoice.paymentStatus}", A4_W - MARGIN, cy + 56f, rightMuted)

                cy = max(metaY, cy + 66f) + 10f
                c.drawLine(MARGIN, cy, A4_W - MARGIN, cy, Paint().apply { color = accent; strokeWidth = 1.6f })
                return cy + 14f
            }

            y = drawHeader(canvas)

            // Bill To box
            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = mutedText; typeface = boldFont; textSize = 9f }
            val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = darkText; typeface = baseFont; textSize = 10.5f }
            val boldVal = Paint(valuePaint).apply { typeface = boldFont }

            canvas.drawRoundRect(RectF(MARGIN, y, A4_W - MARGIN, y + 46f), 6f, 6f, Paint().apply { color = softBg })
            canvas.drawText("BILL TO", MARGIN + 12f, y + 14f, labelPaint)
            canvas.drawText(invoice.customerName.ifBlank { "Walk-in Customer" }, MARGIN + 12f, y + 29f, boldVal)
            if (invoice.customerPhone.isNotBlank()) {
                canvas.drawText("Phone: ${invoice.customerPhone}", MARGIN + 12f, y + 41f, valuePaint)
            }
            val rightLabel = Paint(labelPaint).apply { textAlign = Paint.Align.RIGHT }
            val rightVal = Paint(valuePaint).apply { textAlign = Paint.Align.RIGHT }
            canvas.drawText("PAYMENT METHOD", A4_W - MARGIN - 12f, y + 14f, rightLabel)
            canvas.drawText(invoice.paymentMethod, A4_W - MARGIN - 12f, y + 29f, rightVal)
            if (business.taxId.isNotBlank()) {
                canvas.drawText("VAT/Tax ID: ${business.taxId}", A4_W - MARGIN - 12f, y + 41f, rightVal)
            }
            y += 62f

            // Table columns
            val colNameX = MARGIN + 8f
            val colQtyX = MARGIN + 290f
            val colPriceX = MARGIN + 355f
            val colDiscX = MARGIN + 425f
            val colTotalX = A4_W - MARGIN - 8f

            fun drawTableHeader(c: Canvas, topY: Float): Float {
                c.drawRect(MARGIN, topY, A4_W - MARGIN, topY + 22f, Paint().apply { color = accent })
                val th = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; typeface = boldFont; textSize = 9.5f }
                val thR = Paint(th).apply { textAlign = Paint.Align.RIGHT }
                c.drawText("#  Item / SKU", colNameX, topY + 14f, th)
                c.drawText("Qty", colQtyX, topY + 14f, thR)
                c.drawText("Price", colPriceX, topY + 14f, thR)
                c.drawText("Disc", colDiscX, topY + 14f, thR)
                c.drawText("Total", colTotalX, topY + 14f, thR)
                return topY + 24f
            }

            y = drawTableHeader(canvas, y)
            val rowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = darkText; typeface = baseFont; textSize = 9.2f }
            val rowPaintR = Paint(rowPaint).apply { textAlign = Paint.Align.RIGHT }
            val skuPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = mutedText; typeface = monoFont; textSize = 7.8f }
            val divPaint = Paint().apply { color = lineColor; strokeWidth = 0.6f }

            invoice.items.forEachIndexed { idx, line ->
                if (y > A4_H - 120f) {
                    pdf.finishPage(page)
                    pageNo++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, pageNo).create())
                    canvas = page.canvas
                    y = drawHeader(canvas)
                    y = drawTableHeader(canvas, y)
                }
                if (idx % 2 == 1) {
                    canvas.drawRect(MARGIN, y, A4_W - MARGIN, y + 26f, Paint().apply { color = Color.parseColor("#F8FAFC") })
                }
                val title = "${idx + 1}. ${line.productName}" + (if (line.variant.isNotBlank()) " (${line.variant})" else "")
                canvas.drawText(ellipsize(title, rowPaint, 248f), colNameX, y + 11f, rowPaint)
                canvas.drawText(ellipsize(line.sku.ifBlank { "—" }, skuPaint, 240f), colNameX + 12f, y + 21f, skuPaint)
                canvas.drawText("${line.quantity}", colQtyX, y + 14f, rowPaintR)
                canvas.drawText(CurrencyFormatter.format(line.unitPrice, invoice.currency), colPriceX, y + 14f, rowPaintR)
                val discStr = if (line.lineDiscountAmount > 0.0) "-${CurrencyFormatter.format(line.lineDiscountAmount, invoice.currency)}" else "—"
                canvas.drawText(discStr, colDiscX, y + 14f, rowPaintR)
                canvas.drawText(CurrencyFormatter.format(line.lineTotal, invoice.currency), colTotalX, y + 14f, rowPaintR)
                y += 26f
                canvas.drawLine(MARGIN, y, A4_W - MARGIN, y, divPaint)
            }

            if (y > A4_H - 170f) {
                pdf.finishPage(page)
                pageNo++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_W, A4_H, pageNo).create())
                canvas = page.canvas
                y = MARGIN
            }
            y += 14f

            // Totals box (right-aligned)
            val boxLeft = A4_W - MARGIN - 220f
            val boxRight = A4_W - MARGIN
            val totLabel = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = mutedText; typeface = baseFont; textSize = 9.5f }
            val totVal = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = darkText; typeface = baseFont; textSize = 9.5f; textAlign = Paint.Align.RIGHT }
            val grandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent; typeface = boldFont; textSize = 12f }
            val grandVal = Paint(grandPaint).apply { textAlign = Paint.Align.RIGHT }

            fun row(lbl: String, amt: String) {
                canvas.drawText(lbl, boxLeft, y, totLabel)
                canvas.drawText(amt, boxRight, y, totVal)
                y += 15f
            }

            row("Subtotal (${invoice.totalQuantity} units)", CurrencyFormatter.format(invoice.subtotal, invoice.currency))
            if (invoice.invoiceDiscountAmount > 0.0) {
                row("Invoice Discount", "-${CurrencyFormatter.format(invoice.invoiceDiscountAmount, invoice.currency)}")
            }
            if (invoice.taxAmount > 0.0) {
                row("VAT / Tax (${invoice.taxPercent}%)", CurrencyFormatter.format(invoice.taxAmount, invoice.currency))
            }
            if (invoice.deliveryCharge > 0.0) {
                row("Delivery Charge", CurrencyFormatter.format(invoice.deliveryCharge, invoice.currency))
            }
            canvas.drawLine(boxLeft, y - 4f, boxRight, y - 4f, divPaint)
            y += 6f
            canvas.drawText("Grand Total", boxLeft, y, grandPaint)
            canvas.drawText(CurrencyFormatter.format(invoice.grandTotal, invoice.currency), boxRight, y, grandVal)
            y += 18f
            row("Paid (${invoice.paymentMethod})", CurrencyFormatter.format(invoice.paidAmount, invoice.currency))
            row("Due Balance", CurrencyFormatter.format(invoice.dueAmount, invoice.currency))

            if (invoice.notes.isNotBlank()) {
                val noteY = y - 70f
                if (noteY > MARGIN) {
                    canvas.drawText("Notes:", MARGIN, noteY, labelPaint)
                    canvas.drawText(ellipsize(invoice.notes, valuePaint, 280f), MARGIN, noteY + 14f, valuePaint)
                }
            }

            // Footer
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = mutedText
                typeface = baseFont
                textSize = 8.5f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(
                "Thank you for doing business with ${business.name.ifBlank { "us" }}!",
                A4_W / 2f,
                A4_H - 28f,
                footerPaint
            )

            pdf.finishPage(page)
            FileOutputStream(file).use { pdf.writeTo(it) }
        } finally {
            pdf.close()
        }
        return file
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
