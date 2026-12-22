package com.example.data.repository

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.AuditLog
import com.example.data.model.Business
import com.example.data.model.PlatformAdminInvite
import com.example.data.model.PlatformAdminRecord
import com.example.data.model.Subscription
import com.example.data.model.SubscriptionPlan
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import com.google.firebase.functions.functions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AdminOverviewPayload(
    val admins: List<PlatformAdminRecord>,
    val invites: List<PlatformAdminInvite>,
    val adminLogs: List<AuditLog>
)

data class InviteAdminResult(
    val inviteId: String,
    val email: String,
    val accountExists: Boolean,
    val emailVerified: Boolean,
    val resolvedUid: String
)

class AdminRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val functions: FirebaseFunctions = Firebase.functions(FUNCTIONS_REGION)
) {
    companion object {
        const val FUNCTIONS_REGION = "asia-southeast1"
    }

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

    fun observePlatformAdminInvites(): Flow<List<PlatformAdminInvite>> =
        db.collection("platformAdminInvites").snapshots().map { snap ->
            snap.toObjects(PlatformAdminInvite::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    // =====================================================================
    // Privileged Super Admin Operations (Cloud Functions / Admin SDK ONLY)
    // Zero direct client writes to `platformAdmins` or `platformAdminInvites`
    // =====================================================================

    suspend fun verifySuperAdminViaBackend(): Result<Boolean> = try {
        val result = functions.getHttpsCallable("verifySuperAdminStatus").call(emptyMap<String, Any>()).await()
        val data = result.data as? Map<*, *>
        Result.success(data?.get("authorized") == true)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(mapFunctionsError(e, "verifySuperAdminStatus"))
    }

    suspend fun fetchAdminOverviewViaBackend(): Result<AdminOverviewPayload> = try {
        val result = functions.getHttpsCallable("listSuperAdminOverview").call(emptyMap<String, Any>()).await()
        val root = result.data as? Map<*, *> ?: emptyMap<String, Any>()

        val adminsRaw = (root["admins"] as? List<*>) ?: emptyList<Any>()
        val admins = adminsRaw.mapNotNull { it as? Map<*, *> }.map { m ->
            PlatformAdminRecord(
                id = m["id"] as? String ?: "",
                uid = m["uid"] as? String ?: "",
                userId = m["userId"] as? String ?: "",
                email = m["email"] as? String ?: "",
                displayName = m["displayName"] as? String ?: "",
                role = m["role"] as? String ?: "super_admin",
                status = m["status"] as? String ?: "active",
                isBootstrapOwner = m["isBootstrapOwner"] == true,
                createdBy = m["createdBy"] as? String ?: "",
                revokedBy = m["revokedBy"] as? String ?: "",
                createdAt = (m["createdAtMs"] as? Number)?.toLong()?.let { Timestamp(it / 1000L, 0) },
                revokedAt = (m["revokedAtMs"] as? Number)?.toLong()?.let { Timestamp(it / 1000L, 0) },
                claimVerified = m["claimVerified"] as? Boolean,
                authDisabled = m["authDisabled"] as? Boolean,
                emailVerified = m["emailVerified"] as? Boolean
            )
        }

        val invitesRaw = (root["invites"] as? List<*>) ?: emptyList<Any>()
        val invites = invitesRaw.mapNotNull { it as? Map<*, *> }.map { m ->
            PlatformAdminInvite(
                id = m["id"] as? String ?: "",
                email = m["email"] as? String ?: "",
                note = m["note"] as? String ?: "",
                status = m["status"] as? String ?: "PENDING",
                accountExists = m["accountExists"] == true,
                emailVerified = m["emailVerified"] == true,
                resolvedUid = m["resolvedUid"] as? String ?: "",
                invitedByUid = m["invitedByUid"] as? String ?: "",
                invitedByEmail = m["invitedByEmail"] as? String ?: "",
                createdAt = (m["createdAtMs"] as? Number)?.toLong()?.let { Timestamp(it / 1000L, 0) },
                updatedAt = (m["updatedAtMs"] as? Number)?.toLong()?.let { Timestamp(it / 1000L, 0) }
            )
        }

        val logsRaw = (root["adminLogs"] as? List<*>) ?: emptyList<Any>()
        val logs = logsRaw.mapNotNull { it as? Map<*, *> }.map { m ->
            AuditLog(
                id = m["id"] as? String ?: "",
                actorUid = m["actorUid"] as? String ?: "",
                actorEmail = m["actorEmail"] as? String ?: "",
                action = m["action"] as? String ?: "",
                summary = m["summary"] as? String ?: "",
                createdAt = (m["createdAtMs"] as? Number)?.toLong()?.let { Timestamp(it / 1000L, 0) }
            )
        }

        Result.success(AdminOverviewPayload(admins = admins, invites = invites, adminLogs = logs))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(mapFunctionsError(e, "listSuperAdminOverview"))
    }

    suspend fun invitePlatformAdmin(email: String, note: String): Result<InviteAdminResult> = try {
        val normalized = email.trim().lowercase()
        require(normalized.contains("@") && normalized.contains(".")) { "Enter a valid email address." }
        val result = functions.getHttpsCallable("inviteSuperAdmin").call(
            mapOf(
                "email" to normalized,
                "note" to note.trim().take(200)
            )
        ).await()
        val data = result.data as? Map<*, *> ?: emptyMap<String, Any>()
        Result.success(
            InviteAdminResult(
                inviteId = data["inviteId"] as? String ?: "",
                email = data["email"] as? String ?: normalized,
                accountExists = data["accountExists"] == true,
                emailVerified = data["emailVerified"] == true,
                resolvedUid = data["resolvedUid"] as? String ?: ""
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(mapFunctionsError(e, "inviteSuperAdmin"))
    }

    suspend fun grantPlatformAdmin(email: String, confirmed: Boolean): Result<String> = try {
        val normalized = email.trim().lowercase()
        require(normalized.contains("@") && normalized.contains(".")) { "Enter a valid email address." }
        require(confirmed) { "Explicit confirmation is required." }
        val result = functions.getHttpsCallable("grantSuperAdminAccess").call(
            mapOf(
                "email" to normalized,
                "confirmed" to true
            )
        ).await()
        val data = result.data as? Map<*, *>
        val uid = data?.get("uid") as? String ?: ""
        Result.success(uid)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(mapFunctionsError(e, "grantSuperAdminAccess"))
    }

    suspend fun revokePlatformAdmin(userId: String, confirmed: Boolean): Result<Unit> = try {
        require(userId.isNotBlank()) { "Target administrator UID is required." }
        require(confirmed) { "Explicit confirmation is required." }
        functions.getHttpsCallable("revokeSuperAdminAccess").call(
            mapOf(
                "uid" to userId,
                "confirmed" to true
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(mapFunctionsError(e, "revokeSuperAdminAccess"))
    }

    suspend fun cancelAdminInvite(inviteId: String): Result<Unit> = try {
        require(inviteId.isNotBlank()) { "Invitation ID is required." }
        functions.getHttpsCallable("cancelSuperAdminInvite").call(
            mapOf("inviteId" to inviteId)
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(mapFunctionsError(e, "cancelSuperAdminInvite"))
    }

    private fun mapFunctionsError(error: Exception, fnName: String): IllegalStateException {
        if (error is FirebaseFunctionsException) {
            return when (error.code) {
                FirebaseFunctionsException.Code.NOT_FOUND ->
                    IllegalStateException("Cloud Function '$fnName' is not deployed yet. Deploy the functions/ directory first.")
                FirebaseFunctionsException.Code.UNAVAILABLE ->
                    IllegalStateException("Admin backend is currently unreachable. Verify Cloud Functions deployment and network.")
                else ->
                    IllegalStateException(error.message ?: "Admin backend call '$fnName' failed (${error.code}).")
            }
        }
        return IllegalStateException(error.message ?: "Admin backend call '$fnName' failed.")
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
