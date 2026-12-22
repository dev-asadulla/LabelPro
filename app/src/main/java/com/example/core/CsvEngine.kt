package com.example.core

import com.example.data.model.BarcodeFormatType
import com.example.data.model.Business
import com.example.data.model.Product

data class CsvImportResult(
    val products: List<Product>,
    val skippedCount: Int = 0,
    val errors: List<String> = emptyList()
)

object CsvEngine {
    private val header = "name,sku,category,brand,barcode,barcodeFormat,purchasePrice,sellingPrice,discountPercent,stock,lowStockThreshold,unit,batchNumber,mfgDate,expiryDate,description"

    fun exportProducts(products: List<Product>): String = buildString {
        appendLine(header)
        products.forEach { p ->
            appendLine(
                listOf(
                    p.name, p.sku, p.category, p.brand, p.barcode, p.barcodeFormat,
                    p.purchasePrice.toString(), p.sellingPrice.toString(), p.discountPercent.toString(),
                    p.stock.toString(), p.lowStockThreshold.toString(), p.unit,
                    p.batchNumber, p.mfgDate, p.expiryDate, p.description
                ).joinToString(",") { escapeCsv(it) }
            )
        }
    }

    fun parseProducts(csvText: String, business: Business, existingProducts: List<Product> = emptyList()): List<Product> =
        parseProductsWithReport(csvText, business, existingProducts).products

    fun parseProductsWithReport(
        csvText: String,
        business: Business,
        existingProducts: List<Product> = emptyList()
    ): CsvImportResult {
        val lines = csvText.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.size <= 1) return CsvImportResult(emptyList())

        val seenSkus = existingProducts.map { it.sku.trim().uppercase() }.toMutableSet()
        val seenBarcodes = existingProducts.map { it.barcode.trim().uppercase() }.toMutableSet()
        val valid = mutableListOf<Product>()
        val errors = mutableListOf<String>()

        lines.drop(1).forEachIndexed { index, line ->
            val rowNum = index + 2
            val cols = parseCsvLine(line)
            val name = cols.getOrNull(0)?.trim().orEmpty()
            if (name.isEmpty()) {
                errors.add("Row $rowNum: missing product name.")
                return@forEachIndexed
            }

            val rawSku = cols.getOrNull(1)?.trim().orEmpty()
            val sku = if (rawSku.isNotBlank() && rawSku.uppercase() !in seenSkus) {
                rawSku
            } else {
                BarcodeEngine.generateUniqueSku(seenSkus)
            }
            seenSkus.add(sku.uppercase())

            val fmt = BarcodeFormatType.fromRaw(cols.getOrNull(5)?.trim().orEmpty().uppercase())
            val rawBarcode = cols.getOrNull(4)?.trim().orEmpty()
            val isAuto: Boolean
            val finalBarcode: String

            if (rawBarcode.isBlank()) {
                finalBarcode = BarcodeEngine.generateUniqueBarcode(fmt, sku, seenBarcodes)
                isAuto = true
            } else {
                val err = BarcodeEngine.validate(rawBarcode, fmt)
                if (err != null) {
                    errors.add("Row $rowNum ($name): $err")
                    return@forEachIndexed
                }
                val norm = BarcodeEngine.normalizeForEncoding(rawBarcode, fmt)
                if (norm.uppercase() in seenBarcodes) {
                    errors.add("Row $rowNum ($name): duplicate barcode '$norm'.")
                    return@forEachIndexed
                }
                finalBarcode = norm
                isAuto = false
            }
            seenBarcodes.add(finalBarcode.uppercase())

            val sellingPrice = (cols.getOrNull(7)?.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
            valid.add(
                Product(
                    businessId = business.id,
                    ownerId = business.ownerId,
                    memberUids = business.memberUids,
                    name = name,
                    sku = sku,
                    productCode = sku,
                    category = cols.getOrNull(2)?.trim().orEmpty().ifBlank { "General" },
                    brand = cols.getOrNull(3)?.trim().orEmpty(),
                    barcode = finalBarcode,
                    barcodeFormat = fmt.name,
                    isAutoBarcode = isAuto,
                    qrPayload = "$sku | $name | $finalBarcode",
                    purchasePrice = (cols.getOrNull(6)?.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0),
                    sellingPrice = sellingPrice,
                    discountPercent = (cols.getOrNull(8)?.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 100.0),
                    stock = (cols.getOrNull(9)?.toLongOrNull() ?: 0L).coerceAtLeast(0L),
                    lowStockThreshold = (cols.getOrNull(10)?.toLongOrNull() ?: 10L).coerceAtLeast(0L),
                    unit = cols.getOrNull(11)?.trim().orEmpty().ifBlank { "pcs" },
                    batchNumber = cols.getOrNull(12)?.trim().orEmpty(),
                    mfgDate = cols.getOrNull(13)?.trim().orEmpty(),
                    expiryDate = cols.getOrNull(14)?.trim().orEmpty(),
                    description = cols.getOrNull(15)?.trim().orEmpty()
                )
            )
        }
        return CsvImportResult(products = valid, skippedCount = errors.size, errors = errors)
    }

    private fun escapeCsv(value: String): String {
        val clean = value.replace("\"", "\"\"")
        return if (clean.contains(",") || clean.contains("\"") || clean.contains("\n")) "\"$clean\"" else clean
    }

    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                    cur.append('"'); i++
                }
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result.add(cur.toString()); cur.clear()
                }
                else -> cur.append(ch)
            }
            i++
        }
        result.add(cur.toString())
        return result
    }
}
