package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class BarcodeFormatType(val label: String, val hint: String) {
    CODE_128("Code 128", "General-purpose letters & numbers"),
    EAN_13("EAN-13", "13-digit retail barcode"),
    EAN_8("EAN-8", "8-digit compact retail barcode"),
    UPC_A("UPC-A", "12-digit North American retail barcode"),
    CODE_39("Code 39", "A-Z, 0-9, and -. $/+%");

    companion object {
        fun fromRaw(raw: String): BarcodeFormatType =
            entries.firstOrNull { it.name == raw } ?: CODE_128
    }
}

enum class LabelCodeMode(val label: String) {
    BARCODE_ONLY("Barcode Only"),
    QR_ONLY("QR Only"),
    BOTH("Barcode + QR");

    companion object {
        fun fromRaw(raw: String): LabelCodeMode =
            entries.firstOrNull { it.name == raw } ?: BOTH
    }
}

enum class LabelElementPosition(val label: String) {
    TOP("Top"),
    CENTER("Center"),
    BOTTOM("Bottom"),
    LEFT("Left"),
    RIGHT("Right");

    companion object {
        fun fromRaw(raw: String): LabelElementPosition =
            entries.firstOrNull { it.name == raw } ?: BOTTOM
    }
}

enum class LabelFooterAlign(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right");

    companion object {
        fun fromRaw(raw: String): LabelFooterAlign =
            entries.firstOrNull { it.name == raw } ?: CENTER
    }
}

enum class BusinessRole(val displayName: String) {
    OWNER("Business Owner"),
    MANAGER("Manager"),
    CASHIER("Cashier"),
    INVENTORY_STAFF("Inventory Staff"),
    STAFF("Staff"),
    VIEWER("Viewer");

    companion object {
        fun fromRaw(raw: String): BusinessRole =
            entries.firstOrNull { it.name == raw } ?: VIEWER

        val assignableRoles: List<BusinessRole> = listOf(MANAGER, CASHIER, INVENTORY_STAFF, VIEWER)
    }
}

enum class PlanTier(val displayName: String) {
    FREE("Free"),
    PRO("Pro"),
    BUSINESS("Business"),
    ENTERPRISE("Enterprise");

    companion object {
        fun fromRaw(raw: String): PlanTier =
            entries.firstOrNull { it.name == raw } ?: FREE
    }
}

enum class SubscriptionStatus(val displayName: String) {
    TRIAL("Trial"),
    ACTIVE("Active"),
    PAST_DUE("Past Due"),
    EXPIRED("Expired"),
    CANCELLED("Cancelled"),
    SUSPENDED("Suspended");

    companion object {
        fun fromRaw(raw: String): SubscriptionStatus =
            entries.firstOrNull { it.name == raw } ?: TRIAL
    }
}

enum class StockTxType(val displayName: String) {
    STOCK_IN("Stock In"),
    STOCK_OUT("Stock Out"),
    ADJUSTMENT("Adjustment"),
    SALE("Sale"),
    SALE_RETURN("Sale Return"),
    PURCHASE("Purchase");

    companion object {
        fun fromRaw(raw: String): StockTxType =
            entries.firstOrNull { it.name == raw } ?: ADJUSTMENT
    }
}

enum class InvoiceStatus(val displayName: String) {
    DRAFT("Draft"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled");

    companion object {
        fun fromRaw(raw: String): InvoiceStatus =
            entries.firstOrNull { it.name == raw } ?: DRAFT
    }
}

enum class InvoiceDiscountType(val displayName: String, val symbol: String) {
    FIXED("Fixed", "৳"),
    PERCENT("Percent", "%");

    companion object {
        fun fromRaw(raw: String): InvoiceDiscountType =
            entries.firstOrNull { it.name == raw } ?: FIXED
    }
}

enum class InvoicePaymentStatus(val displayName: String) {
    PAID("Paid"),
    PARTIAL("Partial"),
    UNPAID("Unpaid");

    companion object {
        fun fromRaw(raw: String): InvoicePaymentStatus =
            entries.firstOrNull { it.name == raw } ?: UNPAID
    }
}

enum class PaymentMethod(val displayName: String) {
    CASH("Cash"),
    BKASH("bKash"),
    NAGAD("Nagad"),
    BANK_TRANSFER("Bank Transfer"),
    OTHER("Other");

    companion object {
        fun fromRaw(raw: String): PaymentMethod =
            entries.firstOrNull { it.name == raw } ?: CASH
    }
}

/**
 * Legacy preset identifiers kept for 100% Firestore backward compatibility.
 * New 15-preset catalog lives in [LabelPresets].
 */
enum class LabelPresetStyle(val displayName: String) {
    CLASSIC_RETAIL("Classic White"),
    MINIMAL_NAVY("Corporate Blue"),
    PHARMACY_EXPIRY("Fresh Green"),
    DISCOUNT_PROMO("Professional Red"),
    BOUTIQUE_QR("Royal Purple"),
    THERMAL_COMPACT("Monochrome");

    companion object {
        fun fromRaw(raw: String): LabelPresetStyle =
            entries.firstOrNull { it.name == raw } ?: CLASSIC_RETAIL
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val photoUrl: String = "",
    val preferredLanguage: String = "en",
    val activeBusinessId: String = "",
    val accountStatus: String = "ACTIVE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PlatformAdminRecord(
    @DocumentId val id: String = "",
    val uid: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val role: String = "super_admin",
    val status: String = "active",
    val isBootstrapOwner: Boolean = false,
    val createdBy: String = "",
    val assignedBy: String = "",
    val revokedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val assignedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @ServerTimestamp val revokedAt: Timestamp? = null,
    // Legacy optional diagnostic fields; Spark-compatible authorization does not use custom claims.
    val claimVerified: Boolean? = null,
    val authDisabled: Boolean? = null,
    val emailVerified: Boolean? = null
) {
    val effectiveUid: String get() = uid.ifBlank { userId.ifBlank { id } }
    val isActive: Boolean get() = status.equals("active", ignoreCase = true)
    val effectiveCreatedBy: String get() = createdBy.ifBlank { assignedBy.ifBlank { "system" } }
}

@Keep
@IgnoreExtraProperties
data class PlatformAdminInvite(
    @DocumentId val id: String = "",
    val email: String = "",
    val note: String = "",
    val status: String = "PENDING",
    val accountExists: Boolean = false,
    val emailVerified: Boolean = false,
    val resolvedUid: String = "",
    val invitedByUid: String = "",
    val invitedByEmail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @ServerTimestamp val resolvedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserNotification(
    @DocumentId val id: String = "",
    val type: String = "",
    val title: String = "",
    val message: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class AdminAuthStatus(
    val isAuthorized: Boolean = false,
    // Retained for UI/API compatibility; Spark-compatible access does not use custom claims.
    val hasCustomClaim: Boolean = false,
    val isEmailVerified: Boolean = false,
    val hasActiveRecord: Boolean = false,
    val recordStatus: String = "",
    val recordRole: String = "",
    val isBootstrapOwner: Boolean = false,
    val detail: String = ""
)

@Keep
@IgnoreExtraProperties
data class PublicPageConfig(
    val whatsappDefaultMessage: String = "",
    val primaryHex: String = "#0EA5E9",
    val secondaryHex: String = "#0F172A",
    val accentHex: String = "#10B981",
    val showLogo: Boolean = true,
    val showTagline: Boolean = true,
    val showDescription: Boolean = true,
    val showAddress: Boolean = true,
    val showPhone: Boolean = true,
    val showWhatsapp: Boolean = true,
    val showEmail: Boolean = true,
    val showWebsite: Boolean = true,
    val showFacebook: Boolean = true,
    val showInstagram: Boolean = true,
    val showYoutube: Boolean = true,
    val showTiktok: Boolean = true,
    val showMessenger: Boolean = true,
    val showMaps: Boolean = true,
    val showProductPriceDefault: Boolean = true,
    val showProductAvailabilityDefault: Boolean = true,
    val showProductBatchDefault: Boolean = false,
    val showProductMfgDefault: Boolean = false,
    val showProductExpiryDefault: Boolean = false
)

@Keep
@IgnoreExtraProperties
data class Business(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val name: String = "",
    val tagline: String = "",
    val ownerName: String = "",
    val email: String = "",
    val phone: String = "",
    val address: String = "",
    val country: String = "Bangladesh",
    val city: String = "Dhaka",
    val category: String = "Retail & Commerce",
    val website: String = "",
    val whatsapp: String = "",
    val facebookUrl: String = "",
    val instagramUrl: String = "",
    val youtubeUrl: String = "",
    val tiktokUrl: String = "",
    val messengerUrl: String = "",
    val mapsUrl: String = "",
    val description: String = "",
    val taxId: String = "",
    val logoDataUrl: String = "",
    val currency: String = "BDT",
    val language: String = "en",
    val defaultLabelWidthMm: Long = 50L,
    val defaultLabelHeightMm: Long = 30L,
    val defaultTemplate: String = "CLASSIC_WHITE",
    val showBusinessInfoOnLabels: Boolean = true,
    val privateOwnerWorkspace: Boolean = false,
    val publicProfileEnabled: Boolean = false,
    val publicBusinessId: String = "",
    val publicBaseDomain: String = "",
    val publicProductsEnabled: Boolean = false,
    val publicPageConfig: PublicPageConfig = PublicPageConfig(),
    val status: String = "ACTIVE",
    val planId: String = PlanTier.FREE.name,
    val memberUids: List<String> = emptyList(),
    val memberRoles: Map<String, String> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BusinessMember(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val role: String = BusinessRole.STAFF.name,
    val status: String = "INVITED",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val sku: String = "",
    val productCode: String = "",
    val category: String = "General",
    val brand: String = "",
    val description: String = "",
    val imageDataUrl: String = "",
    val barcode: String = "",
    val barcodeFormat: String = BarcodeFormatType.CODE_128.name,
    val isAutoBarcode: Boolean = true,
    val qrPayload: String = "",
    val purchasePrice: Double = 0.0,
    val sellingPrice: Double = 0.0,
    val discountPercent: Double = 0.0,
    val stock: Long = 0L,
    val lowStockThreshold: Long = 10L,
    val unit: String = "pcs",
    val batchNumber: String = "",
    val mfgDate: String = "",
    val expiryDate: String = "",
    val variants: List<String> = emptyList(),
    val publicProductEnabled: Boolean = false,
    val publicProductId: String = "",
    val publishPrice: Boolean = true,
    val publishAvailability: Boolean = true,
    val publishBatch: Boolean = false,
    val publishMfgDate: Boolean = false,
    val publishExpiryDate: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val discountedPrice: Double
        get() = (sellingPrice * (1.0 - (discountPercent.coerceIn(0.0, 100.0) / 100.0)))

    val lowStock: Boolean
        get() = stock <= lowStockThreshold
}

@Keep
@IgnoreExtraProperties
data class LabelTemplate(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "Classic White",
    val widthMm: Long = 50L,
    val heightMm: Long = 30L,
    val stylePreset: String = "CLASSIC_WHITE",
    val showLogo: Boolean = true,
    val showBusinessName: Boolean = true,
    val showSku: Boolean = true,
    val showPrice: Boolean = true,
    val showDiscount: Boolean = true,
    val showBarcode: Boolean = true,
    val showQr: Boolean = false,
    val showBatch: Boolean = false,
    val showMfgDate: Boolean = false,
    val showExpiryDate: Boolean = false,
    val showFooterPhone: Boolean = false,
    val showFooterWebsite: Boolean = false,
    val showFooterEmail: Boolean = false,
    val showFooterAddress: Boolean = false,
    val customText: String = "",
    val footerAlign: String = LabelFooterAlign.CENTER.name,
    val codeMode: String = "", // empty falls back to showBarcode/showQr for legacy docs
    val barcodePosition: String = LabelElementPosition.BOTTOM.name,
    val qrPosition: String = LabelElementPosition.RIGHT.name,
    val marginTopMm: Double = -1.0, // < 0 means automatic sensible margin from dimensions
    val marginBottomMm: Double = -1.0,
    val marginLeftMm: Double = -1.0,
    val marginRightMm: Double = -1.0,
    val innerPaddingMm: Double = -1.0,
    val elementGapMm: Double = -1.0,
    val accentHex: String = "", // empty means preset default
    val bgHex: String = "",
    val textHex: String = "",
    val secondaryTextHex: String = "",
    val borderHex: String = "",
    val barcodeBgHex: String = "",
    val qrBgHex: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun effectiveCodeMode(): LabelCodeMode =
        if (codeMode.isNotBlank()) LabelCodeMode.fromRaw(codeMode)
        else when {
            showBarcode && showQr -> LabelCodeMode.BOTH
            showQr -> LabelCodeMode.QR_ONLY
            else -> LabelCodeMode.BARCODE_ONLY
        }
}

@Keep
@IgnoreExtraProperties
data class BillingBatchItem(
    val productId: String = "",
    val productName: String = "",
    val sku: String = "",
    val barcode: String = "",
    val barcodeFormat: String = BarcodeFormatType.CODE_128.name,
    val historicalPrice: Double = 0.0,
    val discountPercent: Double = 0.0,
    val quantity: Long = 1L
)

@Keep
@IgnoreExtraProperties
data class BillingRecord(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val batchType: String = "SINGLE",
    val itemCount: Long = 1L,
    val items: List<BillingBatchItem> = emptyList(),
    val productId: String = "",
    val productName: String = "",
    val historicalPrice: Double = 0.0,
    val discountPercent: Double = 0.0,
    val quantity: Long = 1L,
    val totalAmount: Double = 0.0,
    val currency: String = "BDT",
    val templateName: String = "",
    val widthMm: Long = 50L,
    val heightMm: Long = 30L,
    val layoutMode: String = "THERMAL",
    val pdfFileName: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InventoryTransaction(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val productId: String = "",
    val productName: String = "",
    val type: String = StockTxType.STOCK_IN.name,
    val quantityDelta: Long = 0L,
    val previousStock: Long = 0L,
    val newStock: Long = 0L,
    val note: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UsageCounter(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val periodKey: String = "",
    val labelsGenerated: Long = 0L,
    val pdfExports: Long = 0L,
    val barcodesGenerated: Long = 0L,
    val qrGenerated: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SubscriptionPlan(
    @DocumentId val id: String = "",
    val planCode: String = PlanTier.FREE.name,
    val name: String = "Free",
    val monthlyPrice: Double = 0.0,
    val yearlyPrice: Double = 0.0,
    val currency: String = "BDT",
    val productLimit: Long = 50L,
    val staffLimit: Long = 1L,
    val monthlyPdfLimit: Long = 20L,
    val barcodeLimit: Long = 200L,
    val qrLimit: Long = 100L,
    val trialDays: Long = 14L,
    val visible: Boolean = true,
    val features: List<String> = emptyList(),
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Subscription(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val planId: String = PlanTier.FREE.name,
    val status: String = SubscriptionStatus.TRIAL.name,
    val billingCycle: String = "MONTHLY",
    val paymentProvider: String = "",
    val paymentReference: String = "",
    val startDate: String = "",
    val endDate: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorEmail: String = "",
    val businessId: String = "",
    val action: String = "",
    val summary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InvoiceLineItem(
    val productId: String = "",
    val productName: String = "",
    val sku: String = "",
    val barcode: String = "",
    val variant: String = "",
    val unit: String = "pcs",
    val quantity: Long = 1L,
    val unitPrice: Double = 0.0,
    val costPrice: Double = 0.0,
    val discountType: String = InvoiceDiscountType.FIXED.name,
    val discountValue: Double = 0.0,
    val lineDiscountAmount: Double = 0.0,
    val lineTotal: Double = 0.0
)

@Keep
@IgnoreExtraProperties
data class Invoice(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val invoiceNumber: String = "",
    val status: String = InvoiceStatus.DRAFT.name,
    val customerId: String = "",
    val customerName: String = "Walk-in Customer",
    val customerPhone: String = "",
    val items: List<InvoiceLineItem> = emptyList(),
    val itemCount: Long = 0L,
    val totalQuantity: Long = 0L,
    val subtotal: Double = 0.0,
    val invoiceDiscountType: String = InvoiceDiscountType.FIXED.name,
    val invoiceDiscountValue: Double = 0.0,
    val invoiceDiscountAmount: Double = 0.0,
    val taxPercent: Double = 0.0,
    val taxAmount: Double = 0.0,
    val deliveryCharge: Double = 0.0,
    val grandTotal: Double = 0.0,
    val paidAmount: Double = 0.0,
    val dueAmount: Double = 0.0,
    val paymentMethod: String = PaymentMethod.CASH.name,
    val paymentStatus: String = InvoicePaymentStatus.UNPAID.name,
    val currency: String = "BDT",
    val notes: String = "",
    val invoiceTemplateId: String = "",
    val loyaltyPointsAwarded: Long = 0L,
    val stockDeducted: Boolean = false,
    val cancelReason: String = "",
    val createdBy: String = "",
    val cancelledBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @ServerTimestamp val cancelledAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Customer(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val totalPurchases: Double = 0.0,
    val outstandingBalance: Double = 0.0,
    val loyaltyPoints: Long = 0L,
    val invoiceCount: Long = 0L,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Supplier(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val company: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PurchaseItem(
    val productId: String = "",
    val productName: String = "",
    val sku: String = "",
    val quantity: Long = 1L,
    val unitCost: Double = 0.0,
    val lineTotal: Double = 0.0
)

@Keep
@IgnoreExtraProperties
data class PurchaseRecord(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val supplierId: String = "",
    val supplierName: String = "",
    val referenceNo: String = "",
    val items: List<PurchaseItem> = emptyList(),
    val totalAmount: Double = 0.0,
    val currency: String = "BDT",
    val note: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DynamicQrRecord(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val label: String = "",
    val category: String = "WEBSITE",
    val targetContent: String = "",
    val fgHex: String = "#0EA5E9",
    val sizePx: Long = 640L,
    val errorCorrection: String = "M",
    val scanCount: Long = 0L,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object LabelSizes {
    val standardMm = listOf(
        30L to 20L,
        40L to 30L,
        50L to 30L,
        50L to 40L,
        60L to 40L,
        70L to 50L,
        80L to 50L,
        100L to 60L,
    )
}
