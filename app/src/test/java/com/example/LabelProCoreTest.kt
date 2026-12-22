package com.example

import com.example.core.BarcodeEngine
import com.example.core.CsvEngine
import com.example.core.LabelLayoutEngine
import com.example.data.model.BarcodeFormatType
import com.example.data.model.Business
import com.example.data.model.LabelCodeMode
import com.example.data.model.LabelElementPosition
import com.example.data.model.LabelFooterAlign
import com.example.data.model.LabelPresets
import com.example.data.model.LabelTemplate
import com.example.data.model.Product
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class LabelProCoreTest {

    @Test
    fun uniqueSku_generatesSequentialReadableFormat() {
        assertEquals("LP-000001", BarcodeEngine.generateUniqueSku(emptySet()))
        assertEquals("LP-000002", BarcodeEngine.generateUniqueSku(setOf("LP-000001")))
        assertEquals("LP-000011", BarcodeEngine.generateUniqueSku(setOf("LP-000001", "LP-000010", "CUSTOM-9")))
    }

    @Test
    fun batchNumber_generatesUniqueSequentialCode() {
        val b1 = BarcodeEngine.generateBatchNumber(emptySet())
        val b2 = BarcodeEngine.generateBatchNumber(setOf(b1))
        assertTrue(b1.startsWith("B"))
        assertTrue(b1.endsWith("-001"))
        assertTrue(b2.endsWith("-002"))
    }

    @Test
    fun barcodeValidation_ean13_ean8_upca_code39_code128() {
        // Auto-generated codes must always validate cleanly
        BarcodeFormatType.entries.forEach { fmt ->
            val code = BarcodeEngine.generateUniqueBarcode(fmt, "LP-000001", emptySet())
            assertNull("Generated $fmt code '$code' should be valid", BarcodeEngine.validate(code, fmt))
        }

        // Known valid EAN-13 check digit check: 4006381333931
        assertEquals(1, BarcodeEngine.calculateEanCheckDigit("400638133393"))
        assertNull(BarcodeEngine.validate("4006381333931", BarcodeFormatType.EAN_13))
        assertNotNull(BarcodeEngine.validate("4006381333932", BarcodeFormatType.EAN_13))
        assertNotNull(BarcodeEngine.validate("12345", BarcodeFormatType.EAN_13))

        // EAN-8: 96385074
        assertEquals(4, BarcodeEngine.calculateEanCheckDigit("9638507"))
        assertNull(BarcodeEngine.validate("96385074", BarcodeFormatType.EAN_8))
        assertNotNull(BarcodeEngine.validate("96385079", BarcodeFormatType.EAN_8))

        // UPC-A: 036000291452
        assertEquals(2, BarcodeEngine.calculateEanCheckDigit("03600029145"))
        assertNull(BarcodeEngine.validate("036000291452", BarcodeFormatType.UPC_A))
        assertNotNull(BarcodeEngine.validate("036000291450", BarcodeFormatType.UPC_A))

        // Code 39 invalid character check
        assertNull(BarcodeEngine.validate("LP-100A", BarcodeFormatType.CODE_39))
        assertNotNull(BarcodeEngine.validate("bad_lowercase@", BarcodeFormatType.CODE_39))

        // Unique barcode avoids collision
        val existing = setOf("LP-000001")
        val next = BarcodeEngine.generateUniqueBarcode(BarcodeFormatType.CODE_128, "LP-000001", existing)
        assertFalse(next.uppercase() in existing)
    }

    @Test
    fun csvImport_validatesBarcodesAndSkipsDuplicates() {
        val biz = Business(id = "b1", ownerId = "u1", memberUids = listOf("u1"))
        val existing = listOf(Product(id = "p0", sku = "LP-000001", barcode = "4006381333931", barcodeFormat = "EAN_13"))
        val csv = """
            name,sku,category,brand,barcode,barcodeFormat,purchasePrice,sellingPrice,discountPercent,stock,lowStockThreshold,unit,batchNumber,mfgDate,expiryDate,description
            Valid Tea,,,Acme,,CODE_128,10,25,0,5,2,pcs,,,,
            Bad EAN,,Tea,Acme,4006381333939,EAN_13,10,25,0,5,2,pcs,,,,
            Duplicate EAN,,Tea,Acme,4006381333931,EAN_13,10,25,0,5,2,pcs,,,,
        """.trimIndent()
        val result = CsvEngine.parseProductsWithReport(csv, biz, existing)
        assertEquals(1, result.products.size)
        assertEquals("LP-000002", result.products.first().sku)
        assertEquals(2, result.skippedCount)
    }

    @Test
    fun stylePresets_contains15ValidPresetsAndMapsLegacyIds() {
        assertTrue("Expected at least 15 presets", LabelPresets.all.size >= 15)
        LabelPresets.all.forEach { p ->
            assertTrue("Invalid bgHex on ${p.id}", LabelPresets.isValidHex(p.bgHex))
            assertTrue("Invalid textHex on ${p.id}", LabelPresets.isValidHex(p.textHex))
            assertTrue("Invalid accentHex on ${p.id}", LabelPresets.isValidHex(p.accentHex))
            assertTrue("Invalid borderHex on ${p.id}", LabelPresets.isValidHex(p.borderHex))
            assertTrue("Invalid barcodeBgHex on ${p.id}", LabelPresets.isValidHex(p.barcodeBgHex))
            assertTrue("Invalid qrBgHex on ${p.id}", LabelPresets.isValidHex(p.qrBgHex))
        }
        assertEquals("CORPORATE_BLUE", LabelPresets.resolve("MINIMAL_NAVY").id)
        assertEquals("CLASSIC_WHITE", LabelPresets.resolve("CLASSIC_RETAIL").id)
        assertEquals("MONOCHROME", LabelPresets.resolve("THERMAL_COMPACT").id)
    }

    @Test
    fun labelLayoutEngine_neverOverlapsAcrossAllPlacementsAndModes() {
        for (mode in LabelCodeMode.entries) {
            for (bPos in LabelElementPosition.entries) {
                for (qPos in LabelElementPosition.entries) {
                    for (align in LabelFooterAlign.entries) {
                        val tpl = LabelTemplate(
                            widthMm = 60L,
                            heightMm = 40L,
                            codeMode = mode.name,
                            barcodePosition = bPos.name,
                            qrPosition = qPos.name,
                            footerAlign = align.name
                        )
                        val spec = LabelLayoutEngine.compute(tpl, hasHeader = true, hasFooter = true)
                        val header = spec.headerRect!!
                        val footer = spec.footerRect!!
                        val body = spec.bodyRect

                        assertFalse("Header overlaps footer", header.overlaps(footer))
                        assertFalse("Header overlaps body", header.overlaps(body))
                        assertFalse("Body overlaps footer", body.overlaps(footer))

                        spec.barcodeRect?.let { br ->
                            assertFalse("Barcode overlaps header ($mode $bPos $qPos)", br.overlaps(header))
                            assertFalse("Barcode overlaps footer ($mode $bPos $qPos)", br.overlaps(footer))
                            assertFalse("Barcode overlaps body ($mode $bPos $qPos)", br.overlaps(body))
                        }
                        spec.qrRect?.let { qr ->
                            assertFalse("QR overlaps header ($mode $bPos $qPos)", qr.overlaps(header))
                            assertFalse("QR overlaps footer ($mode $bPos $qPos)", qr.overlaps(footer))
                            assertFalse("QR overlaps body ($mode $bPos $qPos)", qr.overlaps(body))
                            assertTrue("QR must remain square", abs(qr.width - qr.height) < 0.05f)
                        }
                        if (spec.barcodeRect != null && spec.qrRect != null) {
                            assertFalse(
                                "Barcode overlaps QR ($mode b=$bPos q=$qPos)",
                                spec.barcodeRect.overlaps(spec.qrRect)
                            )
                        }
                    }
                }
            }
        }
    }
}
