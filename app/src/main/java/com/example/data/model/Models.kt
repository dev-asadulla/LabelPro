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
    OWNER("Owner"),
    MANAGER("Manager"),
    STAFF("Staff"),
    VIEWER("Viewer");

    companion object {
        fun fromRaw(raw: String): BusinessRole =
            entries.firstOrNull { it.name == raw } ?: VIEWER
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
    ADJUSTMENT("Adjustment");

    companion object {
        fun fromRaw(raw: String): StockTxType =
            entries.firstOrNull { it.name == raw } ?: ADJUSTMENT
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
    // Populated only from Cloud Function `listSuperAdminOverview` (not stored in Firestore)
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
data class Business(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val name: String = "",
    val ownerName: String = "",
    val email: String = "",
    val phone: String = "",
    val address: String = "",
    val country: String = "Bangladesh",
    val city: String = "Dhaka",
    val category: String = "Retail & Commerce",
    val website: String = "",
    val taxId: String = "",
    val logoDataUrl: String = "",
    val currency: String = "BDT",
    val language: String = "en",
    val defaultLabelWidthMm: Long = 50L,
    val defaultLabelHeightMm: Long = 30L,
    val defaultTemplate: String = "CLASSIC_WHITE",
    val showBusinessInfoOnLabels: Boolean = true,
    val privateOwnerWorkspace: Boolean = false,
    val status: String = "ACTIVE",
    val planId: String = PlanTier.FREE.name,
    val memberUids: List<String> = emptyList(),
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
