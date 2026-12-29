package com.example.data.repository

import com.example.core.OperationType
import com.example.core.QrPayloadEngine
import com.example.core.handleFirestoreError
import com.example.data.model.Business
import com.example.data.model.InvoiceTemplate
import com.example.data.model.Product
import com.example.data.model.PublicPageConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Manages reusable invoice templates (businesses/{id}/invoiceTemplates) and
 * Spark-free public QR landing page projections (publicBusinesses / publicProducts).
 *
 * Security design:
 * - Only explicitly allowlisted public fields are written to publicBusinesses / publicProducts.
 * - Hidden fields are written as empty strings / 0.0 so disabled data never leaves private storage.
 * - purchasePrice, exact stock quantity, lowStockThreshold, memberUids, memberRoles,
 *   and internal billing records are NEVER written to any public collection.
 */
class PublicPagesAndTemplatesRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: error("User must be signed in before accessing Firestore.")

    private fun bizRef(businessId: String) =
        db.collection("businesses").document(businessId)

// -------------------- Invoice Templates --------------------

fun observeInvoiceTemplates(
    businessId: String,
    uid: String
): Flow<List<InvoiceTemplate>> =
    bizRef(businessId)
        .collection("invoiceTemplates")
        .whereArrayContains("memberUids", uid)
        .snapshots()
        .map { snap ->
            snap.toObjects(
                InvoiceTemplate::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).sortedWith(
                compareByDescending<InvoiceTemplate> { it.isDefault }
                    .thenBy { it.name.lowercase() }
            )
        }

private fun invoiceTemplatePayload(
    business: Business,
    template: InvoiceTemplate,
    isCreate: Boolean,
    currentUid: String
): MutableMap<String, Any> {

    val safeHex = QrPayloadEngine::sanitizeHexColor

    // Ensure owner and current user are included in the member list.
    val safeMemberUids = (
        business.memberUids +
            business.ownerId +
            currentUid
        )
        .filter { it.isNotBlank() }
        .distinct()
        .take(50)

    require(business.id.isNotBlank()) {
        "Business ID is missing."
    }

    require(business.ownerId.isNotBlank()) {
        "Business owner ID is missing."
    }

    require(currentUid.isNotBlank()) {
        "Current user ID is missing."
    }

    require(safeMemberUids.contains(business.ownerId)) {
        "Business owner must be included in member list."
    }

    require(safeMemberUids.contains(currentUid)) {
        "Current user must be included in member list."
    }

    val map = mutableMapOf<String, Any>(
        "businessId" to business.id,
        "ownerId" to business.ownerId,
        "memberUids" to safeMemberUids,

        "name" to template.name.trim()
            .ifBlank { "Custom Invoice" }
            .take(80),

        "isDefault" to template.isDefault,
        "layoutPreset" to template.layoutPreset,
        "paperSize" to template.paperSize,

        // Colors
        "primaryColorHex" to safeHex(template.primaryColorHex, "#0EA5E9"),
        "secondaryColorHex" to safeHex(template.secondaryColorHex, "#0F172A"),
        "headerBgHex" to safeHex(template.headerBgHex, "#FFFFFF"),
        "tableHeaderBgHex" to safeHex(template.tableHeaderBgHex, "#0EA5E9"),
        "tableRowBgHex" to safeHex(template.tableRowBgHex, "#F8FAFC"),
        "textColorHex" to safeHex(template.textColorHex, "#0F172A"),
        "totalHighlightHex" to safeHex(template.totalHighlightHex, "#0EA5E9"),
        "borderColorHex" to safeHex(template.borderColorHex, "#CBD5E1"),
        "footerBgHex" to safeHex(template.footerBgHex, "#FFFFFF"),

        // Fonts
        "titleFont" to template.titleFont,
        "businessNameFont" to template.businessNameFont,
        "bodyFont" to template.bodyFont,
        "tableFont" to template.tableFont,
        "totalFont" to template.totalFont,

        // Font sizes
        "titleFontSizeSp" to template.titleFontSizeSp.coerceIn(8f, 36f),
        "businessNameFontSizeSp" to template.businessNameFontSizeSp.coerceIn(8f, 32f),
        "bodyFontSizeSp" to template.bodyFontSizeSp.coerceIn(6f, 18f),
        "tableFontSizeSp" to template.tableFontSizeSp.coerceIn(6f, 16f),
        "totalFontSizeSp" to template.totalFontSizeSp.coerceIn(8f, 24f),

        // Font styles
        "titleBold" to template.titleBold,
        "businessNameBold" to template.businessNameBold,
        "bodyBold" to template.bodyBold,
        "tableHeaderBold" to template.tableHeaderBold,
        "totalBold" to template.totalBold,

        // Layout
        "logoPlacement" to template.logoPlacement,
        "logoSizePt" to template.logoSizePt.coerceIn(18f, 96f),
        "headerAlignment" to template.headerAlignment,
        "invoiceNumberPlacement" to template.invoiceNumberPlacement,
        "tableStyle" to template.tableStyle,

        // Business information visibility
        "showLogo" to template.showLogo,
        "showBusinessName" to template.showBusinessName,
        "showTagline" to template.showTagline,
        "showAddress" to template.showAddress,
        "showPhone" to template.showPhone,
        "showWhatsapp" to template.showWhatsapp,
        "showEmail" to template.showEmail,
        "showWebsite" to template.showWebsite,
        "showFacebook" to template.showFacebook,
        "showInstagram" to template.showInstagram,
        "showYoutube" to template.showYoutube,
        "showTiktok" to template.showTiktok,
        "showMaps" to template.showMaps,
        "showTaxId" to template.showTaxId,

        // Invoice content
        "invoiceTitleText" to template.invoiceTitleText.trim()
            .ifBlank { "INVOICE" }
            .take(40),

        "showCustomerSection" to template.showCustomerSection,
        "showPaymentInfo" to template.showPaymentInfo,
        "showItemSku" to template.showItemSku,
        "showItemDiscount" to template.showItemDiscount,
        "showNotes" to template.showNotes,
        "showFooter" to template.showFooter,

        // Footer
        "termsAndConditions" to template.termsAndConditions.trim().take(800),
        "thankYouMessage" to template.thankYouMessage.trim().take(200),
        "footerCustomText" to template.footerCustomText.trim().take(240),
        "footerAlignment" to template.footerAlignment,

        // QR
        "includeDynamicBusinessQr" to template.includeDynamicBusinessQr,
        "qrCaption" to template.qrCaption.trim().take(80),
        "qrSizePt" to template.qrSizePt.coerceIn(36f, 100f),

        "updatedAt" to FieldValue.serverTimestamp()
    )

    if (isCreate) {
        map["createdAt"] = FieldValue.serverTimestamp()
    }

    return map
}

suspend fun saveInvoiceTemplate(
    business: Business,
    template: InvoiceTemplate,
    existingTemplates: List<InvoiceTemplate> = emptyList()
): Result<String> {

    val col = bizRef(business.id).collection("invoiceTemplates")
    val isCreate = template.id.isBlank()

    val ref = if (isCreate) {
        col.document()
    } else {
        col.document(template.id)
    }

    return try {
        val currentUid = requireUserId()

        require(business.id.isNotBlank()) {
            "Business ID is missing."
        }

        require(business.ownerId.isNotBlank()) {
            "Business owner ID is missing."
        }

        val payload = invoiceTemplatePayload(
            business = business,
            template = template,
            isCreate = isCreate,
            currentUid = currentUid
        )

        val batch = db.batch()

        // Remove default status from other templates first.
        if (template.isDefault) {
            existingTemplates
                .filter { it.id.isNotBlank() && it.id != ref.id && it.isDefault }
                .forEach { other ->
                    batch.update(
                        col.document(other.id),
                        mapOf(
                            "isDefault" to false,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
        }

        if (isCreate) {
            batch.set(ref, payload)
        } else {
            // Preserve immutable business ownership fields.
            payload.remove("businessId")
            payload.remove("ownerId")
            payload.remove("memberUids")

            batch.update(ref, payload)
        }

        batch.commit().await()

        Result.success(ref.id)

    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(
            e,
            if (isCreate) OperationType.CREATE else OperationType.UPDATE,
            ref.path
        )
        Result.failure(e)
    }
}

suspend fun setDefaultInvoiceTemplate(
    business: Business,
    templateId: String,
    existingTemplates: List<InvoiceTemplate>
): Result<Unit> {

    val col = bizRef(business.id).collection("invoiceTemplates")

    return try {
        requireUserId()

        require(templateId.isNotBlank()) {
            "Template ID is missing."
        }

        require(existingTemplates.any { it.id == templateId }) {
            "Selected invoice template was not found."
        }

        val batch = db.batch()

        existingTemplates
            .filter { it.id.isNotBlank() }
            .forEach { template ->
                val shouldBeDefault = template.id == templateId

                if (template.isDefault != shouldBeDefault) {
                    batch.update(
                        col.document(template.id),
                        mapOf(
                            "isDefault" to shouldBeDefault,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }

        batch.commit().await()

        Result.success(Unit)

    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(
            e,
            OperationType.UPDATE,
            "${col.path}/$templateId"
        )
        Result.failure(e)
    }
}

suspend fun deleteInvoiceTemplate(
    businessId: String,
    templateId: String
): Result<Unit> {

    val path = "businesses/$businessId/invoiceTemplates/$templateId"

    return try {
        requireUserId()

        require(businessId.isNotBlank()) {
            "Business ID is missing."
        }

        require(templateId.isNotBlank()) {
            "Template ID is missing."
        }

        db.document(path).delete().await()

        Result.success(Unit)

    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(
            e,
            OperationType.DELETE,
            path
        )
        Result.failure(e)
    }
}


    // -------------------- Public Business Profile Projection --------------------

    private fun configToMap(cfg: PublicPageConfig): Map<String, Any> = mapOf(
        "whatsappDefaultMessage" to cfg.whatsappDefaultMessage.trim().take(300),
        "primaryHex" to QrPayloadEngine.sanitizeHexColor(cfg.primaryHex, "#0EA5E9"),
        "secondaryHex" to QrPayloadEngine.sanitizeHexColor(cfg.secondaryHex, "#0F172A"),
        "accentHex" to QrPayloadEngine.sanitizeHexColor(cfg.accentHex, "#10B981"),
        "showLogo" to cfg.showLogo,
        "showTagline" to cfg.showTagline,
        "showDescription" to cfg.showDescription,
        "showAddress" to cfg.showAddress,
        "showPhone" to cfg.showPhone,
        "showWhatsapp" to cfg.showWhatsapp,
        "showEmail" to cfg.showEmail,
        "showWebsite" to cfg.showWebsite,
        "showFacebook" to cfg.showFacebook,
        "showInstagram" to cfg.showInstagram,
        "showYoutube" to cfg.showYoutube,
        "showTiktok" to cfg.showTiktok,
        "showMessenger" to cfg.showMessenger,
        "showMaps" to cfg.showMaps,
        "showProductPriceDefault" to cfg.showProductPriceDefault,
        "showProductAvailabilityDefault" to cfg.showProductAvailabilityDefault,
        "showProductBatchDefault" to cfg.showProductBatchDefault,
        "showProductMfgDefault" to cfg.showProductMfgDefault,
        "showProductExpiryDefault" to cfg.showProductExpiryDefault
    )

    private fun sanitizeHttpOrEmpty(raw: String, maxLen: Int = 400): String {
        val safe = QrPayloadEngine.normalizeSafeUrl(raw)
        return if (safe.startsWith("https://") || safe.startsWith("http://")) safe.take(maxLen) else ""
    }

    private fun buildPublicBusinessProjection(business: Business, publicId: String): Map<String, Any> {
        val cfg = business.publicPageConfig
        val enabled = business.publicProfileEnabled
        return mapOf(
            "publicBusinessId" to publicId,
            "businessId" to business.id,
            "ownerId" to business.ownerId,
            "enabled" to enabled,
            "name" to business.name.trim().take(120),
            "tagline" to if (cfg.showTagline && enabled) business.tagline.trim().take(160) else "",
            "description" to if (cfg.showDescription && enabled) business.description.trim().take(600) else "",
            "logoDataUrl" to if (cfg.showLogo && enabled) business.logoDataUrl.take(180000) else "",
            "address" to if (cfg.showAddress && enabled) business.address.trim().take(300) else "",
            "city" to if (cfg.showAddress && enabled) business.city.trim().take(80) else "",
            "country" to if (cfg.showAddress && enabled) business.country.trim().take(80) else "",
            "phone" to if (cfg.showPhone && enabled) business.phone.trim().take(40) else "",
            "whatsapp" to if (cfg.showWhatsapp && enabled) business.whatsapp.trim().take(40) else "",
            "whatsappDefaultMessage" to if (cfg.showWhatsapp && enabled) cfg.whatsappDefaultMessage.trim().take(300) else "",
            "email" to if (cfg.showEmail && enabled) business.email.trim().take(180) else "",
            "website" to if (cfg.showWebsite && enabled) sanitizeHttpOrEmpty(business.website) else "",
            "facebookUrl" to if (cfg.showFacebook && enabled) sanitizeHttpOrEmpty(business.facebookUrl) else "",
            "instagramUrl" to if (cfg.showInstagram && enabled) sanitizeHttpOrEmpty(business.instagramUrl) else "",
            "youtubeUrl" to if (cfg.showYoutube && enabled) sanitizeHttpOrEmpty(business.youtubeUrl) else "",
            "tiktokUrl" to if (cfg.showTiktok && enabled) sanitizeHttpOrEmpty(business.tiktokUrl) else "",
            "messengerUrl" to if (cfg.showMessenger && enabled) sanitizeHttpOrEmpty(business.messengerUrl) else "",
            "mapsUrl" to if (cfg.showMaps && enabled) sanitizeHttpOrEmpty(business.mapsUrl) else "",
            "primaryHex" to QrPayloadEngine.sanitizeHexColor(cfg.primaryHex, "#0EA5E9"),
            "secondaryHex" to QrPayloadEngine.sanitizeHexColor(cfg.secondaryHex, "#0F172A"),
            "accentHex" to QrPayloadEngine.sanitizeHexColor(cfg.accentHex, "#10B981"),
            "showLogo" to cfg.showLogo,
            "showTagline" to cfg.showTagline,
            "showDescription" to cfg.showDescription,
            "showAddress" to cfg.showAddress,
            "showPhone" to cfg.showPhone,
            "showWhatsapp" to cfg.showWhatsapp,
            "showEmail" to cfg.showEmail,
            "showWebsite" to cfg.showWebsite,
            "showFacebook" to cfg.showFacebook,
            "showInstagram" to cfg.showInstagram,
            "showYoutube" to cfg.showYoutube,
            "showTiktok" to cfg.showTiktok,
            "showMessenger" to cfg.showMessenger,
            "showMaps" to cfg.showMaps,
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    /**
     * Atomically saves Owner public-page settings on businesses/{id} AND updates the
     * strictly allowlisted publicBusinesses/{publicBusinessId} projection.
     */
    suspend fun savePublicBusinessSettings(
        business: Business,
        regeneratePublicId: Boolean = false
    ): Result<String> {
        return try {
            requireUserId()
            require(business.id.isNotBlank()) { "Business ID required." }
            val oldPublicId = business.publicBusinessId.trim()
            val newPublicId = if (regeneratePublicId || oldPublicId.length < 16) {
                QrPayloadEngine.generatePublicId()
            } else oldPublicId

            val safeDomain = QrPayloadEngine.normalizeBaseDomain(business.publicBaseDomain)
            val updatedBiz = business.copy(
                publicBusinessId = newPublicId,
                publicBaseDomain = safeDomain
            )

            val batch = db.batch()
            batch.update(
                bizRef(business.id),
                mapOf(
                    "tagline" to updatedBiz.tagline.trim().take(160),
                    "description" to updatedBiz.description.trim().take(600),
                    "logoDataUrl" to updatedBiz.logoDataUrl.take(180000),
                    "phone" to updatedBiz.phone.trim().take(40),
                    "whatsapp" to updatedBiz.whatsapp.trim().take(40),
                    "email" to updatedBiz.email.trim().take(180),
                    "address" to updatedBiz.address.trim().take(300),
                    "website" to sanitizeHttpOrEmpty(updatedBiz.website, maxLen = 240),
                    "facebookUrl" to sanitizeHttpOrEmpty(updatedBiz.facebookUrl, maxLen = 240),
                    "instagramUrl" to sanitizeHttpOrEmpty(updatedBiz.instagramUrl, maxLen = 240),
                    "youtubeUrl" to sanitizeHttpOrEmpty(updatedBiz.youtubeUrl, maxLen = 240),
                    "tiktokUrl" to sanitizeHttpOrEmpty(updatedBiz.tiktokUrl, maxLen = 240),
                    "messengerUrl" to sanitizeHttpOrEmpty(updatedBiz.messengerUrl, maxLen = 400),
                    "mapsUrl" to sanitizeHttpOrEmpty(updatedBiz.mapsUrl, maxLen = 400),
                    "publicProfileEnabled" to updatedBiz.publicProfileEnabled,
                    "publicBusinessId" to newPublicId,
                    "publicBaseDomain" to safeDomain,
                    "publicProductsEnabled" to updatedBiz.publicProductsEnabled,
                    "publicPageConfig" to configToMap(updatedBiz.publicPageConfig),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            // Disable old public ID on regeneration so old QR links show unavailable immediately.
            if (regeneratePublicId && oldPublicId.isNotBlank() && oldPublicId != newPublicId) {
                batch.delete(db.collection("publicBusinesses").document(oldPublicId))
            }
            if (updatedBiz.publicProfileEnabled || oldPublicId.isNotBlank()) {
                batch.set(
                    db.collection("publicBusinesses").document(newPublicId),
                    buildPublicBusinessProjection(updatedBiz, newPublicId)
                )
            }

            batch.commit().await()
            Result.success(newPublicId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "businesses/${business.id}")
            Result.failure(e)
        }
    }

    // -------------------- Public Product QR Projection --------------------

    private fun buildPublicProductProjection(
        business: Business,
        product: Product,
        publicProductId: String,
        enabled: Boolean
    ): Map<String, Any> {
        val cfg = business.publicPageConfig
        val showPrice = product.publishPrice && enabled
        val showAvail = product.publishAvailability && enabled
        val showBatch = product.publishBatch && enabled
        val showMfg = product.publishMfgDate && enabled
        val showExp = product.publishExpiryDate && enabled
        val safeBizPubId = if (business.publicProfileEnabled) business.publicBusinessId else ""
        return mapOf(
            "productPublicId" to publicProductId,
            "businessPublicId" to safeBizPubId,
            "businessId" to business.id,
            "ownerId" to business.ownerId,
            "enabled" to enabled,
            "businessName" to business.name.trim().take(120),
            "businessLogoDataUrl" to if (cfg.showLogo) business.logoDataUrl.take(180000) else "",
            "businessPrimaryHex" to QrPayloadEngine.sanitizeHexColor(cfg.primaryHex, "#0EA5E9"),
            "businessAccentHex" to QrPayloadEngine.sanitizeHexColor(cfg.accentHex, "#10B981"),
            "businessPhone" to if (cfg.showPhone) business.phone.trim().take(40) else "",
            "businessWhatsapp" to if (cfg.showWhatsapp) business.whatsapp.trim().take(40) else "",
            "businessWebsite" to if (cfg.showWebsite) sanitizeHttpOrEmpty(business.website) else "",
            "businessFacebookUrl" to if (cfg.showFacebook) sanitizeHttpOrEmpty(business.facebookUrl) else "",
            "whatsappOrderEnabled" to (cfg.showWhatsapp && business.whatsapp.isNotBlank()),
            "name" to product.name.trim().take(160),
            "description" to product.description.trim().take(600),
            "imageDataUrl" to product.imageDataUrl.take(180000),
            "sku" to product.sku.trim().take(64),
            "barcode" to product.barcode.trim().take(64),
            "category" to product.category.trim().ifBlank { "General" }.take(80),
            "brand" to product.brand.trim().take(80),
            "variants" to product.variants.map { it.trim().take(40) }.filter { it.isNotBlank() }.take(40),
            "unit" to product.unit.trim().ifBlank { "pcs" }.take(32),
            "currency" to business.currency.ifBlank { "BDT" },
            // Price omitted (0.0) when disabled; NEVER includes purchasePrice or numeric stock
            "sellingPrice" to if (showPrice) product.sellingPrice.coerceAtLeast(0.0) else 0.0,
            "discountPercent" to if (showPrice) product.discountPercent.coerceIn(0.0, 100.0) else 0.0,
            "inStock" to (product.stock > 0L),
            "batchNumber" to if (showBatch) product.batchNumber.trim().take(64) else "",
            "mfgDate" to if (showMfg) product.mfgDate.trim().take(32) else "",
            "expiryDate" to if (showExp) product.expiryDate.trim().take(32) else "",
            "showPrice" to product.publishPrice,
            "showAvailability" to product.publishAvailability,
            "showBatch" to product.publishBatch,
            "showMfgDate" to product.publishMfgDate,
            "showExpiryDate" to product.publishExpiryDate,
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }

    suspend fun syncPublicProduct(
        business: Business,
        product: Product,
        regeneratePublicId: Boolean = false
    ): Result<String> {
        return try {
            requireUserId()
            require(business.id.isNotBlank() && product.id.isNotBlank()) { "Business and Product ID required." }
            val oldPublicId = product.publicProductId.trim()
            val needsId = product.publicProductEnabled || oldPublicId.isNotBlank()
            if (!needsId) return Result.success("")

            val newPublicId = if (regeneratePublicId || oldPublicId.length < 16) {
                QrPayloadEngine.generatePublicId()
            } else oldPublicId
            val effectivelyEnabled = business.publicProductsEnabled && product.publicProductEnabled

            val batch = db.batch()
            if (newPublicId != oldPublicId || regeneratePublicId) {
                batch.update(
                    bizRef(business.id).collection("products").document(product.id),
                    mapOf("publicProductId" to newPublicId, "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            if (regeneratePublicId && oldPublicId.isNotBlank() && oldPublicId != newPublicId) {
                batch.delete(db.collection("publicProducts").document(oldPublicId))
            }
            batch.set(
                db.collection("publicProducts").document(newPublicId),
                buildPublicProductProjection(business, product, newPublicId, effectivelyEnabled)
            )
            batch.commit().await()
            Result.success(newPublicId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "publicProducts/${product.publicProductId}")
            Result.failure(e)
        }
    }

    suspend fun removePublicProduct(publicProductId: String): Result<Unit> {
        val id = publicProductId.trim()
        if (id.length < 16) return Result.success(Unit)
        return try {
            requireUserId()
            db.collection("publicProducts").document(id).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "publicProducts/$id")
            Result.failure(e)
        }
    }

    suspend fun bulkSyncPublicProducts(business: Business, products: List<Product>): Result<Int> {
        return try {
            requireUserId()
            val candidates = products.filter { it.publicProductEnabled || it.publicProductId.length >= 16 }
            if (candidates.isEmpty()) return Result.success(0)
            var synced = 0
            // Chunk to stay comfortably within Firestore's 500-op batch limit
            candidates.chunked(200).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { prod ->
                    val pubId = if (prod.publicProductId.length >= 16) prod.publicProductId else QrPayloadEngine.generatePublicId()
                    if (pubId != prod.publicProductId) {
                        batch.update(
                            bizRef(business.id).collection("products").document(prod.id),
                            mapOf("publicProductId" to pubId, "updatedAt" to FieldValue.serverTimestamp())
                        )
                    }
                    val enabled = business.publicProductsEnabled && prod.publicProductEnabled
                    batch.set(
                        db.collection("publicProducts").document(pubId),
                        buildPublicProductProjection(business, prod, pubId, enabled)
                    )
                    synced++
                }
                batch.commit().await()
            }
            Result.success(synced)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "publicProducts")
            Result.failure(e)
        }
    }
}
