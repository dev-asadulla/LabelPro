package com.example.core

import com.example.data.model.BusinessRole
import com.example.data.model.Invoice
import com.example.data.model.InvoiceDiscountType
import com.example.data.model.InvoiceLineItem
import com.example.data.model.InvoicePaymentStatus
import com.example.data.model.Product
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round

data class InvoiceTotals(
    val subtotal: Double,
    val lineDiscountTotal: Double,
    val invoiceDiscountAmount: Double,
    val taxableAmount: Double,
    val taxAmount: Double,
    val deliveryCharge: Double,
    val grandTotal: Double,
    val paidAmount: Double,
    val dueAmount: Double,
    val paymentStatus: InvoicePaymentStatus
)

object BillingEngine {
    const val MAX_LINE_ITEMS = 150 // Exceeds required 100+ items per invoice

    fun roundMoney(value: Double): Double {
        if (!value.isFinite()) return 0.0
        return round(value * 100.0) / 100.0
    }

    fun calculateLineGross(unitPrice: Double, quantity: Long): Double =
        roundMoney(unitPrice.coerceAtLeast(0.0) * quantity.coerceAtLeast(0L))

    fun calculateLineDiscount(item: InvoiceLineItem): Double {
        val gross = calculateLineGross(item.unitPrice, item.quantity)
        val disc = when (InvoiceDiscountType.fromRaw(item.discountType)) {
            InvoiceDiscountType.PERCENT -> gross * (item.discountValue.coerceIn(0.0, 100.0) / 100.0)
            InvoiceDiscountType.FIXED -> item.discountValue.coerceIn(0.0, gross)
        }
        return roundMoney(disc)
    }

    fun calculateLineTotal(item: InvoiceLineItem): Double {
        val gross = calculateLineGross(item.unitPrice, item.quantity)
        return roundMoney((gross - calculateLineDiscount(item)).coerceAtLeast(0.0))
    }

    fun calculateTotals(
        items: List<InvoiceLineItem>,
        invoiceDiscountType: InvoiceDiscountType,
        invoiceDiscountValue: Double,
        taxPercent: Double,
        deliveryCharge: Double,
        paidAmount: Double
    ): InvoiceTotals {
        val rawLineDiscount = items.sumOf { calculateLineDiscount(it) }
        val subtotal = roundMoney(items.sumOf { calculateLineTotal(it) })

        val invDisc = when (invoiceDiscountType) {
            InvoiceDiscountType.PERCENT -> subtotal * (invoiceDiscountValue.coerceIn(0.0, 100.0) / 100.0)
            InvoiceDiscountType.FIXED -> invoiceDiscountValue.coerceIn(0.0, subtotal)
        }.let(::roundMoney)

        val taxable = roundMoney((subtotal - invDisc).coerceAtLeast(0.0))
        val tax = roundMoney(taxable * (taxPercent.coerceIn(0.0, 100.0) / 100.0))
        val delivery = roundMoney(deliveryCharge.coerceAtLeast(0.0))
        val grand = roundMoney((taxable + tax + delivery).coerceAtLeast(0.0))
        val paid = roundMoney(paidAmount.coerceIn(0.0, grand))
        val due = roundMoney((grand - paid).coerceAtLeast(0.0))

        val payStatus = when {
            grand <= 0.0 -> InvoicePaymentStatus.PAID
            due <= 0.009 -> InvoicePaymentStatus.PAID
            paid > 0.009 -> InvoicePaymentStatus.PARTIAL
            else -> InvoicePaymentStatus.UNPAID
        }

        return InvoiceTotals(
            subtotal = subtotal,
            lineDiscountTotal = roundMoney(rawLineDiscount),
            invoiceDiscountAmount = invDisc,
            taxableAmount = taxable,
            taxAmount = tax,
            deliveryCharge = delivery,
            grandTotal = grand,
            paidAmount = paid,
            dueAmount = due,
            paymentStatus = payStatus
        )
    }

    /**
     * Generates a readable unique invoice number such as INV-202612-0001.
     */
    fun generateInvoiceNumber(existingNumbers: Set<String>, date: Date = Date()): String {
        val ym = SimpleDateFormat("yyyyMM", Locale.US).format(date)
        val prefix = "INV-$ym-"
        val normalized = existingNumbers.map { it.trim().uppercase() }.toSet()
        val maxExisting = normalized.mapNotNull { num ->
            if (num.startsWith(prefix)) num.removePrefix(prefix).toIntOrNull() else null
        }.maxOrNull() ?: 0
        var counter = maxExisting + 1
        while (true) {
            val candidate = prefix + counter.toString().padStart(4, '0')
            if (candidate !in normalized) return candidate
            counter++
        }
    }

    /**
     * Validates cart items against available inventory before completing a sale.
     * Aggregates quantities when the same product/variant appears on multiple lines.
     */
    fun validateStockAvailability(
        items: List<InvoiceLineItem>,
        productsById: Map<String, Product>
    ): String? {
        if (items.isEmpty()) return "Add at least one product to the invoice."
        if (items.size > MAX_LINE_ITEMS) return "Maximum $MAX_LINE_ITEMS line items per invoice."
        val requiredByProduct = mutableMapOf<String, Long>()
        for (item in items) {
            if (item.quantity <= 0L) return "Quantity for '${item.productName}' must be at least 1."
            if (item.unitPrice < 0.0) return "Unit price for '${item.productName}' cannot be negative."
            if (item.productId.isNotBlank() && item.productId != "custom") {
                requiredByProduct[item.productId] = (requiredByProduct[item.productId] ?: 0L) + item.quantity
            }
        }
        for ((productId, needed) in requiredByProduct) {
            val product = productsById[productId]
                ?: return "A product in the cart was removed from inventory."
            if (product.stock < needed) {
                return "Insufficient stock for '${product.name}': need $needed ${product.unit}, available ${product.stock}."
            }
        }
        return null
    }

    /**
     * Aggregates line quantities per productId so stock deduction is atomic and handles duplicates cleanly.
     */
    fun aggregateProductQuantities(items: List<InvoiceLineItem>): Map<String, Long> {
        val result = linkedMapOf<String, Long>()
        for (item in items) {
            if (item.productId.isNotBlank() && item.productId != "custom" && item.quantity > 0L) {
                result[item.productId] = (result[item.productId] ?: 0L) + item.quantity
            }
        }
        return result
    }

    fun calculateLoyaltyPoints(grandTotal: Double, currency: String = "BDT"): Long {
        if (grandTotal <= 0.0) return 0L
        val rate = when (currency.uppercase()) {
            "USD", "EUR", "GBP" -> 1.0
            else -> 100.0 // 1 point per 100 BDT/INR
        }
        return max(0L, (grandTotal / rate).toLong())
    }

    fun normalizeLineItem(raw: InvoiceLineItem): InvoiceLineItem {
        val safeQty = raw.quantity.coerceIn(1L, 100000L)
        val safePrice = roundMoney(raw.unitPrice.coerceAtLeast(0.0))
        val safeDiscVal = when (InvoiceDiscountType.fromRaw(raw.discountType)) {
            InvoiceDiscountType.PERCENT -> raw.discountValue.coerceIn(0.0, 100.0)
            InvoiceDiscountType.FIXED -> roundMoney(raw.discountValue.coerceAtLeast(0.0))
        }
        val interim = raw.copy(
            quantity = safeQty,
            unitPrice = safePrice,
            discountValue = safeDiscVal
        )
        return interim.copy(
            lineDiscountAmount = calculateLineDiscount(interim),
            lineTotal = calculateLineTotal(interim)
        )
    }

    fun nearlyEqual(a: Double, b: Double): Boolean = abs(a - b) < 0.01

    /**
     * Role-Based Access Control matrix for workspace staff (never grants Super Admin).
     */
    object RolePermissions {
        fun canCreateInvoice(role: BusinessRole): Boolean =
            role in setOf(BusinessRole.OWNER, BusinessRole.MANAGER, BusinessRole.CASHIER, BusinessRole.STAFF)

        fun canCancelInvoice(role: BusinessRole): Boolean =
            role in setOf(BusinessRole.OWNER, BusinessRole.MANAGER)

        fun canManageInventory(role: BusinessRole): Boolean =
            role in setOf(BusinessRole.OWNER, BusinessRole.MANAGER, BusinessRole.INVENTORY_STAFF, BusinessRole.STAFF)

        fun canManageProducts(role: BusinessRole): Boolean =
            role in setOf(BusinessRole.OWNER, BusinessRole.MANAGER, BusinessRole.INVENTORY_STAFF, BusinessRole.STAFF)

        fun canManageCustomers(role: BusinessRole): Boolean =
            role in setOf(BusinessRole.OWNER, BusinessRole.MANAGER, BusinessRole.CASHIER, BusinessRole.STAFF)

        fun canViewAnalytics(role: BusinessRole): Boolean =
            role in setOf(BusinessRole.OWNER, BusinessRole.MANAGER, BusinessRole.VIEWER)

        fun canEditBusinessProfile(role: BusinessRole): Boolean =
            role == BusinessRole.OWNER

        fun canManageStaff(role: BusinessRole): Boolean =
            role == BusinessRole.OWNER

        fun canManageTemplates(role: BusinessRole): Boolean =
            role in setOf(BusinessRole.OWNER, BusinessRole.MANAGER, BusinessRole.INVENTORY_STAFF, BusinessRole.STAFF)

        fun canRecordLabelBatch(role: BusinessRole): Boolean =
            role in setOf(
                BusinessRole.OWNER,
                BusinessRole.MANAGER,
                BusinessRole.CASHIER,
                BusinessRole.INVENTORY_STAFF,
                BusinessRole.STAFF
            )

        fun canManageDynamicQr(role: BusinessRole): Boolean =
            role in setOf(BusinessRole.OWNER, BusinessRole.MANAGER, BusinessRole.INVENTORY_STAFF, BusinessRole.STAFF)

        fun canDeleteDynamicQr(role: BusinessRole): Boolean =
            role in setOf(BusinessRole.OWNER, BusinessRole.MANAGER)

        fun canDeleteDraftInvoice(role: BusinessRole): Boolean =
            role in setOf(BusinessRole.OWNER, BusinessRole.MANAGER)
    }

    fun buildInvoiceFromCart(
        existing: Invoice?,
        invoiceNumber: String,
        businessId: String,
        ownerId: String,
        memberUids: List<String>,
        currency: String,
        customerId: String,
        customerName: String,
        customerPhone: String,
        items: List<InvoiceLineItem>,
        invoiceDiscountType: InvoiceDiscountType,
        invoiceDiscountValue: Double,
        taxPercent: Double,
        deliveryCharge: Double,
        paidAmount: Double,
        paymentMethod: String,
        notes: String,
        createdBy: String,
        status: String
    ): Invoice {
        val normalizedItems = items.map(::normalizeLineItem)
        val totals = calculateTotals(
            items = normalizedItems,
            invoiceDiscountType = invoiceDiscountType,
            invoiceDiscountValue = invoiceDiscountValue,
            taxPercent = taxPercent,
            deliveryCharge = deliveryCharge,
            paidAmount = paidAmount
        )
        return Invoice(
            id = existing?.id ?: "",
            businessId = businessId,
            ownerId = ownerId,
            memberUids = memberUids,
            invoiceNumber = invoiceNumber,
            status = status,
            customerId = customerId,
            customerName = customerName.trim().ifBlank { "Walk-in Customer" },
            customerPhone = customerPhone.trim(),
            items = normalizedItems,
            itemCount = normalizedItems.size.toLong(),
            totalQuantity = normalizedItems.sumOf { it.quantity },
            subtotal = totals.subtotal,
            invoiceDiscountType = invoiceDiscountType.name,
            invoiceDiscountValue = invoiceDiscountValue.coerceAtLeast(0.0),
            invoiceDiscountAmount = totals.invoiceDiscountAmount,
            taxPercent = taxPercent.coerceIn(0.0, 100.0),
            taxAmount = totals.taxAmount,
            deliveryCharge = totals.deliveryCharge,
            grandTotal = totals.grandTotal,
            paidAmount = totals.paidAmount,
            dueAmount = totals.dueAmount,
            paymentMethod = paymentMethod,
            paymentStatus = totals.paymentStatus.name,
            currency = currency,
            notes = notes.trim(),
            loyaltyPointsAwarded = if (status == "COMPLETED") calculateLoyaltyPoints(totals.grandTotal, currency) else 0L,
            createdBy = existing?.createdBy?.ifBlank { createdBy } ?: createdBy
        )
    }
}
