package com.example.data.repository

import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.AppReview
import com.example.data.model.AppReviewStats
import com.example.data.model.MAX_REVIEW_LENGTH
import com.example.data.model.REVIEWS_PAGE_SIZE
import com.example.data.model.ReviewPageResult
import com.example.data.model.ReviewStatus
import com.example.data.model.validateReviewInput
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.AggregateField
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Dedicated repository for the In-App Rate & Review System.
 *
 * Security invariants:
 * - Deterministic doc ID `appReviews/{userId}` guarantees at most one review per authenticated user.
 * - Authenticated UID strictly determines ownership (`auth.currentUser.uid`).
 * - Switching business workspaces never changes review ownership.
 * - Ordinary users can never set or alter `status` (forced to `PENDING` on create, omitted on update).
 * - Hidden reviews cannot be edited or deleted by the user (prevents bypassing moderation).
 * - `appReviewStats/summary` is strictly read-only for Super Admins; clients never write stats.
 */
class ReviewRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val reviewsCol get() = db.collection("appReviews")
    private val statsSummaryDoc get() = db.collection("appReviewStats").document("summary")

    private fun requireUserId(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: error("You must be signed in to submit or manage a review.")

    fun observeMyReview(userId: String): Flow<AppReview?> {
        if (userId.isBlank()) return kotlinx.coroutines.flow.flowOf(null)
        return reviewsCol.document(userId).snapshots().map { snap ->
            if (!snap.exists()) null else snap.toAppReview()
        }
    }

    suspend fun submitOrUpdateMyReview(
        rating: Int,
        reviewText: String,
        businessId: String,
        businessName: String,
        appVersion: String,
        existing: AppReview?
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanedText = reviewText.trim()
            val validationError = validateReviewInput(rating, cleanedText)
            if (validationError != null) {
                return Result.failure(IllegalArgumentException(validationError))
            }

            if (existing != null && existing.isHidden) {
                return Result.failure(
                    IllegalStateException("This review has been hidden by an administrator and cannot be modified.")
                )
            }

            val displayName = auth.currentUser?.displayName?.trim().orEmpty()
                .ifBlank { auth.currentUser?.email?.substringBefore("@").orEmpty() }
                .ifBlank { "LabelPro User" }
                .take(120)

            val docRef = reviewsCol.document(uid)
            val snap = docRef.get().await()
            val safeBusinessId = businessId.trim().take(128)
            val safeBusinessName = businessName.trim().take(120)
            val safeVersion = appVersion.trim().ifBlank { "1.0" }.take(40)

            if (!snap.exists()) {
                val payload = hashMapOf<String, Any>(
                    "userId" to uid,
                    "userName" to displayName,
                    "rating" to rating,
                    "reviewText" to cleanedText.take(MAX_REVIEW_LENGTH),
                    "businessId" to safeBusinessId,
                    "businessName" to safeBusinessName,
                    "appVersion" to safeVersion,
                    "status" to ReviewStatus.PENDING.raw,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val serverStatus = ReviewStatus.fromRaw(snap.getString("status"))
                if (serverStatus == ReviewStatus.HIDDEN) {
                    return Result.failure(
                        IllegalStateException("This review has been hidden by an administrator and cannot be modified.")
                    )
                }
                // Preserve userId, createdAt, and moderation status (strictly excluded from update payload).
                val updates = hashMapOf<String, Any>(
                    "userName" to displayName,
                    "rating" to rating,
                    "reviewText" to cleanedText.take(MAX_REVIEW_LENGTH),
                    "businessId" to safeBusinessId,
                    "businessName" to safeBusinessName,
                    "appVersion" to safeVersion,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val op = if (existing == null) OperationType.CREATE else OperationType.UPDATE
            val uid = auth.currentUser?.uid.orEmpty()
            handleFirestoreError(e, op, "appReviews/$uid")
            Result.failure(e)
        }
    }

    suspend fun deleteMyReview(): Result<Unit> {
        return try {
            val uid = requireUserId()
            val docRef = reviewsCol.document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                return Result.success(Unit)
            }
            if (ReviewStatus.fromRaw(snap.getString("status")) == ReviewStatus.HIDDEN) {
                return Result.failure(
                    IllegalStateException("This review has been hidden by an administrator and cannot be deleted.")
                )
            }
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val uid = auth.currentUser?.uid.orEmpty()
            handleFirestoreError(e, OperationType.DELETE, "appReviews/$uid")
            Result.failure(e)
        }
    }

    // ---- Super Admin Operations ----

    suspend fun loadReviewsPage(
        statusFilter: String = "ALL",
        pageSize: Int = REVIEWS_PAGE_SIZE,
        cursor: Any? = null
    ): Result<ReviewPageResult> {
        return try {
            val safeSize = pageSize.coerceIn(1, 50)
            var query: Query = reviewsCol
            val normalizedFilter = statusFilter.trim().uppercase()
            if (normalizedFilter in setOf("PENDING", "APPROVED", "HIDDEN")) {
                query = query.whereEqualTo("status", normalizedFilter)
            }
            query = query.orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit((safeSize + 1).toLong())

            if (cursor is DocumentSnapshot) {
                query = query.startAfter(cursor)
            }

            val snap = query.get().await()
            val docs = snap.documents
            val hasMore = docs.size > safeSize
            val pageDocs = if (hasMore) docs.take(safeSize) else docs
            val items = pageDocs.map { it.toAppReview() }
            val nextCursor = pageDocs.lastOrNull()
            Result.success(ReviewPageResult(items = items, hasMore = hasMore, cursor = nextCursor))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "appReviews")
            Result.failure(e)
        }
    }

    /**
     * Reads server-maintained `appReviewStats/summary` when Cloud Functions are deployed (Blaze).
     * Falls back to Super Admin server-side Firestore count()/average() aggregations (Spark Free)
     * without downloading the full `appReviews` collection or allowing any client writes.
     */
    suspend fun fetchAdminReviewStats(): Result<AppReviewStats> {
        return try {
            val summarySnap = try {
                statsSummaryDoc.get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }

            if (summarySnap != null && summarySnap.exists()) {
                val stats = AppReviewStats(
                    totalReviews = summarySnap.getLong("totalReviews") ?: 0L,
                    approvedCount = summarySnap.getLong("approvedCount") ?: 0L,
                    pendingCount = summarySnap.getLong("pendingCount") ?: 0L,
                    hiddenCount = summarySnap.getLong("hiddenCount") ?: 0L,
                    averageApprovedRating = summarySnap.getDouble("averageApprovedRating") ?: 0.0,
                    star5Count = summarySnap.getLong("star5Count") ?: 0L,
                    star4Count = summarySnap.getLong("star4Count") ?: 0L,
                    star3Count = summarySnap.getLong("star3Count") ?: 0L,
                    star2Count = summarySnap.getLong("star2Count") ?: 0L,
                    star1Count = summarySnap.getLong("star1Count") ?: 0L,
                    source = "server_trigger",
                    updatedAt = summarySnap.getTimestamp("updatedAt")
                )
                return Result.success(stats)
            }

            fetchStatsViaServerAggregation()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "appReviewStats/summary")
            Result.failure(e)
        }
    }

    private suspend fun fetchStatsViaServerAggregation(): Result<AppReviewStats> = coroutineScope {
        val totalDeferred = async {
            reviewsCol.count().get(AggregateSource.SERVER).await().count
        }
        val approvedAggDeferred = async {
            reviewsCol.whereEqualTo("status", ReviewStatus.APPROVED.raw)
                .aggregate(
                    AggregateField.count(),
                    AggregateField.average("rating")
                )
                .get(AggregateSource.SERVER)
                .await()
        }
        val pendingDeferred = async {
            reviewsCol.whereEqualTo("status", ReviewStatus.PENDING.raw)
                .count().get(AggregateSource.SERVER).await().count
        }
        val hiddenDeferred = async {
            reviewsCol.whereEqualTo("status", ReviewStatus.HIDDEN.raw)
                .count().get(AggregateSource.SERVER).await().count
        }
        val starDeferreds = (1..5).associateWith { star ->
            async {
                reviewsCol
                    .whereEqualTo("status", ReviewStatus.APPROVED.raw)
                    .whereEqualTo("rating", star)
                    .count()
                    .get(AggregateSource.SERVER)
                    .await()
                    .count
            }
        }

        val approvedAgg = approvedAggDeferred.await()
        val approvedCount = approvedAgg.count
        val avgRating = if (approvedCount > 0L) {
            approvedAgg.getDouble(AggregateField.average("rating")) ?: 0.0
        } else {
            0.0
        }

        Result.success(
            AppReviewStats(
                totalReviews = totalDeferred.await(),
                approvedCount = approvedCount,
                pendingCount = pendingDeferred.await(),
                hiddenCount = hiddenDeferred.await(),
                averageApprovedRating = avgRating,
                star5Count = starDeferreds.getValue(5).await(),
                star4Count = starDeferreds.getValue(4).await(),
                star3Count = starDeferreds.getValue(3).await(),
                star2Count = starDeferreds.getValue(2).await(),
                star1Count = starDeferreds.getValue(1).await(),
                source = "firestore_aggregation"
            )
        )
    }

    suspend fun moderateReview(targetUserId: String, newStatus: ReviewStatus): Result<Unit> {
        return try {
            requireUserId()
            val cleanTarget = targetUserId.trim()
            require(cleanTarget.isNotBlank()) { "Target user ID is required." }

            reviewsCol.document(cleanTarget).update(
                mapOf(
                    "status" to newStatus.raw,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            recordModerationAudit(
                action = "REVIEW_${newStatus.raw}",
                summary = "Set review status for user $cleanTarget to ${newStatus.raw}"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "appReviews/$targetUserId")
            Result.failure(e)
        }
    }

    suspend fun adminDeleteReview(targetUserId: String): Result<Unit> {
        return try {
            requireUserId()
            val cleanTarget = targetUserId.trim()
            require(cleanTarget.isNotBlank()) { "Target user ID is required." }

            reviewsCol.document(cleanTarget).delete().await()
            recordModerationAudit(
                action = "REVIEW_DELETED",
                summary = "Deleted review authored by user $cleanTarget"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "appReviews/$targetUserId")
            Result.failure(e)
        }
    }

    private suspend fun recordModerationAudit(action: String, summary: String) {
        try {
            val actor = auth.currentUser ?: return
            db.collection("auditLogs").document().set(
                mapOf(
                    "actorUid" to actor.uid,
                    "actorEmail" to (actor.email ?: "").take(180),
                    "businessId" to "",
                    "action" to action.take(80),
                    "summary" to summary.take(300),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (_: Exception) {
            // Audit log write failure should not roll back a completed moderation action.
        }
    }

    private fun DocumentSnapshot.toAppReview(): AppReview = AppReview(
        userId = getString("userId").orEmpty().ifBlank { id },
        userName = getString("userName").orEmpty(),
        rating = (getLong("rating") ?: 0L).toInt(),
        reviewText = getString("reviewText").orEmpty(),
        businessId = getString("businessId").orEmpty(),
        businessName = getString("businessName").orEmpty(),
        appVersion = getString("appVersion").orEmpty(),
        status = getString("status").orEmpty().ifBlank { ReviewStatus.PENDING.raw },
        createdAt = getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE),
        updatedAt = getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
    )
}
