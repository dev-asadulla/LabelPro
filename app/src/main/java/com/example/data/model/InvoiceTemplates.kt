package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class InvoiceLayoutPreset(val displayName: String, val subtitle: String) {
    MODERN_MINIMAL("Modern Minimal", "Clean lines, crisp spacing, subtle accent bar"),
    PREMIUM_CORPORATE("Premium Corporate", "Executive header band, structured grid & metadata"),
    ELEGANT("Elegant", "Centered serif-feel header, refined borders & calm tones"),
    COLORFUL_BUSINESS("Colorful Business", "Bold brand header banner with vibrant highlights"),
    CLASSIC("Classic", "Traditional boxed invoice table & conservative layout"),
    COMPACT_THERMAL("Compact Thermal", "Space-efficient receipt for 58mm / 80mm printers");

    companion object {
        fun fromRaw(raw: String): InvoiceLayoutPreset =
            entries.firstOrNull { it.name == raw } ?: MODERN_MINIMAL
    }
}

enum class InvoicePaperSize(val displayName: String, val widthPt: Int, val heightPt: Int, val isThermal: Boolean) {
    A4("A4 (210 × 297 mm)", 595, 842, false),
    THERMAL_80MM("Thermal 80mm", 227, 680, true),
    THERMAL_58MM("Thermal 58mm", 164, 620, true);

    companion object {
        fun fromRaw(raw: String): InvoicePaperSize =
            entries.firstOrNull { it.name == raw } ?: A4
    }
}

enum class InvoiceFontChoice(val displayName: String) {
    NOTO_SANS_BENGALI("Noto Sans Bengali (EN + বাংলা)"),
    PLUS_JAKARTA_SANS("Plus Jakarta Sans"),
    INTER("Inter"),
    JETBRAINS_MONO("JetBrains Mono");

    companion object {
        fun fromRaw(raw: String): InvoiceFontChoice =
            entries.firstOrNull { it.name == raw } ?: NOTO_SANS_BENGALI
    }
}

enum class InvoiceAlign(val displayName: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right");

    companion object {
        fun fromRaw(raw: String): InvoiceAlign =
            entries.firstOrNull { it.name == raw } ?: LEFT
    }
}

enum class InvoiceLogoPlacement(val displayName: String) {
    LEFT("Left"),
    TOP_CENTER("Top Center"),
    RIGHT("Right"),
    HIDDEN("Hidden");

    companion object {
        fun fromRaw(raw: String): InvoiceLogoPlacement =
            entries.firstOrNull { it.name == raw } ?: LEFT
    }
}

enum class InvoiceNumberPlacement(val displayName: String) {
    TOP_RIGHT("Top Right"),
    BELOW_HEADER("Below Header"),
    TOP_LEFT("Top Left");

    companion object {
        fun fromRaw(raw: String): InvoiceNumberPlacement =
            entries.firstOrNull { it.name == raw } ?: TOP_RIGHT
    }
}

enum class InvoiceTableStyle(val displayName: String) {
    STRIPED("Striped Rows"),
    BORDERED("Grid Border"),
    CLEAN("Minimal Dividers");

    companion object {
        fun fromRaw(raw: String): InvoiceTableStyle =
            entries.firstOrNull { it.name == raw } ?: STRIPED
    }
}

@Keep
@IgnoreExtraProperties
data class InvoiceTemplate(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "Modern Minimal",
    val isDefault: Boolean = false,
    val layoutPreset: String = InvoiceLayoutPreset.MODERN_MINIMAL.name,
    val paperSize: String = InvoicePaperSize.A4.name,

    // Colors
    val primaryColorHex: String = "#0EA5E9",
    val secondaryColorHex: String = "#0F172A",
    val headerBgHex: String = "#FFFFFF",
    val tableHeaderBgHex: String = "#0EA5E9",
    val tableRowBgHex: String = "#F8FAFC",
    val textColorHex: String = "#0F172A",
    val totalHighlightHex: String = "#0EA5E9",
    val borderColorHex: String = "#CBD5E1",
    val footerBgHex: String = "#FFFFFF",

    // Typography
    val titleFont: String = InvoiceFontChoice.PLUS_JAKARTA_SANS.name,
    val businessNameFont: String = InvoiceFontChoice.PLUS_JAKARTA_SANS.name,
    val bodyFont: String = InvoiceFontChoice.NOTO_SANS_BENGALI.name,
    val tableFont: String = InvoiceFontChoice.NOTO_SANS_BENGALI.name,
    val totalFont: String = InvoiceFontChoice.PLUS_JAKARTA_SANS.name,
    val titleFontSizeSp: Float = 20f,
    val businessNameFontSizeSp: Float = 17f,
    val bodyFontSizeSp: Float = 9.5f,
    val tableFontSizeSp: Float = 9.0f,
    val totalFontSizeSp: Float = 12f,
    val titleBold: Boolean = true,
    val businessNameBold: Boolean = true,
    val bodyBold: Boolean = false,
    val tableHeaderBold: Boolean = true,
    val totalBold: Boolean = true,

    // Branding & Header
    val logoPlacement: String = InvoiceLogoPlacement.LEFT.name,
    val logoSizePt: Float = 44f,
    val headerAlignment: String = InvoiceAlign.LEFT.name,
    val invoiceNumberPlacement: String = InvoiceNumberPlacement.TOP_RIGHT.name,
    val tableStyle: String = InvoiceTableStyle.STRIPED.name,
    val showLogo: Boolean = true,
    val showBusinessName: Boolean = true,
    val showTagline: Boolean = true,
    val showAddress: Boolean = true,
    val showPhone: Boolean = true,
    val showWhatsapp: Boolean = true,
    val showEmail: Boolean = true,
    val showWebsite: Boolean = true,
    val showFacebook: Boolean = false,
    val showInstagram: Boolean = false,
    val showYoutube: Boolean = false,
    val showTiktok: Boolean = false,
    val showMaps: Boolean = false,
    val showTaxId: Boolean = true,

    // Sections
    val invoiceTitleText: String = "INVOICE",
    val showCustomerSection: Boolean = true,
    val showPaymentInfo: Boolean = true,
    val showItemSku: Boolean = true,
    val showItemDiscount: Boolean = true,
    val showNotes: Boolean = true,
    val showFooter: Boolean = true,
    val termsAndConditions: String = "",
    val thankYouMessage: String = "Thank you for your business!",
    val footerCustomText: String = "",
    val footerAlignment: String = InvoiceAlign.CENTER.name,

    // Dynamic Business Profile QR
    val includeDynamicBusinessQr: Boolean = false,
    val qrCaption: String = "Scan for business profile & contact",
    val qrSizePt: Float = 62f,

    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class InvoiceColorPalette(
    val label: String,
    val primary: String,
    val secondary: String,
    val headerBg: String,
    val tableHeader: String,
    val tableRow: String,
    val text: String,
    val totalHighlight: String,
    val border: String,
    val footerBg: String
)

object InvoiceTemplatePresets {
    val colorPalettes: List<InvoiceColorPalette> = listOf(
        InvoiceColorPalette("Sky Blue", "#0EA5E9", "#0F172A", "#FFFFFF", "#0EA5E9", "#F8FAFC", "#0F172A", "#0284C7", "#CBD5E1", "#FFFFFF"),
        InvoiceColorPalette("Navy Exec", "#1E3A8A", "#0F172A", "#1E3A8A", "#1E3A8A", "#F1F5F9", "#0F172A", "#1D4ED8", "#CBD5E1", "#F8FAFC"),
        InvoiceColorPalette("Emerald", "#059669", "#064E3B", "#ECFDF5", "#059669", "#F0FDF4", "#064E3B", "#047857", "#A7F3D0", "#ECFDF5"),
        InvoiceColorPalette("Royal Gold", "#92400E", "#1C1917", "#FFFBEB", "#78350F", "#FEF3C7", "#1C1917", "#B45309", "#FDE68A", "#FFFBEB"),
        InvoiceColorPalette("Berry Pop", "#DB2777", "#500724", "#DB2777", "#BE185D", "#FDF2F8", "#1F2937", "#DB2777", "#FBCFE8", "#FDF2F8"),
        InvoiceColorPalette("Slate Mono", "#111827", "#374151", "#FFFFFF", "#111827", "#F3F4F6", "#111827", "#111827", "#D1D5DB", "#FFFFFF"),
        InvoiceColorPalette("Sunset", "#EA580C", "#431407", "#FFF7ED", "#EA580C", "#FFEDD5", "#1F2937", "#C2410C", "#FED7AA", "#FFF7ED"),
        InvoiceColorPalette("Indigo", "#4F46E5", "#1E1B4B", "#4F46E5", "#4338CA", "#EEF2FF", "#1E1B4B", "#4F46E5", "#C7D2FE", "#EEF2FF")
    )

    fun fromPreset(preset: InvoiceLayoutPreset, businessId: String = "", ownerId: String = "", memberUids: List<String> = emptyList()): InvoiceTemplate {
        val base = InvoiceTemplate(
            businessId = businessId,
            ownerId = ownerId,
            memberUids = memberUids,
            name = preset.displayName,
            layoutPreset = preset.name
        )
        return when (preset) {
            InvoiceLayoutPreset.MODERN_MINIMAL -> base.copy(
                primaryColorHex = "#0EA5E9",
                secondaryColorHex = "#0F172A",
                headerBgHex = "#FFFFFF",
                tableHeaderBgHex = "#0EA5E9",
                tableRowBgHex = "#F8FAFC",
                totalHighlightHex = "#0284C7",
                borderColorHex = "#CBD5E1",
                tableStyle = InvoiceTableStyle.CLEAN.name,
                logoPlacement = InvoiceLogoPlacement.LEFT.name,
                headerAlignment = InvoiceAlign.LEFT.name
            )
            InvoiceLayoutPreset.PREMIUM_CORPORATE -> base.copy(
                primaryColorHex = "#1E3A8A",
                secondaryColorHex = "#0F172A",
                headerBgHex = "#1E3A8A",
                tableHeaderBgHex = "#1E3A8A",
                tableRowBgHex = "#F1F5F9",
                totalHighlightHex = "#1D4ED8",
                borderColorHex = "#94A3B8",
                tableStyle = InvoiceTableStyle.STRIPED.name,
                logoPlacement = InvoiceLogoPlacement.LEFT.name,
                invoiceNumberPlacement = InvoiceNumberPlacement.TOP_RIGHT.name
            )
            InvoiceLayoutPreset.ELEGANT -> base.copy(
                primaryColorHex = "#92400E",
                secondaryColorHex = "#1C1917",
                headerBgHex = "#FFFBEB",
                tableHeaderBgHex = "#78350F",
                tableRowBgHex = "#FEF9C3",
                textColorHex = "#1C1917",
                totalHighlightHex = "#B45309",
                borderColorHex = "#D6D3D1",
                footerBgHex = "#FFFBEB",
                tableStyle = InvoiceTableStyle.CLEAN.name,
                logoPlacement = InvoiceLogoPlacement.TOP_CENTER.name,
                headerAlignment = InvoiceAlign.CENTER.name,
                invoiceNumberPlacement = InvoiceNumberPlacement.BELOW_HEADER.name
            )
            InvoiceLayoutPreset.COLORFUL_BUSINESS -> base.copy(
                primaryColorHex = "#4F46E5",
                secondaryColorHex = "#059669",
                headerBgHex = "#4F46E5",
                tableHeaderBgHex = "#059669",
                tableRowBgHex = "#EEF2FF",
                totalHighlightHex = "#4F46E5",
                borderColorHex = "#C7D2FE",
                footerBgHex = "#F5F3FF",
                tableStyle = InvoiceTableStyle.STRIPED.name,
                logoPlacement = InvoiceLogoPlacement.LEFT.name
            )
            InvoiceLayoutPreset.CLASSIC -> base.copy(
                primaryColorHex = "#111827",
                secondaryColorHex = "#374151",
                headerBgHex = "#FFFFFF",
                tableHeaderBgHex = "#1F2937",
                tableRowBgHex = "#F3F4F6",
                textColorHex = "#111827",
                totalHighlightHex = "#111827",
                borderColorHex = "#9CA3AF",
                tableStyle = InvoiceTableStyle.BORDERED.name,
                logoPlacement = InvoiceLogoPlacement.LEFT.name
            )
            InvoiceLayoutPreset.COMPACT_THERMAL -> base.copy(
                paperSize = InvoicePaperSize.THERMAL_80MM.name,
                primaryColorHex = "#000000",
                secondaryColorHex = "#111827",
                headerBgHex = "#FFFFFF",
                tableHeaderBgHex = "#000000",
                tableRowBgHex = "#FFFFFF",
                textColorHex = "#000000",
                totalHighlightHex = "#000000",
                borderColorHex = "#6B7280",
                footerBgHex = "#FFFFFF",
                titleFontSizeSp = 12f,
                businessNameFontSizeSp = 11f,
                bodyFontSizeSp = 7.5f,
                tableFontSizeSp = 7.2f,
                totalFontSizeSp = 9.5f,
                logoSizePt = 28f,
                logoPlacement = InvoiceLogoPlacement.TOP_CENTER.name,
                headerAlignment = InvoiceAlign.CENTER.name,
                invoiceNumberPlacement = InvoiceNumberPlacement.BELOW_HEADER.name,
                tableStyle = InvoiceTableStyle.CLEAN.name,
                showItemSku = false,
                qrSizePt = 54f
            )
        }
    }
}
