package com.example

import com.example.core.AnalyticsEngine
import com.example.core.BarcodeEngine
import com.example.core.BillingEngine
import com.example.core.PdfEngine
import com.example.core.QrCodeCategory
import com.example.core.QrPayloadEngine
import com.example.data.model.BarcodeFormatType
import com.example.data.model.Business
import com.example.data.model.BusinessRole
import com.example.data.model.Invoice
import com.example.data.model.InvoiceDiscountType
import com.example.data.model.InvoiceLineItem
import com.example.data.model.InvoicePaymentStatus
import com.example.data.model.InvoiceStatus
import com.example.data.model.LabelTemplate
import com.example.data.model.BusinessMember
import com.example.data.model.Product
import com.example.ui.state.resolveBusinessRole
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class BusinessUpgradeTest {

    @Test
    fun billing_supports120LineItemsAndCalculatesTotalsAccurately() {
        val items = (1..120).map { i ->
            BillingEngine.normalizeLineItem(
                InvoiceLineItem(
                    productId = "p$i",
                    productName = "Product $i",
                    sku = "LP-${i.toString().padStart(6, '0')}",
                    quantity = 2L,
                    unitPrice = 100.0,
                    costPrice = 60.0,
                    discountType = if (i % 2 == 0) InvoiceDiscountType.PERCENT.name else InvoiceDiscountType.FIXED.name,
                    discountValue = if (i % 2 == 0) 10.0 else 20.0
                )
            )
        }
        // Each line: gross = 200, discount = 20, lineTotal = 180 -> 120 * 180 = 21600
        val totals = BillingEngine.calculateTotals(
            items = items,
            invoiceDiscountType = InvoiceDiscountType.FIXED,
            invoiceDiscountValue = 600.0, // taxable = 21000
            taxPercent = 5.0,             // tax = 1050
            deliveryCharge = 150.0,       // grand = 22200
            paidAmount = 10000.0          // due = 12200 (PARTIAL)
        )
        assertEquals(21600.0, totals.subtotal, 0.01)
        assertEquals(2400.0, totals.lineDiscountTotal, 0.01)
        assertEquals(600.0, totals.invoiceDiscountAmount, 0.01)
        assertEquals(1050.0, totals.taxAmount, 0.01)
        assertEquals(150.0, totals.deliveryCharge, 0.01)
        assertEquals(22200.0, totals.grandTotal, 0.01)
        assertEquals(10000.0, totals.paidAmount, 0.01)
        assertEquals(12200.0, totals.dueAmount, 0.01)
        assertEquals(InvoicePaymentStatus.PARTIAL, totals.paymentStatus)
    }

    @Test
    fun billing_preventsOversellingAcrossDuplicateCartLines() {
        val prod = Product(id = "p1", name = "Tea Box", stock = 5L, sellingPrice = 120.0, unit = "box")
        val cart = listOf(
            InvoiceLineItem(productId = "p1", productName = "Tea Box", quantity = 3L, unitPrice = 120.0),
            InvoiceLineItem(productId = "p1", productName = "Tea Box", quantity = 3L, unitPrice = 120.0)
        )
        val err = BillingEngine.validateStockAvailability(cart, mapOf("p1" to prod))
        assertNotNull(err)
        assertTrue(err!!.contains("Insufficient stock"))

        val agg = BillingEngine.aggregateProductQuantities(cart)
        assertEquals(6L, agg["p1"])
    }

    @Test
    fun billing_generatesSequentialUniqueInvoiceNumbers() {
        val date = Date(1796083200000L) // Dec 2026
        val first = BillingEngine.generateInvoiceNumber(emptySet(), date)
        assertEquals("INV-202612-0001", first)
        val next = BillingEngine.generateInvoiceNumber(setOf(first, "INV-202612-0005"), date)
        assertEquals("INV-202612-0006", next)
    }

    @Test
    fun billing_rbacEnforcesLeastPrivilege() {
        assertTrue(BillingEngine.RolePermissions.canCreateInvoice(BusinessRole.CASHIER))
        assertTrue(!BillingEngine.RolePermissions.canCancelInvoice(BusinessRole.CASHIER))
        assertTrue(!BillingEngine.RolePermissions.canManageInventory(BusinessRole.CASHIER))
        assertTrue(!BillingEngine.RolePermissions.canEditBusinessProfile(BusinessRole.MANAGER))
        assertTrue(BillingEngine.RolePermissions.canEditBusinessProfile(BusinessRole.OWNER))
        assertTrue(!BillingEngine.RolePermissions.canManageStaff(BusinessRole.MANAGER))
        assertTrue(BillingEngine.RolePermissions.canManageStaff(BusinessRole.OWNER))
        assertTrue(!BillingEngine.RolePermissions.canCreateInvoice(BusinessRole.VIEWER))
    }

    @Test
    fun qrPayloadEngine_blocksUnsafeSchemesAndBuildsAll12Types() {
        assertEquals("", QrPayloadEngine.normalizeSafeUrl("javascript:alert(1)"))
        assertEquals("", QrPayloadEngine.normalizeSafeUrl("data:text/html,<script>"))
        assertEquals("", QrPayloadEngine.normalizeSafeUrl("file:///etc/passwd"))
        assertEquals("https://example.com", QrPayloadEngine.normalizeSafeUrl("example.com"))

        val biz = Business(
            id = "biz123",
            name = "Apex Goods",
            phone = "+8801711000000",
            whatsapp = "+8801711000000",
            email = "sales@apex.example",
            website = "apex.example",
            facebookUrl = "facebook.com/apex",
            instagramUrl = "instagram.com/apex",
            youtubeUrl = "youtube.com/@apex",
            address = "Dhaka, BD",
            currency = "BDT"
        )
        val prod = Product(id = "p1", name = "Green Tea", sku = "LP-000001", barcode = "2001234567890", sellingPrice = 250.0)

        QrCodeCategory.entries.forEach { cat ->
            val payload = QrPayloadEngine.buildPayload(cat, biz, prod, customInput = if (cat == QrCodeCategory.CUSTOM_TEXT) "Hello" else "")
            assertTrue("Payload for $cat should not be blank", payload.isNotBlank())
        }

        val vcard = QrPayloadEngine.buildPayload(QrCodeCategory.VCARD, biz)
        assertTrue(vcard.contains("BEGIN:VCARD"))
        assertTrue(vcard.contains("FN:Apex Goods"))
        assertTrue(vcard.contains("END:VCARD"))

        val profileLink = QrPayloadEngine.buildCombinedProfilePayload(biz)
        assertEquals("biz123", QrPayloadEngine.parseInternalBusinessProfileId(profileLink))

        val dynLink = QrPayloadEngine.buildDynamicQrPayload("biz123", "qr999")
        assertEquals("biz123" to "qr999", QrPayloadEngine.parseDynamicQrReference(dynLink))
        assertNull(QrPayloadEngine.parseDynamicQrReference("https://unrelated.example"))
    }

    @Test
    fun analyticsEngine_excludesDraftAndCancelledFromRevenueAndComputesProfit() {
        val nowMs = System.currentTimeMillis()
        val nowTs = Timestamp(Date(nowMs))
        val products = listOf(
            Product(id = "p1", name = "Coffee", sku = "LP-1", purchasePrice = 100.0, sellingPrice = 200.0, stock = 2L, lowStockThreshold = 5L),
            Product(id = "p2", name = "Mug", sku = "LP-2", purchasePrice = 50.0, sellingPrice = 150.0, stock = 20L, lowStockThreshold = 5L)
        )
        val invoices = listOf(
            Invoice(
                id = "i1",
                status = InvoiceStatus.COMPLETED.name,
                subtotal = 400.0,
                invoiceDiscountAmount = 0.0,
                taxAmount = 20.0,
                deliveryCharge = 50.0,
                grandTotal = 470.0,
                paidAmount = 300.0,
                dueAmount = 170.0,
                createdAt = nowTs,
                items = listOf(
                    InvoiceLineItem(productId = "p1", productName = "Coffee", sku = "LP-1", quantity = 2L, unitPrice = 200.0, costPrice = 100.0, lineTotal = 400.0)
                )
            ),
            Invoice(id = "i2", status = InvoiceStatus.DRAFT.name, grandTotal = 999.0, dueAmount = 999.0, createdAt = nowTs),
            Invoice(id = "i3", status = InvoiceStatus.CANCELLED.name, grandTotal = 555.0, dueAmount = 555.0, createdAt = nowTs)
        )

        val summary = AnalyticsEngine.compute(invoices, products, nowMs)
        assertEquals(470.0, summary.totalRevenue, 0.01)
        assertEquals(470.0, summary.dailySales, 0.01)
        assertEquals(170.0, summary.outstandingPayments, 0.01)
        assertEquals(200.0, summary.estimatedGrossProfit, 0.01) // 400 revenue - 200 cost (excl. VAT & delivery)
        assertEquals(1, summary.completedInvoices)
        assertEquals(1, summary.draftInvoices)
        assertEquals(1, summary.cancelledInvoices)
        assertEquals(1, summary.lowStockProducts.size)
        assertEquals("Coffee", summary.bestSellers.first().productName)
    }

    @Test
    fun billing_tenDistinctProductsMixedDiscountsVatDeliveryPartialPayment() {
        val items = listOf(
            InvoiceLineItem(productId = "p1", productName = "Tea", quantity = 3, unitPrice = 100.0, discountType = InvoiceDiscountType.FIXED.name, discountValue = 30.0),      // 300 - 30 = 270
            InvoiceLineItem(productId = "p2", productName = "Coffee", quantity = 2, unitPrice = 250.0, discountType = InvoiceDiscountType.PERCENT.name, discountValue = 10.0),  // 500 - 50 = 450
            InvoiceLineItem(productId = "p3", productName = "Sugar", quantity = 5, unitPrice = 80.0),                                                                           // 400
            InvoiceLineItem(productId = "p4", productName = "Milk", quantity = 4, unitPrice = 90.0),                                                                            // 360
            InvoiceLineItem(productId = "p5", productName = "Flour", quantity = 1, unitPrice = 120.0),                                                                          // 120
            InvoiceLineItem(productId = "p6", productName = "Oil", quantity = 2, unitPrice = 300.0, discountType = InvoiceDiscountType.FIXED.name, discountValue = 50.0),       // 600 - 50 = 550
            InvoiceLineItem(productId = "p7", productName = "Rice", quantity = 1, unitPrice = 700.0, discountType = InvoiceDiscountType.PERCENT.name, discountValue = 5.0),     // 700 - 35 = 665
            InvoiceLineItem(productId = "p8", productName = "Salt", quantity = 6, unitPrice = 40.0),                                                                            // 240
            InvoiceLineItem(productId = "p9", productName = "Spices", quantity = 2, unitPrice = 150.0),                                                                         // 300
            InvoiceLineItem(productId = "p10", productName = "Honey", quantity = 1, unitPrice = 450.0)                                                                          // 450
        ).map(BillingEngine::normalizeLineItem)

        // Sum of line totals: 270+450+400+360+120+550+665+240+300+450 = 3805.0
        // Sum of line discounts: 30+50+50+35 = 165.0
        // Invoice discount 10% of 3805 = 380.5 -> taxable = 3424.5
        // VAT 15% of 3424.5 = 513.675 -> rounded 513.68
        // Delivery = 100.0 -> grand = 3424.5 + 513.68 + 100.0 = 4038.18
        // Paid = 2500.0 -> due = 1538.18 (PARTIAL)
        val totals = BillingEngine.calculateTotals(
            items = items,
            invoiceDiscountType = InvoiceDiscountType.PERCENT,
            invoiceDiscountValue = 10.0,
            taxPercent = 15.0,
            deliveryCharge = 100.0,
            paidAmount = 2500.0
        )
        assertEquals(10, items.size)
        assertEquals(27L, items.sumOf { it.quantity })
        assertEquals(3805.0, totals.subtotal, 0.01)
        assertEquals(165.0, totals.lineDiscountTotal, 0.01)
        assertEquals(380.5, totals.invoiceDiscountAmount, 0.01)
        assertEquals(513.68, totals.taxAmount, 0.01)
        assertEquals(100.0, totals.deliveryCharge, 0.01)
        assertEquals(4038.18, totals.grandTotal, 0.01)
        assertEquals(2500.0, totals.paidAmount, 0.01)
        assertEquals(1538.18, totals.dueAmount, 0.01)
        assertEquals(InvoicePaymentStatus.PARTIAL, totals.paymentStatus)
    }

    @Test
    fun businessProfileFields_propagateToQrPayloadsAndLabelFooter() {
        val biz = Business(
            id = "biz_profile_1",
            name = "LabelPro Demo Shop",
            phone = "+8801700112233",
            whatsapp = "+8801700112233",
            email = "hello@labelpro.example",
            website = "labelpro.example",
            facebookUrl = "facebook.com/labelpro",
            address = "Gulshan, Dhaka"
        )
        assertEquals("https://labelpro.example", QrPayloadEngine.buildPayload(QrCodeCategory.WEBSITE, biz))
        assertTrue(QrPayloadEngine.buildPayload(QrCodeCategory.WHATSAPP, biz).startsWith("https://wa.me/8801700112233"))
        assertEquals("tel:+8801700112233", QrPayloadEngine.buildPayload(QrCodeCategory.PHONE, biz))
        assertEquals("https://facebook.com/labelpro", QrPayloadEngine.buildPayload(QrCodeCategory.FACEBOOK, biz))

        val summary = QrPayloadEngine.buildPayload(QrCodeCategory.BUSINESS_PROFILE, biz)
        assertTrue(summary.contains("labelpro.example"))
        assertTrue(summary.contains("+8801700112233"))

        val tplAll = LabelTemplate(showFooterPhone = true, showFooterWebsite = true, showFooterEmail = true, showFooterAddress = true)
        val footerAll = PdfEngine.buildFooterText(tplAll, biz)
        assertTrue(footerAll.contains(biz.phone))
        assertTrue(footerAll.contains(biz.website))
        assertTrue(footerAll.contains(biz.email))
        assertTrue(footerAll.contains(biz.address))

        val tplWebOnly = LabelTemplate(showFooterPhone = false, showFooterWebsite = true, showFooterEmail = false, showFooterAddress = false)
        val footerWebOnly = PdfEngine.buildFooterText(tplWebOnly, biz)
        assertEquals("labelpro.example", footerWebOnly)
        assertFalse(footerWebOnly.contains(biz.phone))
    }

    @Test
    fun barcodeEngine_rejectsBlankAndOverlongCode128() {
        assertNotNull(BarcodeEngine.validate("", BarcodeFormatType.CODE_128))
        assertNotNull(BarcodeEngine.validate("A".repeat(120), BarcodeFormatType.CODE_128))
        assertNull(BarcodeEngine.validate("LP-2026-0001", BarcodeFormatType.CODE_128))
    }

    @Test
    fun billing_clampsOverpaymentAndExcessiveDiscounts() {
        val overDiscounted = BillingEngine.normalizeLineItem(
            InvoiceLineItem(
                productId = "p1",
                productName = "Promo Item",
                quantity = 2L,
                unitPrice = 100.0,
                discountType = InvoiceDiscountType.FIXED.name,
                discountValue = 999.0
            )
        )
        assertEquals(0.0, overDiscounted.lineTotal, 0.01)

        val percentOver = BillingEngine.normalizeLineItem(
            InvoiceLineItem(
                productId = "p2",
                productName = "Percent Item",
                quantity = 1L,
                unitPrice = 200.0,
                discountType = InvoiceDiscountType.PERCENT.name,
                discountValue = 150.0
            )
        )
        assertEquals(0.0, percentOver.lineTotal, 0.01)

        val totalsExcess = BillingEngine.calculateTotals(
            items = listOf(InvoiceLineItem(productId = "p3", productName = "Soap", quantity = 1L, unitPrice = 100.0, lineTotal = 100.0)),
            invoiceDiscountType = InvoiceDiscountType.FIXED,
            invoiceDiscountValue = 500.0,
            taxPercent = 10.0,
            deliveryCharge = 25.0,
            paidAmount = 999.0
        )
        assertEquals(100.0, totalsExcess.invoiceDiscountAmount, 0.01)
        assertEquals(0.0, totalsExcess.taxAmount, 0.01)
        assertEquals(25.0, totalsExcess.grandTotal, 0.01)
        assertEquals(25.0, totalsExcess.paidAmount, 0.01)
        assertEquals(0.0, totalsExcess.dueAmount, 0.01)
        assertEquals(InvoicePaymentStatus.PAID, totalsExcess.paymentStatus)

        val emptyTotals = BillingEngine.calculateTotals(emptyList(), InvoiceDiscountType.FIXED, 10.0, 5.0, 0.0, 0.0)
        assertEquals(0.0, emptyTotals.grandTotal, 0.01)
        assertEquals(0.0, emptyTotals.dueAmount, 0.01)
    }

    @Test
    fun billing_inventoryStaffAndViewerRbacMatrix() {
        assertTrue(BillingEngine.RolePermissions.canManageProducts(BusinessRole.INVENTORY_STAFF))
        assertTrue(BillingEngine.RolePermissions.canManageInventory(BusinessRole.INVENTORY_STAFF))
        assertFalse(BillingEngine.RolePermissions.canCreateInvoice(BusinessRole.INVENTORY_STAFF))
        assertFalse(BillingEngine.RolePermissions.canCancelInvoice(BusinessRole.INVENTORY_STAFF))
        assertFalse(BillingEngine.RolePermissions.canEditBusinessProfile(BusinessRole.INVENTORY_STAFF))
        assertFalse(BillingEngine.RolePermissions.canManageStaff(BusinessRole.INVENTORY_STAFF))

        assertFalse(BillingEngine.RolePermissions.canManageProducts(BusinessRole.VIEWER))
        assertFalse(BillingEngine.RolePermissions.canManageInventory(BusinessRole.VIEWER))
        assertFalse(BillingEngine.RolePermissions.canManageCustomers(BusinessRole.VIEWER))
        assertFalse(BillingEngine.RolePermissions.canCreateInvoice(BusinessRole.VIEWER))
        assertFalse(BillingEngine.RolePermissions.canCancelInvoice(BusinessRole.VIEWER))
        assertFalse(BillingEngine.RolePermissions.canEditBusinessProfile(BusinessRole.VIEWER))
        assertFalse(BillingEngine.RolePermissions.canManageStaff(BusinessRole.VIEWER))
        assertTrue(BillingEngine.RolePermissions.canViewAnalytics(BusinessRole.VIEWER))
    }

    @Test
    fun qrPayloadEngine_blocksMixedCaseUnsafeSchemesAndSanitizesWhatsApp() {
        assertEquals("", QrPayloadEngine.normalizeSafeUrl("  JaVaScRiPt:alert(1)"))
        assertEquals("", QrPayloadEngine.normalizeSafeUrl("vbscript:msgbox(1)"))
        assertEquals("", QrPayloadEngine.normalizeSafeUrl("DATA:text/html;base64,AAAA"))

        val biz = Business(id = "b1", whatsapp = "+880 1711-223344", email = "info@demo.example")
        val wa = QrPayloadEngine.buildPayload(QrCodeCategory.WHATSAPP, biz, whatsAppMessage = "Hello Shop")
        assertTrue(wa.startsWith("https://wa.me/8801711223344"))
        assertTrue(wa.contains("Hello"))
    }

    @Test
    fun resolveBusinessRole_handlesRestartOwnerAndWorkspaceSwitching() {
        val ownerBiz = Business(id = "biz_a", ownerId = "uid_owner", memberUids = listOf("uid_owner"))
        val managerBiz = Business(
            id = "biz_b",
            ownerId = "uid_other",
            memberUids = listOf("uid_other", "uid_owner"),
            memberRoles = mapOf("uid_owner" to BusinessRole.VIEWER.name)
        )
        val staleMembersFromBizA = listOf(
            BusinessMember(
                businessId = "biz_a",
                userId = "uid_owner",
                role = BusinessRole.OWNER.name,
                status = "ACTIVE"
            )
        )

        // App restart before business loads -> least-privilege VIEWER
        assertEquals(BusinessRole.VIEWER, resolveBusinessRole(null, emptyList(), "uid_owner"))

        // App restart once owner business emits (even with empty members list) -> OWNER
        assertEquals(BusinessRole.OWNER, resolveBusinessRole(ownerBiz, emptyList(), "uid_owner"))

        // Switching to another workspace does not leak OWNER from stale members list
        assertEquals(BusinessRole.VIEWER, resolveBusinessRole(managerBiz, staleMembersFromBizA, "uid_owner"))

        // Member with no role map entry falls back only to ACTIVE member record in the SAME business
        val bizNoMap = Business(id = "biz_c", ownerId = "uid_other", memberUids = listOf("uid_other", "uid_staff"))
        assertEquals(
            BusinessRole.VIEWER,
            resolveBusinessRole(
                bizNoMap,
                listOf(BusinessMember(businessId = "biz_other", userId = "uid_staff", role = BusinessRole.MANAGER.name, status = "ACTIVE")),
                "uid_staff"
            )
        )
        assertEquals(
            BusinessRole.MANAGER,
            resolveBusinessRole(
                bizNoMap,
                listOf(BusinessMember(businessId = "biz_c", userId = "uid_staff", role = BusinessRole.MANAGER.name, status = "ACTIVE")),
                "uid_staff"
            )
        )
    }
}
