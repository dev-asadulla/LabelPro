package com.example.data.model

data class LabelPresetSpec(
    val id: String,
    val displayName: String,
    val bgHex: String,
    val textHex: String,
    val secondaryTextHex: String,
    val accentHex: String,
    val borderHex: String,
    val headerBgHex: String,
    val headerTextHex: String,
    val footerBgHex: String,
    val footerTextHex: String,
    val barcodeBgHex: String = "#FFFFFF",
    val qrBgHex: String = "#FFFFFF",
    val hasHeaderBand: Boolean = false,
    val hasFooterBand: Boolean = false,
    val gradientEndHex: String? = null,
    val borderWidthMm: Float = 0.35f,
    val spacingScale: Float = 1.0f,
    val uppercaseHeader: Boolean = false
)

object LabelPresets {
    val all: List<LabelPresetSpec> = listOf(
        LabelPresetSpec(
            id = "CLASSIC_WHITE",
            displayName = "Classic White",
            bgHex = "#FFFFFF",
            textHex = "#0F172A",
            secondaryTextHex = "#475569",
            accentHex = "#0EA5E9",
            borderHex = "#CBD5E1",
            headerBgHex = "#FFFFFF",
            headerTextHex = "#0EA5E9",
            footerBgHex = "#F8FAFC",
            footerTextHex = "#475569",
            hasFooterBand = true
        ),
        LabelPresetSpec(
            id = "MODERN_MINIMAL",
            displayName = "Modern Minimal",
            bgHex = "#FAFAFA",
            textHex = "#18181B",
            secondaryTextHex = "#52525B",
            accentHex = "#27272A",
            borderHex = "#E4E4E7",
            headerBgHex = "#FAFAFA",
            headerTextHex = "#71717A",
            footerBgHex = "#FAFAFA",
            footerTextHex = "#71717A",
            borderWidthMm = 0.2f,
            spacingScale = 1.1f,
            uppercaseHeader = true
        ),
        LabelPresetSpec(
            id = "PREMIUM_BLACK",
            displayName = "Premium Black",
            bgHex = "#111827",
            textHex = "#F9FAFB",
            secondaryTextHex = "#CBD5E1",
            accentHex = "#38BDF8",
            borderHex = "#374151",
            headerBgHex = "#030712",
            headerTextHex = "#38BDF8",
            footerBgHex = "#030712",
            footerTextHex = "#9CA3AF",
            barcodeBgHex = "#FFFFFF",
            qrBgHex = "#FFFFFF",
            hasHeaderBand = true,
            hasFooterBand = true,
            uppercaseHeader = true
        ),
        LabelPresetSpec(
            id = "LUXURY_GOLD",
            displayName = "Luxury Gold",
            bgHex = "#FFFDF7",
            textHex = "#1C1917",
            secondaryTextHex = "#78716C",
            accentHex = "#B45309",
            borderHex = "#D97706",
            headerBgHex = "#1C1917",
            headerTextHex = "#FCD34D",
            footerBgHex = "#FEF3C7",
            footerTextHex = "#92400E",
            hasHeaderBand = true,
            hasFooterBand = true,
            borderWidthMm = 0.55f,
            uppercaseHeader = true
        ),
        LabelPresetSpec(
            id = "CORPORATE_BLUE",
            displayName = "Corporate Blue",
            bgHex = "#FFFFFF",
            textHex = "#0F172A",
            secondaryTextHex = "#475569",
            accentHex = "#0284C7",
            borderHex = "#BAE6FD",
            headerBgHex = "#0EA5E9",
            headerTextHex = "#FFFFFF",
            footerBgHex = "#F0F9FF",
            footerTextHex = "#0369A1",
            hasHeaderBand = true,
            hasFooterBand = true
        ),
        LabelPresetSpec(
            id = "FRESH_GREEN",
            displayName = "Fresh Green",
            bgHex = "#FFFFFF",
            textHex = "#064E3B",
            secondaryTextHex = "#047857",
            accentHex = "#059669",
            borderHex = "#A7F3D0",
            headerBgHex = "#059669",
            headerTextHex = "#FFFFFF",
            footerBgHex = "#ECFDF5",
            footerTextHex = "#065F46",
            hasHeaderBand = true,
            hasFooterBand = true
        ),
        LabelPresetSpec(
            id = "ELEGANT_NAVY",
            displayName = "Elegant Navy",
            bgHex = "#F8FAFC",
            textHex = "#0F172A",
            secondaryTextHex = "#334155",
            accentHex = "#1E3A8A",
            borderHex = "#93C5FD",
            headerBgHex = "#1E3A8A",
            headerTextHex = "#FFFFFF",
            footerBgHex = "#EFF6FF",
            footerTextHex = "#1E40AF",
            hasHeaderBand = true,
            hasFooterBand = true,
            uppercaseHeader = true
        ),
        LabelPresetSpec(
            id = "SOFT_PASTEL",
            displayName = "Soft Pastel",
            bgHex = "#F0F9FF",
            textHex = "#1E293B",
            secondaryTextHex = "#64748B",
            accentHex = "#EC4899",
            borderHex = "#FBCFE8",
            headerBgHex = "#FCE7F3",
            headerTextHex = "#BE185D",
            footerBgHex = "#FDF2F8",
            footerTextHex = "#9D174D",
            hasHeaderBand = true,
            spacingScale = 1.05f
        ),
        LabelPresetSpec(
            id = "CLEAN_GREY",
            displayName = "Clean Grey",
            bgHex = "#F1F5F9",
            textHex = "#0F172A",
            secondaryTextHex = "#475569",
            accentHex = "#334155",
            borderHex = "#CBD5E1",
            headerBgHex = "#E2E8F0",
            headerTextHex = "#1E293B",
            footerBgHex = "#E2E8F0",
            footerTextHex = "#334155",
            hasHeaderBand = true,
            hasFooterBand = true
        ),
        LabelPresetSpec(
            id = "RETAIL_ORANGE",
            displayName = "Retail Orange",
            bgHex = "#FFFFFF",
            textHex = "#1C1917",
            secondaryTextHex = "#57534E",
            accentHex = "#EA580C",
            borderHex = "#FED7AA",
            headerBgHex = "#EA580C",
            headerTextHex = "#FFFFFF",
            footerBgHex = "#FFF7ED",
            footerTextHex = "#9A3412",
            hasHeaderBand = true,
            hasFooterBand = true,
            uppercaseHeader = true
        ),
        LabelPresetSpec(
            id = "PROFESSIONAL_RED",
            displayName = "Professional Red",
            bgHex = "#FFFFFF",
            textHex = "#111827",
            secondaryTextHex = "#4B5563",
            accentHex = "#DC2626",
            borderHex = "#FECACA",
            headerBgHex = "#DC2626",
            headerTextHex = "#FFFFFF",
            footerBgHex = "#FEF2F2",
            footerTextHex = "#991B1B",
            hasHeaderBand = true,
            hasFooterBand = true,
            uppercaseHeader = true
        ),
        LabelPresetSpec(
            id = "ROYAL_PURPLE",
            displayName = "Royal Purple",
            bgHex = "#FFFFFF",
            textHex = "#1E1B4B",
            secondaryTextHex = "#4C1D95",
            accentHex = "#7C3AED",
            borderHex = "#DDD6FE",
            headerBgHex = "#7C3AED",
            headerTextHex = "#FFFFFF",
            footerBgHex = "#F5F3FF",
            footerTextHex = "#5B21B6",
            hasHeaderBand = true,
            hasFooterBand = true
        ),
        LabelPresetSpec(
            id = "ECO_NATURAL",
            displayName = "Eco Natural",
            bgHex = "#FAF6EF",
            textHex = "#292524",
            secondaryTextHex = "#57534E",
            accentHex = "#4D7C0F",
            borderHex = "#D6D3D1",
            headerBgHex = "#ECFCCB",
            headerTextHex = "#365314",
            footerBgHex = "#F5F0E6",
            footerTextHex = "#57534E",
            hasHeaderBand = true,
            hasFooterBand = true
        ),
        LabelPresetSpec(
            id = "MONOCHROME",
            displayName = "Monochrome",
            bgHex = "#FFFFFF",
            textHex = "#000000",
            secondaryTextHex = "#333333",
            accentHex = "#000000",
            borderHex = "#000000",
            headerBgHex = "#000000",
            headerTextHex = "#FFFFFF",
            footerBgHex = "#FFFFFF",
            footerTextHex = "#000000",
            hasHeaderBand = true,
            borderWidthMm = 0.45f,
            spacingScale = 0.92f
        ),
        LabelPresetSpec(
            id = "MODERN_GRADIENT",
            displayName = "Modern Gradient",
            bgHex = "#E0F2FE",
            gradientEndHex = "#F5F3FF",
            textHex = "#0F172A",
            secondaryTextHex = "#334155",
            accentHex = "#0284C7",
            borderHex = "#7DD3FC",
            headerBgHex = "#0EA5E9",
            headerTextHex = "#FFFFFF",
            footerBgHex = "#EFF6FF",
            footerTextHex = "#0369A1",
            barcodeBgHex = "#FFFFFF",
            qrBgHex = "#FFFFFF",
            hasHeaderBand = true,
            hasFooterBand = true
        )
    )

    private val legacyMap = mapOf(
        "CLASSIC_RETAIL" to "CLASSIC_WHITE",
        "MINIMAL_NAVY" to "CORPORATE_BLUE",
        "PHARMACY_EXPIRY" to "FRESH_GREEN",
        "DISCOUNT_PROMO" to "PROFESSIONAL_RED",
        "BOUTIQUE_QR" to "ROYAL_PURPLE",
        "THERMAL_COMPACT" to "MONOCHROME"
    )

    fun resolve(presetId: String): LabelPresetSpec {
        val mapped = legacyMap[presetId] ?: presetId
        return all.firstOrNull { it.id == mapped } ?: all.first()
    }

    /**
     * Merges a preset with user custom color overrides in a [LabelTemplate].
     * Solid barcode/QR backgrounds are ALWAYS preserved for reliable scanning.
     */
    fun resolveColors(template: LabelTemplate): ResolvedLabelColors {
        val preset = resolve(template.stylePreset)
        fun pick(custom: String, fallback: String): String =
            if (isValidHex(custom)) custom.trim().uppercase() else fallback

        val bg = pick(template.bgHex, preset.bgHex)
        val text = pick(template.textHex, preset.textHex)
        val secondary = pick(template.secondaryTextHex, preset.secondaryTextHex)
        val accent = pick(template.accentHex, preset.accentHex)
        val border = pick(template.borderHex, preset.borderHex)
        val barcodeBg = pick(template.barcodeBgHex, preset.barcodeBgHex)
        val qrBg = pick(template.qrBgHex, preset.qrBgHex)
        val headerBg = if (preset.hasHeaderBand && isValidHex(template.accentHex)) accent else preset.headerBgHex
        return ResolvedLabelColors(
            preset = preset,
            bgHex = bg,
            gradientEndHex = if (isValidHex(template.bgHex)) null else preset.gradientEndHex,
            textHex = text,
            secondaryTextHex = secondary,
            accentHex = accent,
            borderHex = border,
            headerBgHex = headerBg,
            headerTextHex = preset.headerTextHex,
            footerBgHex = preset.footerBgHex,
            footerTextHex = preset.footerTextHex,
            barcodeBgHex = barcodeBg,
            qrBgHex = qrBg
        )
    }

    fun isValidHex(raw: String): Boolean {
        val v = raw.trim()
        return v.matches(Regex("^#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$"))
    }
}

data class ResolvedLabelColors(
    val preset: LabelPresetSpec,
    val bgHex: String,
    val gradientEndHex: String?,
    val textHex: String,
    val secondaryTextHex: String,
    val accentHex: String,
    val borderHex: String,
    val headerBgHex: String,
    val headerTextHex: String,
    val footerBgHex: String,
    val footerTextHex: String,
    val barcodeBgHex: String,
    val qrBgHex: String
)
