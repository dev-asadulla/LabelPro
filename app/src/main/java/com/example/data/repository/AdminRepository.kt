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
        val ref = db.collection("subscriptionPlans").document(plan.planCode)
        ref.set(
            mapOf(
                "planCode" to plan.planCode,
                "name" to plan.name.trim().take(60),
                "monthlyPrice" to plan.monthlyPrice.coerceAtLeast(0.0),
                "yearlyPrice" to plan.yearlyPrice.coerceAtLeast(0.0),
                "currency" to plan.currency.ifBlank { "BDT" },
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
        recordAdminAudit("", "PLAN_UPDATED", "Updated plan ${plan.planCode} (${plan.currency} ${plan.monthlyPrice}/mo)")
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

    // Spark-compatible administrator approval is performed by direct Firestore writes.
    // Firestore Security Rules restrict these writes to the verified permanent owner.

    suspend fun grantPlatformAdmin(uid: String, email: String, displayName: String): Result<Unit> = try {
        val actor = auth.currentUser ?: error("Sign in as the Platform Owner first.")
        val ownerToken = actor.getIdToken(true).await()
        require(ownerToken.claims["email_verified"] == true && actor.email.equals("ag.developer.co@gmail.com", ignoreCase = true)) {
            "Only the verified permanent Platform Owner can approve Super Admin access."
        }
        val targetUid = uid.trim()
        val targetEmail = email.trim().lowercase()
        require(targetUid.isNotBlank()) { "Firebase UID is required. Ask the user to sign in and share their UID." }
        require(targetEmail.contains("@") && targetEmail.contains(".")) { "A verified email address is required." }
        require(targetUid != actor.uid) { "The Platform Owner already has permanent access." }

        val userRef = db.collection("users").document(targetUid)
        val userSnap = userRef.get().await()
        require(userSnap.exists()) { "No LabelPro user profile exists for this UID. Ask the person to sign in first." }
        val storedEmail = userSnap.getString("email").orEmpty().trim().lowercase()
        require(storedEmail == targetEmail) { "The email does not match the LabelPro account for this UID." }

        val adminRef = db.collection("platformAdmins").document(targetUid)
        val existing = adminRef.get().await()
        if (existing.exists()) {
            require(existing.getString("uid") == targetUid &&
                existing.getString("email").orEmpty().equals(targetEmail, ignoreCase = true)) {
                "An older admin record exists without matching UID/email fields. The Platform Owner must migrate that record before re-approval."
            }
            require(existing.getBoolean("isBootstrapOwner") != true) {
                "A permanent owner record cannot be reassigned."
            }
        }
        val payload = mapOf(
            "uid" to targetUid,
            "userId" to targetUid,
            "email" to targetEmail,
            "displayName" to (displayName.ifBlank { userSnap.getString("displayName").orEmpty() }).take(120),
            "role" to "super_admin",
            "status" to "active",
            "isBootstrapOwner" to false,
            "createdBy" to actor.uid,
            "assignedBy" to actor.uid,
            "emailVerified" to true,
            "updatedAt" to FieldValue.serverTimestamp(),
            "assignedAt" to FieldValue.serverTimestamp()
        )
        if (existing.exists()) {
            adminRef.update(payload - "createdBy").await()
        } else {
            adminRef.set(payload + ("createdAt" to FieldValue.serverTimestamp())).await()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(IllegalStateException(e.message ?: "Could not approve Super Admin UID."))
    }

    suspend fun revokePlatformAdmin(uid: String, confirmed: Boolean): Result<Unit> = try {
        val actor = auth.currentUser ?: error("Sign in as the Platform Owner first.")
        val ownerToken = actor.getIdToken(true).await()
        require(ownerToken.claims["email_verified"] == true && actor.email.equals("ag.developer.co@gmail.com", ignoreCase = true)) {
            "Only the verified permanent Platform Owner can revoke Super Admin access."
        }
        require(confirmed) { "Explicit confirmation is required." }
        val targetUid = uid.trim()
        require(targetUid.isNotBlank() && targetUid != actor.uid) { "A different administrator UID is required." }
        val ref = db.collection("platformAdmins").document(targetUid)
        val snap = ref.get().await()
        require(snap.exists()) { "Admin record not found." }
        require(snap.getBoolean("isBootstrapOwner") != true) { "The permanent owner cannot be revoked." }
        ref.update(mapOf(
            "status" to "revoked",
            "revokedBy" to actor.uid,
            "revokedAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(IllegalStateException(e.message ?: "Could not revoke Super Admin access."))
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
