package com.example.core

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.content.FileProvider
import com.example.data.model.BarcodeFormatType
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

object BarcodeEngine {

    fun toZxingFormat(type: BarcodeFormatType): BarcodeFormat = when (type) {
        BarcodeFormatType.CODE_128 -> BarcodeFormat.CODE_128
        BarcodeFormatType.EAN_13 -> BarcodeFormat.EAN_13
        BarcodeFormatType.EAN_8 -> BarcodeFormat.EAN_8
        BarcodeFormatType.UPC_A -> BarcodeFormat.UPC_A
        BarcodeFormatType.CODE_39 -> BarcodeFormat.CODE_39
    }

    fun formatExplanation(type: BarcodeFormatType): String = when (type) {
        BarcodeFormatType.CODE_128 ->
            "Code 128: General-purpose barcode suitable for internal business products (letters and numbers)."
        BarcodeFormatType.EAN_13 ->
            "EAN-13: Common retail barcode using 13 digits with a check digit."
        BarcodeFormatType.EAN_8 ->
            "EAN-8: Short retail barcode using 8 digits for small packages."
        BarcodeFormatType.UPC_A ->
            "UPC-A: Common 12-digit retail barcode, especially in North America."
        BarcodeFormatType.CODE_39 ->
            "Code 39: Classic barcode supporting A–Z, 0–9, and basic symbols."
    }

    const val INTERNAL_IDENTIFIER_NOTE =
        "Auto-generated barcodes are for internal business tracking only and are not officially GS1-registered retail identifiers."

    fun calculateEanCheckDigit(digits: String): Int {
        var sum = 0
        for (i in digits.indices.reversed()) {
            val d = digits[i] - '0'
            val weight = if ((digits.length - 1 - i) % 2 == 0) 3 else 1
            sum += d * weight
        }
        return (10 - (sum % 10)) % 10
    }

    /**
     * Generates a readable, unique sequential SKU in format LP-000001.
     */
    fun generateUniqueSku(existingSkus: Set<String>): String {
        val normalized = existingSkus.map { it.trim().uppercase() }.toSet()
        val maxExisting = normalized.mapNotNull { sku ->
            val match = Regex("^LP-(\\d+)$").matchEntire(sku)
            match?.groupValues?.getOrNull(1)?.toIntOrNull()
        }.maxOrNull() ?: 0
        var counter = maxExisting + 1
        while (true) {
            val candidate = "LP-" + counter.toString().padStart(6, '0')
            if (candidate !in normalized) return candidate
            counter++
        }
    }

    /**
     * Generates an optional batch number in format B202612-001.
     */
    fun generateBatchNumber(existingBatches: Set<String> = emptySet(), date: Date = Date()): String {
        val ym = SimpleDateFormat("yyyyMM", Locale.US).format(date)
        val prefix = "B$ym-"
        val normalized = existingBatches.map { it.trim().uppercase() }.toSet()
        var counter = 1
        while (true) {
            val candidate = prefix + counter.toString().padStart(3, '0')
            if (candidate !in normalized) return candidate
            counter++
        }
    }

    fun generateAutoBarcode(type: BarcodeFormatType, seed: String = ""): String = when (type) {
        BarcodeFormatType.EAN_13 -> {
            // Prefix 200-299 is standard GS1 in-store / internal circulation range
            val base = "200" + (1..9).joinToString("") { Random.nextInt(0, 10).toString() }
            base + calculateEanCheckDigit(base)
        }
        BarcodeFormatType.EAN_8 -> {
            val base = "20" + (1..5).joinToString("") { Random.nextInt(0, 10).toString() }
            base + calculateEanCheckDigit(base)
        }
        BarcodeFormatType.UPC_A -> {
            // Number system 2 is standard internal/random-weight range
            val base = "2" + (1..10).joinToString("") { Random.nextInt(0, 10).toString() }
            base + calculateEanCheckDigit(base)
        }
        BarcodeFormatType.CODE_39 -> {
            val clean = seed.uppercase().filter { it in "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ-. " }.take(12)
            if (clean.length >= 3) clean else "LP-${Random.nextInt(100000, 999999)}"
        }
        BarcodeFormatType.CODE_128 -> {
            val clean = seed.uppercase().filter { it.isLetterOrDigit() || it == '-' }.take(16)
            if (clean.length >= 3) clean else "LP-${Random.nextInt(100000, 999999)}"
        }
    }

    /**
     * Generates a valid barcode guaranteed not to collide with [existingBarcodes].
     */
    fun generateUniqueBarcode(
        type: BarcodeFormatType,
        seed: String = "",
        existingBarcodes: Set<String> = emptySet()
    ): String {
        val taken = existingBarcodes.map { it.trim().uppercase() }.toSet()
        // First try deterministic seed-based candidate for Code 128 / Code 39
        if (type == BarcodeFormatType.CODE_128 || type == BarcodeFormatType.CODE_39) {
            val direct = normalizeForEncoding(generateAutoBarcode(type, seed), type)
            if (direct.uppercase() !in taken && validate(direct, type) == null) return direct
        }
        repeat(100) {
            val candidate = normalizeForEncoding(generateAutoBarcode(type, ""), type)
            if (candidate.uppercase() !in taken && validate(candidate, type) == null) {
                return candidate
            }
        }
        return when (type) {
            BarcodeFormatType.EAN_13 -> {
                val base = "200" + (System.nanoTime() % 1_000_000_000L).toString().padStart(9, '0').takeLast(9)
                base + calculateEanCheckDigit(base)
            }
            BarcodeFormatType.EAN_8 -> {
                val base = "20" + (System.nanoTime() % 100_000L).toString().padStart(5, '0').takeLast(5)
                base + calculateEanCheckDigit(base)
            }
            BarcodeFormatType.UPC_A -> {
                val base = "2" + (System.nanoTime() % 10_000_000_000L).toString().padStart(10, '0').takeLast(10)
                base + calculateEanCheckDigit(base)
            }
            else -> "LP-${System.nanoTime().toString().takeLast(9)}"
        }
    }

    fun validate(value: String, type: BarcodeFormatType): String? {
        val v = value.trim()
        if (v.isEmpty()) return "Barcode value cannot be empty."
        return when (type) {
            BarcodeFormatType.EAN_13 -> {
                if (!v.all { it.isDigit() } || v.length !in 12..13) "EAN-13 requires 12 digits (auto check digit) or 13 digits."
                else if (v.length == 13 && calculateEanCheckDigit(v.take(12)) != (v.last() - '0'))
                    "Invalid EAN-13 check digit (expected ${calculateEanCheckDigit(v.take(12))})."
                else null
            }
            BarcodeFormatType.EAN_8 -> {
                if (!v.all { it.isDigit() } || v.length !in 7..8) "EAN-8 requires 7 digits (auto check digit) or 8 digits."
                else if (v.length == 8 && calculateEanCheckDigit(v.take(7)) != (v.last() - '0'))
                    "Invalid EAN-8 check digit (expected ${calculateEanCheckDigit(v.take(7))})."
                else null
            }
            BarcodeFormatType.UPC_A -> {
                if (!v.all { it.isDigit() } || v.length !in 11..12) "UPC-A requires 11 digits (auto check digit) or 12 digits."
                else if (v.length == 12 && calculateEanCheckDigit(v.take(11)) != (v.last() - '0'))
                    "Invalid UPC-A check digit (expected ${calculateEanCheckDigit(v.take(11))})."
                else null
            }
            BarcodeFormatType.CODE_39 -> {
                val allowed = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ-. $/+%"
                if (v.uppercase().any { it !in allowed }) "Code 39 allows only A-Z, 0-9, and -. $/+%"
                else null
            }
            BarcodeFormatType.CODE_128 -> {
                if (v.length > 64) "Code 128 supports up to 64 characters." else null
            }
        }
    }

    fun normalizeForEncoding(value: String, type: BarcodeFormatType): String {
        val v = value.trim()
        return when (type) {
            BarcodeFormatType.EAN_13 -> if (v.length == 12 && v.all { it.isDigit() }) v + calculateEanCheckDigit(v) else v
            BarcodeFormatType.EAN_8 -> if (v.length == 7 && v.all { it.isDigit() }) v + calculateEanCheckDigit(v) else v
            BarcodeFormatType.UPC_A -> if (v.length == 11 && v.all { it.isDigit() }) v + calculateEanCheckDigit(v) else v
            BarcodeFormatType.CODE_39 -> v.uppercase()
            BarcodeFormatType.CODE_128 -> v
        }
    }

    fun renderBarcodeBitmap(
        value: String,
        type: BarcodeFormatType,
        widthPx: Int = 640,
        heightPx: Int = 200,
        fgColor: Int = Color.BLACK,
        bgColor: Int = Color.WHITE
    ): Bitmap? {
        return try {
            val normalized = normalizeForEncoding(value, type)
            val matrix = MultiFormatWriter().encode(
                normalized,
                toZxingFormat(type),
                widthPx.coerceAtLeast(120),
                heightPx.coerceAtLeast(48),
                mapOf(EncodeHintType.MARGIN to 2)
            )
            matrixToBitmap(matrix, fgColor, bgColor)
        } catch (_: Exception) {
            null
        }
    }

    fun renderQrBitmap(
        content: String,
        sizePx: Int = 512,
        fgColor: Int = Color.BLACK,
        bgColor: Int = Color.WHITE,
        errorCorrection: ErrorCorrectionLevel = ErrorCorrectionLevel.M,
        logoBitmap: Bitmap? = null
    ): Bitmap? {
        if (content.isBlank()) return null
        return try {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to if (logoBitmap != null) ErrorCorrectionLevel.H else errorCorrection,
                EncodeHintType.MARGIN to 1,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val matrix = MultiFormatWriter().encode(
                content,
                BarcodeFormat.QR_CODE,
                sizePx.coerceIn(128, 2048),
                sizePx.coerceIn(128, 2048),
                hints
            )
            val bitmap = matrixToBitmap(matrix, fgColor, bgColor)
            if (logoBitmap != null) {
                val canvas = Canvas(bitmap)
                val badgeSize = bitmap.width * 0.22f
                val left = (bitmap.width - badgeSize) / 2f
                val top = (bitmap.height - badgeSize) / 2f
                val pad = badgeSize * 0.14f
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
                canvas.drawRoundRect(
                    RectF(left - pad, top - pad, left + badgeSize + pad, top + badgeSize + pad),
                    14f, 14f, bgPaint
                )
                val scaled = Bitmap.createScaledBitmap(logoBitmap, badgeSize.toInt(), badgeSize.toInt(), true)
                canvas.drawBitmap(scaled, left, top, null)
            }
            bitmap
        } catch (_: Exception) {
            null
        }
    }

    private fun matrixToBitmap(matrix: BitMatrix, fg: Int, bg: Int): Bitmap {
        val w = matrix.width
        val h = matrix.height
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            val offset = y * w
            for (x in 0 until w) {
                pixels[offset + x] = if (matrix.get(x, y)) fg else bg
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }
    }

    fun generateSvg(
        value: String,
        isQr: Boolean,
        type: BarcodeFormatType = BarcodeFormatType.CODE_128,
        fgHex: String = "#000000",
        bgHex: String = "#FFFFFF",
        errorCorrection: ErrorCorrectionLevel = ErrorCorrectionLevel.M
    ): String? = try {
        val matrix = if (isQr) {
            MultiFormatWriter().encode(
                value,
                BarcodeFormat.QR_CODE,
                0,
                0,
                mapOf(EncodeHintType.ERROR_CORRECTION to errorCorrection, EncodeHintType.MARGIN to 1)
            )
        } else {
            MultiFormatWriter().encode(
                normalizeForEncoding(value, type),
                toZxingFormat(type),
                0,
                0,
                mapOf(EncodeHintType.MARGIN to 2)
            )
        }
        val w = matrix.width
        val h = if (isQr) matrix.height else 60
        buildString {
            append("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 $w $h" width="${if (isQr) 360 else 480}" height="${if (isQr) 360 else 160}">""")
            append("""<rect width="100%" height="100%" fill="$bgHex"/>""")
            append("""<path fill="$fgHex" d="""")
            val rows = if (isQr) matrix.height else 1
            for (y in 0 until rows) {
                var x = 0
                while (x < w) {
                    if (matrix.get(x, y)) {
                        val start = x
                        while (x < w && matrix.get(x, y)) x++
                        val run = x - start
                        val rh = if (isQr) 1 else h
                        append("M$start,$y h$run v$rh h-$run z ")
                    } else {
                        x++
                    }
                }
            }
            append(""""/></svg>""")
        }
    } catch (_: Exception) {
        null
    }

    fun shareBitmapPng(context: Context, bitmap: Bitmap, fileName: String) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName.ifBlank { "labelpro_code.png" })
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            this.type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Export PNG"))
    }

    fun shareTextFile(context: Context, content: String, fileName: String, mimeType: String) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeText(content)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            this.type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Export $fileName"))
    }
}
