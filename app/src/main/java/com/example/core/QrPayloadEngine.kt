package com.example.core

import com.example.data.model.Business
import com.example.data.model.Product
import java.net.URLEncoder

enum class QrCodeCategory(val label: String) {
    COMBINED_PROFILE("Business Card"),
    WEBSITE("Website"),
    WHATSAPP("WhatsApp"),
    PHONE("Phone Call"),
    EMAIL("Email"),
    VCARD("vCard Contact"),
    FACEBOOK("Facebook"),
    INSTAGRAM("Instagram"),
    YOUTUBE("YouTube"),
    BUSINESS_PROFILE("Profile Info"),
    PRODUCT_INFO("Product Info"),
    CUSTOM_TEXT("Custom Text")
}

object QrPayloadEngine {

    const val PROFILE_SCHEME_PREFIX = "labelpro://biz/"
    const val DYNAMIC_SCHEME_PREFIX = "labelpro://qr/"

    /**
     * Sanitizes external URLs so only http:// and https:// links (or bare hostnames) are allowed,
     * rejecting dangerous or unexpected schemes (javascript:, vbscript:, data:, file:, intent:, etc.).
     */
    fun normalizeSafeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val lower = trimmed.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://")) {
            return trimmed
        }
        // Reject any explicit URI scheme other than http/https (e.g., javascript:, vbscript:, data:, file:, intent:)
        if (Regex("^[a-z][a-z0-9+.-]*:").containsMatchIn(lower)) {
            return ""
        }
        return "https://$trimmed"
    }

    fun cleanDigits(phone: String): String =
        phone.filter { it.isDigit() }

    fun buildPayload(
        category: QrCodeCategory,
        business: Business,
        product: Product? = null,
        customInput: String = "",
        whatsAppMessage: String = "",
        emailSubject: String = ""
    ): String = when (category) {
        QrCodeCategory.WEBSITE -> {
            normalizeSafeUrl(customInput.ifBlank { business.website })
        }
        QrCodeCategory.WHATSAPP -> {
            val number = cleanDigits(customInput.ifBlank { business.whatsapp.ifBlank { business.phone } })
            if (number.isBlank()) ""
            else {
                val base = "https://wa.me/$number"
                if (whatsAppMessage.isNotBlank()) {
                    "$base?text=${URLEncoder.encode(whatsAppMessage.trim(), "UTF-8")}"
                } else base
            }
        }
        QrCodeCategory.PHONE -> {
            val num = customInput.ifBlank { business.phone }.trim().filter { it.isDigit() || it == '+' }
            if (num.isBlank()) "" else "tel:$num"
        }
        QrCodeCategory.EMAIL -> {
            val mail = customInput.ifBlank { business.email }.trim()
            if (mail.isBlank()) ""
            else {
                if (emailSubject.isNotBlank()) {
                    "mailto:$mail?subject=${URLEncoder.encode(emailSubject.trim(), "UTF-8")}"
                } else "mailto:$mail"
            }
        }
        QrCodeCategory.VCARD -> buildVCard(business)
        QrCodeCategory.FACEBOOK -> normalizeSafeUrl(customInput.ifBlank { business.facebookUrl })
        QrCodeCategory.INSTAGRAM -> normalizeSafeUrl(customInput.ifBlank { business.instagramUrl })
        QrCodeCategory.YOUTUBE -> normalizeSafeUrl(customInput.ifBlank { business.youtubeUrl })
        QrCodeCategory.BUSINESS_PROFILE -> buildBusinessSummaryText(business)
        QrCodeCategory.PRODUCT_INFO -> buildProductInfoPayload(business, product, customInput)
        QrCodeCategory.CUSTOM_TEXT -> customInput.trim()
        QrCodeCategory.COMBINED_PROFILE -> buildCombinedProfilePayload(business)
    }

    fun buildVCard(business: Business): String = buildString {
        appendLine("BEGIN:VCARD")
        appendLine("VERSION:3.0")
        appendLine("FN:${business.name.trim()}")
        appendLine("ORG:${business.name.trim()}")
        if (business.ownerName.isNotBlank()) appendLine("TITLE:${business.ownerName.trim()}")
        if (business.phone.isNotBlank()) appendLine("TEL;TYPE=WORK,VOICE:${business.phone.trim()}")
        if (business.whatsapp.isNotBlank()) appendLine("TEL;TYPE=CELL:${business.whatsapp.trim()}")
        if (business.email.isNotBlank()) appendLine("EMAIL;TYPE=INTERNET:${business.email.trim()}")
        val addrParts = listOf(business.address, business.city, business.country).filter { it.isNotBlank() }
        if (addrParts.isNotEmpty()) appendLine("ADR;TYPE=WORK:;;${addrParts.joinToString(", ")};;;;")
        if (business.website.isNotBlank()) appendLine("URL:${normalizeSafeUrl(business.website)}")
        if (business.description.isNotBlank()) appendLine("NOTE:${business.description.trim().replace("\n", " ")}")
        append("END:VCARD")
    }

    fun buildBusinessSummaryText(business: Business): String = buildString {
        appendLine(business.name.trim())
        if (business.description.isNotBlank()) appendLine(business.description.trim())
        if (business.phone.isNotBlank()) appendLine("Phone: ${business.phone.trim()}")
        if (business.whatsapp.isNotBlank()) appendLine("WhatsApp: ${business.whatsapp.trim()}")
        if (business.email.isNotBlank()) appendLine("Email: ${business.email.trim()}")
        if (business.website.isNotBlank()) appendLine("Web: ${normalizeSafeUrl(business.website)}")
        if (business.address.isNotBlank()) appendLine("Address: ${business.address.trim()}")
        if (business.facebookUrl.isNotBlank()) appendLine("FB: ${normalizeSafeUrl(business.facebookUrl)}")
        if (business.instagramUrl.isNotBlank()) appendLine("IG: ${normalizeSafeUrl(business.instagramUrl)}")
        if (business.youtubeUrl.isNotBlank()) appendLine("YT: ${normalizeSafeUrl(business.youtubeUrl)}")
        if (business.tiktokUrl.isNotBlank()) appendLine("TikTok: ${normalizeSafeUrl(business.tiktokUrl)}")
        if (business.mapsUrl.isNotBlank()) append("Map: ${normalizeSafeUrl(business.mapsUrl)}")
    }.trim()

    /**
     * Generates a compact internal link for Combined Business Contact QR codes.
     * When scanned inside LabelPro Business, it opens the Business Profile landing screen.
     * If a business configures a public HTTPS website landing URL, it embeds that instead.
     */
    fun buildCombinedProfilePayload(business: Business): String {
        val publicWeb = normalizeSafeUrl(business.website)
        return if (publicWeb.isNotBlank() && business.id.isBlank()) {
            publicWeb
        } else {
            "$PROFILE_SCHEME_PREFIX${business.id}"
        }
    }

    fun buildDynamicQrPayload(businessId: String, qrId: String, customBaseUrl: String = ""): String {
        val safeBase = normalizeSafeUrl(customBaseUrl)
        return if (safeBase.isNotBlank()) {
            "${safeBase.trimEnd('/')}/q/$businessId/$qrId"
        } else {
            "$DYNAMIC_SCHEME_PREFIX$businessId/$qrId"
        }
    }

    fun buildProductInfoPayload(business: Business, product: Product?, fallback: String = ""): String {
        if (product == null) return fallback.trim()
        return buildString {
            append(product.name)
            append(" | SKU:").append(product.sku)
            append(" | ").append(CurrencyFormatter.format(product.discountedPrice, business.currency))
            if (product.barcode.isNotBlank()) append(" | Code:").append(product.barcode)
            if (business.name.isNotBlank()) append(" | ").append(business.name)
        }
    }

    fun parseInternalBusinessProfileId(scanned: String): String? {
        val trimmed = scanned.trim()
        return if (trimmed.startsWith(PROFILE_SCHEME_PREFIX)) {
            trimmed.removePrefix(PROFILE_SCHEME_PREFIX).takeIf { it.isNotBlank() }
        } else null
    }

    fun parseDynamicQrReference(scanned: String): Pair<String, String>? {
        val trimmed = scanned.trim()
        if (trimmed.startsWith(DYNAMIC_SCHEME_PREFIX)) {
            val parts = trimmed.removePrefix(DYNAMIC_SCHEME_PREFIX).split("/")
            if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                return parts[0] to parts[1]
            }
        }
        return null
    }
}
