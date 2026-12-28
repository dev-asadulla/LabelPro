package com.example.data.repository

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.AuditLog
import com.example.data.model.Business
import com.example.data.model.PlatformAdminRecord
import com.example.data.model.Subscription
import com.example.data.model.SubscriptionPlan
import com.example.data.model.UserProfile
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AdminRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    fun observeAllBusinesses(): Flow<List<Business>> =
        db.collection("businesses").snapshots().map { snap ->
            snap.toObjects(Business::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }

    fun observeAllSubscriptions(): Flow<List<Subscription>> =
        db.collection("subscriptions").snapshots().map { snap ->
            snap.toObjects(Subscription::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }

    fun observeAllUsers(): Flow<List<UserProfile>> =
        db.collection("users").snapshots().map { snap ->
            snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }

    fun observeAuditLogs(): Flow<List<AuditLog>> =
        db.collection("auditLogs").snapshots().map { snap ->
            snap.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }

    fun observePlatformAdmins(): Flow<List<PlatformAdminRecord>> =
        db.collection("platformAdmins").snapshots().map { snap ->
            snap.toObjects(PlatformAdminRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }

    suspend fun setBusinessStatus(businessId: String, status: String): Result<Unit> = try {
        val ref = db.collection("businesses").document(businessId)
        ref.update(
            mapOf(
                "status" to status,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        recordAdminAudit(businessId, "BUSINESS_$status", "Set business status to $status")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "businesses/$businessId")
        Result.failure(e)
    }

    suspend fun assignPlanToBusiness(
        business: Business,
        planCode: String,
        status: String,
        billingCycle: String,
        referenceNote: String
    ): Result<Unit> = try {
        val bizRef = db.collection("businesses").document(business.id)
        val subRef = db.collection("subscriptions").document(business.id)
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val batch = db.batch()
        batch.update(
            bizRef,
            mapOf(
                "planId" to planCode,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(
            subRef,
            mapOf(
                "businessId" to business.id,
                "ownerId" to business.ownerId,
                "memberUids" to business.memberUids.ifEmpty { listOf(business.ownerId) },
                "planId" to planCode,
                "status" to status,
                "billingCycle" to billingCycle,
                "paymentProvider" to "ADMIN_ASSIGNED",
                "paymentReference" to referenceNote.ifBlank { "manual_admin_assignment" }.take(120),
                "startDate" to today,
                "endDate" to "",
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.commit().await()
        recordAdminAudit(business.id, "PLAN_ASSIGNED", "Assigned $planCode ($status) to ${business.name}")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "subscriptions/${business.id}")
        Result.failure(e)
    }

    suspend fun upsertPlan(plan: SubscriptionPlan): Result<Unit> = try {
        require(auth.currentUser != null) { "Sign in as a verified Super Admin to manage subscription plans." }
        val planCode = plan.planCode.trim().uppercase(Locale.US)
        require(planCode in setOf("FREE", "PRO", "BUSINESS", "ENTERPRISE")) {
            "Invalid plan code: $planCode"
        }
        val safeCurrency = plan.currency.trim().uppercase(Locale.US).ifBlank { "BDT" }.take(8)
        val ref = db.collection("subscriptionPlans").document(planCode)
        ref.set(
            mapOf(
                "planCode" to planCode,
                "name" to plan.name.trim().ifBlank { planCode }.take(60),
                "monthlyPrice" to plan.monthlyPrice.coerceAtLeast(0.0),
                "yearlyPrice" to plan.yearlyPrice.coerceAtLeast(0.0),
                "currency" to safeCurrency,
                "productLimit" to plan.productLimit.coerceAtLeast(1L),
                "staffLimit" to plan.staffLimit.coerceAtLeast(1L),
                "monthlyPdfLimit" to plan.monthlyPdfLimit.coerceAtLeast(1L),
                "barcodeLimit" to plan.barcodeLimit.coerceAtLeast(1L),
                "qrLimit" to plan.qrLimit.coerceAtLeast(1L),
                "trialDays" to plan.trialDays.coerceIn(0L, 365L),
                "visible" to plan.visible,
                "features" to plan.features.take(20),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        recordAdminAudit("", "PLAN_UPDATED", "Updated plan $planCode ($safeCurrency ${plan.monthlyPrice}/mo)")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "subscriptionPlans/${plan.planCode}")
        Result.failure(e)
    }

    suspend fun setUserAccountStatus(userId: String, status: String): Result<Unit> = try {
        db.collection("users").document(userId).update(
            mapOf(
                "accountStatus" to status,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        recordAdminAudit("", "USER_$status", "Set user $userId status to $status")
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/$userId")
        Result.failure(e)
    }

    // Security policy: firestore.rules intentionally denies ALL client-side create, update,
    // and delete operations on `platformAdmins` (and client SDKs cannot mint/revoke the
    // required `superAdmin: true` Auth custom claim or revoke refresh tokens).
    // Grants and revocations MUST run through trusted Firebase Admin SDK tooling
    // (e.g., `functions/scripts/bootstrap-super-admin.ts` on Spark Free, or optional
    // Cloud Functions in `functions/src/index.ts` on Blaze).

    suspend fun grantPlatformAdmin(uid: String, email: String, displayName: String): Result<Unit> = try {
        val actor = auth.currentUser ?: error("Sign in as an active Super Admin first.")
        val targetUid = uid.trim()
        val targetEmail = email.trim().lowercase()
        require(targetUid.isNotBlank()) { "Firebase UID is required. Ask the user to sign in and share their UID." }
        require(targetEmail.contains("@") && targetEmail.contains(".")) { "A verified email address is required." }
        require(targetUid != actor.uid) { "Use trusted Admin SDK tooling to manage your own administrator claims." }
        Result.failure(
            UnsupportedOperationException(
                "Super Admin grant is blocked from Android clients by Firestore Security Rules. " +
                    "Assigning the required 'superAdmin' custom claim and creating platformAdmins/$targetUid " +
                    "must be performed using trusted Firebase Admin SDK tooling " +
                    "(functions/scripts/bootstrap-super-admin.ts on Spark Free, or optional Cloud Functions on Blaze)."
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(IllegalStateException(e.message ?: "Super Admin grant requires trusted Admin SDK tooling."))
    }

    suspend fun revokePlatformAdmin(uid: String, confirmed: Boolean): Result<Unit> = try {
        val actor = auth.currentUser ?: error("Sign in as an active Super Admin first.")
        require(confirmed) { "Explicit confirmation is required." }
        val targetUid = uid.trim()
        require(targetUid.isNotBlank() && targetUid != actor.uid) { "A different administrator UID is required." }
        Result.failure(
            UnsupportedOperationException(
                "Super Admin revocation is blocked from Android clients by Firestore Security Rules. " +
                    "Marking platformAdmins/$targetUid as revoked, removing the 'superAdmin' custom claim, " +
                    "and revoking refresh tokens must be performed using trusted Firebase Admin SDK tooling " +
                    "(optional Cloud Functions in functions/src/index.ts on Blaze, or a trusted Admin SDK script)."
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(IllegalStateException(e.message ?: "Super Admin revocation requires trusted Admin SDK tooling."))
    }

    private suspend fun recordAdminAudit(bizId: String, action: String, summary: String) {
        try {
            val user = auth.currentUser ?: return
            db.collection("auditLogs").document().set(
                mapOf(
                    "actorUid" to user.uid,
                    "actorEmail" to (user.email ?: "").take(180),
                    "businessId" to bizId,
                    "action" to action.take(80),
                    "summary" to summary.take(300),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (_: Exception) {
        }
    }
}
