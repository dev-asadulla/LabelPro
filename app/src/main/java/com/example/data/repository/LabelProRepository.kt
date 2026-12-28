package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.AdminAuthStatus
import com.example.data.model.BillingRecord
import com.example.data.model.Business
import com.example.data.model.BusinessMember
import com.example.data.model.InventoryTransaction
import com.example.data.model.LabelTemplate
import com.example.data.model.PlanTier
import com.example.data.model.Product
import com.example.data.model.StockTxType
import com.example.data.model.Subscription
import com.example.data.model.SubscriptionPlan
import com.example.data.model.SubscriptionStatus
import com.example.data.model.UsageCounter
import com.example.data.model.UserNotification
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LabelProRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    val ops: BusinessOperationsRepository by lazy {
        BusinessOperationsRepository(db, auth)
    }

    val publicPages: PublicPagesAndTemplatesRepository by lazy {
        PublicPagesAndTemplatesRepository(db, auth)
    }

    companion object {
        fun currentPeriodKey(): String =
            SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: error("User must be signed in with Google before accessing Firestore.")

    /**
     * Verifies all pillars enforced by Firestore Security Rules `isPlatformAdmin()`:
     *  1. Authenticated Firebase Auth user
     *  2. Verified email in the ID token (`email_verified == true`)
     *  3. Custom claim `superAdmin == true` in the ID token
     *  4. Active `platformAdmins/{uid}` record (`role: super_admin`, `status: active`)
     */
    suspend fun verifyPlatformAdminSession(forceRefresh: Boolean = false): AdminAuthStatus {
        val user = auth.currentUser
            ?: return AdminAuthStatus(detail = "Not signed in.")
        return try {
            var token = user.getIdToken(forceRefresh).await()
            if (!forceRefresh && (token.claims["email_verified"] != true || token.claims["superAdmin"] != true)) {
                token = try {
                    user.getIdToken(true).await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    token
                }
            }
            val tokenVerified = token.claims["email_verified"] == true
            val hasClaim = token.claims["superAdmin"] == true
            val email = user.email.orEmpty().trim().lowercase()

            val doc = db.collection("platformAdmins").document(user.uid).get().await()
            val status = doc.getString("status").orEmpty()
            val role = doc.getString("role").orEmpty()
            val recordUid = doc.getString("uid").orEmpty()
            val recordEmail = doc.getString("email").orEmpty().trim().lowercase()
            val isBootstrapOwner = doc.getBoolean("isBootstrapOwner") == true
            val uidMatches = recordUid.isBlank() || recordUid == user.uid
            val emailMatches = recordEmail.isBlank() || recordEmail == email
            val hasActiveRecord = doc.exists() &&
                uidMatches &&
                emailMatches &&
                status.equals("active", ignoreCase = true) &&
                role.equals("super_admin", ignoreCase = true)

            val authorized = tokenVerified && hasClaim && hasActiveRecord
            val detail = when {
                !tokenVerified ->
                    "Verify your Firebase account email before using Super Admin access."
                !hasClaim ->
                    "Missing required 'superAdmin: true' custom claim. Provision this account via Admin SDK (functions/scripts/bootstrap-super-admin.ts), then sign out and back in."
                !doc.exists() ->
                    "No platformAdmins record exists for this UID. Provision it via trusted Firebase Admin SDK tooling."
                !uidMatches || !emailMatches ->
                    "The platformAdmins record identity does not match this signed-in account."
                !hasActiveRecord ->
                    "Admin record is ${status.ifBlank { "inactive" }} (${role.ifBlank { "unknown role" }}). Both status 'active' and role 'super_admin' are required."
                else ->
                    "Verified Super Admin session (verified email, custom claim, and active platformAdmins record)."
            }
            AdminAuthStatus(
                isAuthorized = authorized,
                hasCustomClaim = hasClaim,
                isEmailVerified = tokenVerified,
                hasActiveRecord = hasActiveRecord,
                recordStatus = status,
                recordRole = role,
                isBootstrapOwner = isBootstrapOwner,
                detail = detail
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AdminAuthStatus(
                isEmailVerified = user.isEmailVerified,
                detail = "Could not verify admin session: ${e.message ?: "unknown error"}"
            )
        }
    }


    fun observeUserNotifications(uid: String): Flow<List<UserNotification>> =
        db.collection("users").document(uid)
            .collection("notifications")
            .snapshots()
            .map { snap ->
                snap.toObjects(UserNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    suspend fun markNotificationRead(uid: String, notificationId: String): Result<Unit> = try {
        val currentUid = requireUserId()
        check(currentUid == uid)
        db.collection("users").document(uid)
            .collection("notifications").document(notificationId)
            .update("read", true)
            .await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/$uid/notifications/$notificationId")
        Result.failure(e)
    }

    suspend fun ensureUserProfile(
        uid: String,
        email: String,
        displayName: String,
        photoUrl: String
    ): Result<UserProfile> = try {
        val ref = db.collection("users").document(uid)
        val snap = ref.get().await()
        if (snap.exists()) {
            val profile = snap.toObject(
                UserProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: UserProfile(id = uid, userId = uid, email = email, displayName = displayName)
            Result.success(profile)
        } else {
            val payload = mapOf(
                "userId" to uid,
                "email" to email.take(180),
                "displayName" to displayName.ifBlank { email.substringBefore("@").ifBlank { "Business User" } }.take(120),
                "photoUrl" to photoUrl.take(600),
                "preferredLanguage" to "en",
                "activeBusinessId" to "",
                "accountStatus" to "ACTIVE",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(
                UserProfile(
                    id = uid,
                    userId = uid,
                    email = email,
                    displayName = payload["displayName"] as String,
                    photoUrl = photoUrl
                )
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/$uid")
        Result.failure(e)
    }

    suspend fun updateUserActiveBusiness(uid: String, businessId: String): Result<Unit> = try {
        val currentUid = requireUserId()
        check(currentUid == uid)
        db.collection("users").document(uid).update(
            mapOf(
                "activeBusinessId" to businessId,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
        Result.failure(e)
    }

    suspend fun updateUserLanguage(uid: String, language: String): Result<Unit> = try {
        val currentUid = requireUserId()
        check(currentUid == uid)
        val safeLang = if (language == "bn") "bn" else "en"
        db.collection("users").document(uid).update(
            mapOf(
                "preferredLanguage" to safeLang,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
        Result.failure(e)
    }

    fun observeUserProfile(uid: String): Flow<UserProfile?> =
        db.collection("users").document(uid).snapshots().map { snap ->
            snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }

    fun observeMyBusinesses(uid: String): Flow<List<Business>> =
        db.collection("businesses")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(Business::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    fun observeProducts(businessId: String, uid: String): Flow<List<Product>> =
        db.collection("businesses").document(businessId)
            .collection("products")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(Product::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    fun observeTemplates(businessId: String, uid: String): Flow<List<LabelTemplate>> =
        db.collection("businesses").document(businessId)
            .collection("templates")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(LabelTemplate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    fun observeBillingRecords(businessId: String, uid: String): Flow<List<BillingRecord>> =
        db.collection("businesses").document(businessId)
            .collection("billingRecords")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(BillingRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    fun observeInventoryTransactions(businessId: String, uid: String): Flow<List<InventoryTransaction>> =
        db.collection("businesses").document(businessId)
            .collection("inventoryTransactions")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(InventoryTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    fun observeMembers(businessId: String, uid: String): Flow<List<BusinessMember>> =
        db.collection("businesses").document(businessId)
            .collection("members")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(BusinessMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    fun observeUsageCounter(businessId: String): Flow<UsageCounter?> =
        db.collection("businesses").document(businessId)
            .collection("usageCounters")
            .document(currentPeriodKey())
            .snapshots()
            .map { snap ->
                snap.toObject(UsageCounter::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    fun observeSubscription(businessId: String): Flow<Subscription?> =
        db.collection("subscriptions").document(businessId)
            .snapshots()
            .map { snap ->
                snap.toObject(Subscription::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    fun observePlans(): Flow<List<SubscriptionPlan>> =
        db.collection("subscriptionPlans")
            .snapshots()
            .map { snap ->
                snap.toObjects(SubscriptionPlan::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    suspend fun createBusinessWorkspace(business: Business): Result<String> {
        var docPath = "businesses"
        return try {
            val uid = requireUserId()
            val bizRef = db.collection("businesses").document()
            val bizId = bizRef.id
            docPath = bizRef.path
            val safeName = business.name.trim().take(120)
            require(safeName.length >= 2) { "Business name must be at least 2 characters." }
            val memberUids = listOf(uid)
            val payload = mapOf(
                "ownerId" to uid,
                "name" to safeName,
                "ownerName" to business.ownerName.trim().ifBlank { "Owner" }.take(120),
                "email" to business.email.trim().take(180),
                "phone" to business.phone.trim().take(40),
                "address" to business.address.trim().take(300),
                "country" to business.country.trim().ifBlank { "Bangladesh" }.take(80),
                "city" to business.city.trim().ifBlank { "Dhaka" }.take(80),
                "category" to business.category.trim().ifBlank { "Retail & Commerce" }.take(80),
                "website" to business.website.trim().take(240),
                "whatsapp" to business.whatsapp.trim().take(40),
                "facebookUrl" to business.facebookUrl.trim().take(240),
                "instagramUrl" to business.instagramUrl.trim().take(240),
                "youtubeUrl" to business.youtubeUrl.trim().take(240),
                "tiktokUrl" to business.tiktokUrl.trim().take(240),
                "mapsUrl" to business.mapsUrl.trim().take(400),
                "description" to business.description.trim().take(600),
                "taxId" to business.taxId.trim().take(80),
                "logoDataUrl" to business.logoDataUrl.take(180000),
                "currency" to business.currency.ifBlank { "BDT" },
                "language" to if (business.language == "bn") "bn" else "en",
                "defaultLabelWidthMm" to business.defaultLabelWidthMm.coerceIn(15L, 210L),
                "defaultLabelHeightMm" to business.defaultLabelHeightMm.coerceIn(10L, 297L),
                "defaultTemplate" to business.defaultTemplate.ifBlank { "CLASSIC_RETAIL" },
                "showBusinessInfoOnLabels" to business.showBusinessInfoOnLabels,
                "privateOwnerWorkspace" to business.privateOwnerWorkspace,
                "status" to "ACTIVE",
                "planId" to PlanTier.FREE.name,
                "memberUids" to memberUids,
                "memberRoles" to emptyMap<String, String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            bizRef.set(payload).await()

            // Create initial owner member doc
            db.collection("businesses").document(bizId).collection("members").document(uid).set(
                mapOf(
                    "businessId" to bizId,
                    "ownerId" to uid,
                    "memberUids" to memberUids,
                    "userId" to uid,
                    "email" to business.email.trim().take(180),
                    "displayName" to business.ownerName.trim().ifBlank { "Owner" }.take(120),
                    "role" to "OWNER",
                    "status" to "ACTIVE",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Create initial FREE TRIAL subscription
            val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            db.collection("subscriptions").document(bizId).set(
                mapOf(
                    "businessId" to bizId,
                    "ownerId" to uid,
                    "memberUids" to memberUids,
                    "planId" to PlanTier.FREE.name,
                    "status" to SubscriptionStatus.TRIAL.name,
                    "billingCycle" to "MONTHLY",
                    "paymentProvider" to "NONE",
                    "paymentReference" to "initial_trial",
                    "startDate" to todayStr,
                    "endDate" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Set active business on user profile
            updateUserActiveBusiness(uid, bizId)

            // Seed initial audit event
            logAuditEvent(bizId, "WORKSPACE_CREATED", "Created workspace $safeName")

            Result.success(bizId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateBusinessSettings(business: Business): Result<Unit> {
        val path = "businesses/${business.id}"
        return try {
            requireUserId()
            require(business.id.isNotBlank()) { "Business ID required" }
            val safeName = business.name.trim().take(120)
            require(safeName.length >= 2) { "Business name must be at least 2 characters." }
            db.collection("businesses").document(business.id).update(
                mapOf(
                    "name" to safeName,
                    "ownerName" to business.ownerName.trim().ifBlank { "Owner" }.take(120),
                    "email" to business.email.trim().take(180),
                    "phone" to business.phone.trim().take(40),
                    "address" to business.address.trim().take(300),
                    "country" to business.country.trim().take(80),
                    "city" to business.city.trim().take(80),
                    "category" to business.category.trim().take(80),
                    "website" to business.website.trim().take(240),
                    "whatsapp" to business.whatsapp.trim().take(40),
                    "facebookUrl" to business.facebookUrl.trim().take(240),
                    "instagramUrl" to business.instagramUrl.trim().take(240),
                    "youtubeUrl" to business.youtubeUrl.trim().take(240),
                    "tiktokUrl" to business.tiktokUrl.trim().take(240),
                    "messengerUrl" to business.messengerUrl.trim().take(240),
                    "mapsUrl" to business.mapsUrl.trim().take(400),
                    "tagline" to business.tagline.trim().take(160),
                    "description" to business.description.trim().take(600),
                    "taxId" to business.taxId.trim().take(80),
                    "logoDataUrl" to business.logoDataUrl.take(180000),
                    "currency" to business.currency,
                    "language" to if (business.language == "bn") "bn" else "en",
                    "defaultLabelWidthMm" to business.defaultLabelWidthMm.coerceIn(15L, 210L),
                    "defaultLabelHeightMm" to business.defaultLabelHeightMm.coerceIn(10L, 297L),
                    "defaultTemplate" to business.defaultTemplate,
                    "showBusinessInfoOnLabels" to business.showBusinessInfoOnLabels,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveProduct(business: Business, product: Product): Result<String> {
        val isCreate = product.id.isBlank()
        val col = db.collection("businesses").document(business.id).collection("products")
        val docRef = if (isCreate) col.document() else col.document(product.id)
        return try {
            requireUserId()
            require(product.name.isNotBlank()) { "Product name is required." }
            require(product.sku.isNotBlank()) { "SKU is required." }
            require(product.barcode.isNotBlank()) { "Barcode is required." }
            val common = mutableMapOf<String, Any>(
                "name" to product.name.trim().take(160),
                "sku" to product.sku.trim().take(64),
                "productCode" to product.productCode.trim().take(64),
                "category" to product.category.trim().ifBlank { "General" }.take(80),
                "brand" to product.brand.trim().take(80),
                "description" to product.description.trim().take(600),
                "imageDataUrl" to product.imageDataUrl.take(180000),
                "barcode" to product.barcode.trim().take(64),
                "barcodeFormat" to product.barcodeFormat,
                "isAutoBarcode" to product.isAutoBarcode,
                "qrPayload" to product.qrPayload.trim().take(500),
                "purchasePrice" to product.purchasePrice.coerceAtLeast(0.0),
                "sellingPrice" to product.sellingPrice.coerceAtLeast(0.0),
                "discountPercent" to product.discountPercent.coerceIn(0.0, 100.0),
                "stock" to product.stock.coerceAtLeast(0L),
                "lowStockThreshold" to product.lowStockThreshold.coerceAtLeast(0L),
                "unit" to product.unit.trim().ifBlank { "pcs" }.take(32),
                "batchNumber" to product.batchNumber.trim().take(64),
                "mfgDate" to product.mfgDate.trim().take(32),
                "expiryDate" to product.expiryDate.trim().take(32),
                "variants" to product.variants.map { it.trim().take(40) }.filter { it.isNotBlank() }.take(40),
                "publicProductEnabled" to product.publicProductEnabled,
                "publicProductId" to product.publicProductId.trim().take(40),
                "publishPrice" to product.publishPrice,
                "publishAvailability" to product.publishAvailability,
                "publishBatch" to product.publishBatch,
                "publishMfgDate" to product.publishMfgDate,
                "publishExpiryDate" to product.publishExpiryDate,
                "memberUids" to business.memberUids.ifEmpty { listOf(business.ownerId) },
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isCreate) {
                common["businessId"] = business.id
                common["ownerId"] = business.ownerId
                common["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(common).await()
            } else {
                docRef.update(common).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteProduct(businessId: String, productId: String): Result<Unit> {
        val path = "businesses/$businessId/products/$productId"
        return try {
            requireUserId()
            db.document(path).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun adjustStock(
        business: Business,
        product: Product,
        type: StockTxType,
        quantity: Long,
        note: String
    ): Result<Long> {
        val prodRef = db.collection("businesses").document(business.id)
            .collection("products").document(product.id)
        val txRef = db.collection("businesses").document(business.id)
            .collection("inventoryTransactions").document()
        return try {
            val uid = requireUserId()
            require(quantity >= 0L) { "Quantity must be non-negative." }
            val resultStock = db.runTransaction { tx ->
                val snap = tx.get(prodRef)
                if (!snap.exists()) error("Product not found in inventory.")
                val previous = snap.getLong("stock") ?: 0L
                val newStock = when (type) {
                    StockTxType.STOCK_IN, StockTxType.PURCHASE, StockTxType.SALE_RETURN -> previous + quantity
                    StockTxType.STOCK_OUT, StockTxType.SALE -> {
                        if (previous < quantity) error("Insufficient stock: available $previous ${product.unit}.")
                        previous - quantity
                    }
                    StockTxType.ADJUSTMENT -> quantity
                }
                val delta = newStock - previous
                tx.update(
                    prodRef,
                    mapOf(
                        "stock" to newStock,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    txRef,
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids.ifEmpty { listOf(business.ownerId) },
                        "productId" to product.id,
                        "productName" to product.name.take(160),
                        "type" to type.name,
                        "quantityDelta" to delta,
                        "previousStock" to previous,
                        "newStock" to newStock,
                        "note" to note.trim().take(240),
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                newStock
            }.await()
            Result.success(resultStock)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, prodRef.path)
            Result.failure(e)
        }
    }

    suspend fun saveLabelTemplate(business: Business, template: LabelTemplate): Result<String> {
        val col = db.collection("businesses").document(business.id).collection("templates")
        val ref = if (template.id.isBlank()) col.document() else col.document(template.id)
        return try {
            requireUserId()
            val payload = mutableMapOf<String, Any>(
                "businessId" to business.id,
                "ownerId" to business.ownerId,
                "memberUids" to business.memberUids.ifEmpty { listOf(business.ownerId) },
                "name" to template.name.trim().ifBlank { "Custom Label" }.take(100),
                "widthMm" to template.widthMm.coerceIn(15L, 210L),
                "heightMm" to template.heightMm.coerceIn(10L, 297L),
                "stylePreset" to template.stylePreset,
                "showLogo" to template.showLogo,
                "showBusinessName" to template.showBusinessName,
                "showSku" to template.showSku,
                "showPrice" to template.showPrice,
                "showDiscount" to template.showDiscount,
                "showBarcode" to template.showBarcode,
                "showQr" to template.showQr,
                "showBatch" to template.showBatch,
                "showMfgDate" to template.showMfgDate,
                "showExpiryDate" to template.showExpiryDate,
                "showFooterPhone" to template.showFooterPhone,
                "showFooterWebsite" to template.showFooterWebsite,
                "showFooterEmail" to template.showFooterEmail,
                "showFooterAddress" to template.showFooterAddress,
                "customText" to template.customText.trim().take(120),
                "footerAlign" to template.footerAlign.ifBlank { "CENTER" },
                "codeMode" to template.effectiveCodeMode().name,
                "barcodePosition" to template.barcodePosition.ifBlank { "BOTTOM" },
                "qrPosition" to template.qrPosition.ifBlank { "RIGHT" },
                "marginTopMm" to template.marginTopMm,
                "marginBottomMm" to template.marginBottomMm,
                "marginLeftMm" to template.marginLeftMm,
                "marginRightMm" to template.marginRightMm,
                "innerPaddingMm" to template.innerPaddingMm,
                "elementGapMm" to template.elementGapMm,
                "accentHex" to template.accentHex.take(16),
                "bgHex" to template.bgHex.take(16),
                "textHex" to template.textHex.take(16),
                "secondaryTextHex" to template.secondaryTextHex.take(16),
                "borderHex" to template.borderHex.take(16),
                "barcodeBgHex" to template.barcodeBgHex.take(16),
                "qrBgHex" to template.qrBgHex.take(16),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (template.id.isBlank()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                ref.set(payload).await()
            } else {
                payload.remove("businessId")
                payload.remove("ownerId")
                ref.update(payload).await()
            }
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun recordBillingBatch(
        business: Business,
        product: Product,
        quantity: Long,
        templateName: String,
        widthMm: Long,
        heightMm: Long,
        layoutMode: String,
        pdfFileName: String
    ): Result<Unit> {
        val ref = db.collection("businesses").document(business.id)
            .collection("billingRecords").document()
        return try {
            val uid = requireUserId()
            val safeQty = quantity.coerceIn(1L, 100000L)
            val total = product.discountedPrice * safeQty
            ref.set(
                mapOf(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids.ifEmpty { listOf(business.ownerId) },
                    "productId" to product.id.ifBlank { "custom" },
                    "productName" to product.name.take(160),
                    "historicalPrice" to product.sellingPrice,
                    "discountPercent" to product.discountPercent,
                    "quantity" to safeQty,
                    "totalAmount" to total,
                    "currency" to business.currency,
                    "templateName" to templateName.take(100),
                    "widthMm" to widthMm.coerceIn(15L, 210L),
                    "heightMm" to heightMm.coerceIn(10L, 297L),
                    "layoutMode" to layoutMode.take(32),
                    "pdfFileName" to pdfFileName.take(160),
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            incrementUsage(business, labelsDelta = safeQty, pdfDelta = 1L)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun recordBulkBillingBatch(
        business: Business,
        items: List<com.example.core.LabelPrintItem>,
        template: LabelTemplate,
        layoutMode: String,
        pdfFileName: String
    ): Result<Unit> {
        val ref = db.collection("businesses").document(business.id)
            .collection("billingRecords").document()
        return try {
            val uid = requireUserId()
            require(items.isNotEmpty()) { "Bulk batch cannot be empty." }
            val safeItems = items.take(100)
            val totalQty = safeItems.sumOf { it.quantity.toLong().coerceIn(1L, 10000L) }
            val totalAmount = safeItems.sumOf { it.product.discountedPrice * it.quantity.toLong().coerceIn(1L, 10000L) }
            val snapshotList = safeItems.map { item ->
                mapOf(
                    "productId" to item.product.id.ifBlank { "custom" },
                    "productName" to item.product.name.take(160),
                    "sku" to item.product.sku.take(64),
                    "barcode" to item.product.barcode.take(64),
                    "barcodeFormat" to item.product.barcodeFormat,
                    "historicalPrice" to item.product.sellingPrice,
                    "discountPercent" to item.product.discountPercent,
                    "quantity" to item.quantity.toLong().coerceIn(1L, 10000L)
                )
            }
            val title = "Bulk Batch (${safeItems.size} items)"
            ref.set(
                mapOf(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids.ifEmpty { listOf(business.ownerId) },
                    "batchType" to "BULK",
                    "itemCount" to safeItems.size.toLong(),
                    "items" to snapshotList,
                    "productId" to "bulk",
                    "productName" to title,
                    "historicalPrice" to (if (totalQty > 0L) totalAmount / totalQty else 0.0),
                    "discountPercent" to 0.0,
                    "quantity" to totalQty,
                    "totalAmount" to totalAmount,
                    "currency" to business.currency,
                    "templateName" to template.name.take(100),
                    "widthMm" to template.widthMm.coerceIn(15L, 210L),
                    "heightMm" to template.heightMm.coerceIn(10L, 297L),
                    "layoutMode" to layoutMode.take(32),
                    "pdfFileName" to pdfFileName.take(160),
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            incrementUsage(business, labelsDelta = totalQty, pdfDelta = 1L)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun incrementUsage(
        business: Business,
        labelsDelta: Long = 0L,
        pdfDelta: Long = 0L,
        barcodeDelta: Long = 0L,
        qrDelta: Long = 0L
    ): Result<Unit> {
        val period = currentPeriodKey()
        val ref = db.collection("businesses").document(business.id)
            .collection("usageCounters").document(period)
        return try {
            requireUserId()
            val snap = ref.get().await()
            if (snap.exists()) {
                val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
                if (labelsDelta > 0L) updates["labelsGenerated"] = FieldValue.increment(labelsDelta)
                if (pdfDelta > 0L) updates["pdfExports"] = FieldValue.increment(pdfDelta)
                if (barcodeDelta > 0L) updates["barcodesGenerated"] = FieldValue.increment(barcodeDelta)
                if (qrDelta > 0L) updates["qrGenerated"] = FieldValue.increment(qrDelta)
                ref.update(updates).await()
            } else {
                ref.set(
                    mapOf(
                        "businessId" to business.id,
                        "ownerId" to business.ownerId,
                        "memberUids" to business.memberUids.ifEmpty { listOf(business.ownerId) },
                        "periodKey" to period,
                        "labelsGenerated" to labelsDelta.coerceAtLeast(0L),
                        "pdfExports" to pdfDelta.coerceAtLeast(0L),
                        "barcodesGenerated" to barcodeDelta.coerceAtLeast(0L),
                        "qrGenerated" to qrDelta.coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun inviteStaffMember(
        business: Business,
        email: String,
        displayName: String,
        role: String
    ): Result<Unit> {
        val ref = db.collection("businesses").document(business.id).collection("members").document()
        return try {
            requireUserId()
            require(email.contains("@")) { "Enter a valid staff email address." }
            ref.set(
                mapOf(
                    "businessId" to business.id,
                    "ownerId" to business.ownerId,
                    "memberUids" to business.memberUids.ifEmpty { listOf(business.ownerId) },
                    "userId" to "",
                    "email" to email.trim().take(180),
                    "displayName" to displayName.trim().ifBlank { email.substringBefore("@") }.take(120),
                    "role" to role,
                    "status" to "INVITED",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAuditEvent(business.id, "STAFF_INVITED", "Invited $email as $role")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun updateMemberRoleOrStatus(
        business: Business,
        member: BusinessMember,
        role: String,
        status: String
    ): Result<Unit> {
        val memberRef = db.collection("businesses").document(business.id)
            .collection("members").document(member.id)
        val bizRef = db.collection("businesses").document(business.id)
        val safeRole = role.uppercase(Locale.US)
        val safeStatus = status.uppercase(Locale.US)
        val assignableRoleNames = setOf("MANAGER", "CASHIER", "INVENTORY_STAFF", "STAFF", "VIEWER")
        return try {
            requireUserId()
            require(member.id.isNotBlank()) { "Member ID is required." }
            require(member.role != "OWNER" && member.userId != business.ownerId) {
                "The workspace Owner role cannot be changed or revoked."
            }
            require(safeRole in assignableRoleNames) { "Invalid staff role: $safeRole." }
            require(safeStatus in setOf("ACTIVE", "INVITED", "REVOKED")) { "Invalid member status: $safeStatus." }

            val batch = db.batch()
            batch.update(
                memberRef,
                mapOf(
                    "role" to safeRole,
                    "status" to safeStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val targetUid = member.userId.trim()
            if (targetUid.isNotBlank() && targetUid != business.ownerId) {
                if (safeStatus == "ACTIVE") {
                    if (targetUid !in business.memberUids && business.memberUids.size >= 50) {
                        error("Workspace member limit (50) reached.")
                    }
                    batch.update(
                        bizRef,
                        FieldPath.of("memberUids"), FieldValue.arrayUnion(targetUid),
                        FieldPath.of("memberRoles", targetUid), safeRole,
                        FieldPath.of("updatedAt"), FieldValue.serverTimestamp()
                    )
                } else {
                    // REVOKED or INVITED: immediately strip access from parent business
                    batch.update(
                        bizRef,
                        FieldPath.of("memberUids"), FieldValue.arrayRemove(targetUid),
                        FieldPath.of("memberRoles", targetUid), FieldValue.delete(),
                        FieldPath.of("updatedAt"), FieldValue.serverTimestamp()
                    )
                }
            }
            batch.commit().await()
            val action = if (safeStatus == "REVOKED") "STAFF_REVOKED" else "STAFF_UPDATED"
            logAuditEvent(business.id, action, "Updated ${member.email} to $safeRole ($safeStatus)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, memberRef.path)
            Result.failure(e)
        }
    }

    suspend fun syncLegacyMemberRoles(
        business: Business,
        roster: List<BusinessMember>
    ): Result<Int> {
        val bizRef = db.collection("businesses").document(business.id)
        val assignableRoleNames = setOf("MANAGER", "CASHIER", "INVENTORY_STAFF", "STAFF", "VIEWER")
        return try {
            requireUserId()
            val nextRoles = business.memberRoles.toMutableMap()
            var synced = 0
            roster.forEach { member ->
                val uid = member.userId.trim()
                if (uid.isNotBlank() && uid != business.ownerId && uid in business.memberUids) {
                    if (member.status.equals("ACTIVE", ignoreCase = true) && member.role in assignableRoleNames) {
                        if (nextRoles[uid] != member.role) {
                            nextRoles[uid] = member.role
                            synced++
                        }
                    } else if (member.status.equals("REVOKED", ignoreCase = true) && nextRoles.remove(uid) != null) {
                        synced++
                    }
                }
            }
            if (synced > 0) {
                val cleanRoles = nextRoles.filterKeys { it != business.ownerId && it in business.memberUids }
                bizRef.update(
                    mapOf(
                        "memberRoles" to cleanRoles,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                logAuditEvent(business.id, "STAFF_ROLES_SYNCED", "Synced $synced legacy member role(s)")
            }
            Result.success(synced)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, bizRef.path)
            Result.failure(e)
        }
    }

    suspend fun logAuditEvent(businessId: String, action: String, summary: String) {
        try {
            val user = auth.currentUser ?: return
            db.collection("auditLogs").document().set(
                mapOf(
                    "actorUid" to user.uid,
                    "actorEmail" to (user.email ?: "").take(180),
                    "businessId" to businessId.take(128),
                    "action" to action.take(80),
                    "summary" to summary.take(300),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (_: Exception) {
            // Audit failure must not crash user workflow
        }
    }
}
