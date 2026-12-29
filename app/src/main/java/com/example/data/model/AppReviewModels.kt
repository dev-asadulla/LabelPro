package com.example.data.model

import com.google.firebase.Timestamp

const val MAX_REVIEW_LENGTH = 1000
const val MIN_RATING = 1
const val MAX_RATING = 5
const val REVIEWS_PAGE_SIZE = 20

enum class ReviewStatus(val raw: String, val displayLabel: String) {
    PENDING("PENDING", "Pending Review"),
    APPROVED("APPROVED", "Approved"),
    HIDDEN("HIDDEN", "Hidden");

    companion object {
        fun fromRaw(raw: String?): ReviewStatus =
            entries.firstOrNull { it.raw.equals(raw?.trim(), ignoreCase = true) } ?: PENDING
    }
}

data class AppReview(
    val userId: String = "",
    val userName: String = "",
    val rating: Int = 0,
    val reviewText: String = "",
    val businessId: String = "",
    val businessName: String = "",
    val appVersion: String = "",
    val status: String = ReviewStatus.PENDING.raw,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    val statusEnum: ReviewStatus
        get() = ReviewStatus.fromRaw(status)

    val isHidden: Boolean
        get() = statusEnum == ReviewStatus.HIDDEN
}

data class AppReviewStats(
    val totalReviews: Long = 0L,
    val approvedCount: Long = 0L,
    val pendingCount: Long = 0L,
    val hiddenCount: Long = 0L,
    val averageApprovedRating: Double = 0.0,
    val star5Count: Long = 0L,
    val star4Count: Long = 0L,
    val star3Count: Long = 0L,
    val star2Count: Long = 0L,
    val star1Count: Long = 0L,
    val source: String = "aggregation",
    val updatedAt: Timestamp? = null
) {
    fun countForStar(star: Int): Long = when (star) {
        5 -> star5Count
        4 -> star4Count
        3 -> star3Count
        2 -> star2Count
        1 -> star1Count
        else -> 0L
    }
}

data class ReviewPageResult(
    val items: List<AppReview>,
    val hasMore: Boolean,
    val cursor: Any?
)

/**
 * Pure validation helper for user-authored review submissions.
 * Enforces integer ratings 1..5 and bounded review text.
 */
fun validateReviewInput(rating: Int, reviewText: String): String? = when {
    rating !in MIN_RATING..MAX_RATING -> "Please select a star rating between 1 and 5."
    reviewText.length > MAX_REVIEW_LENGTH -> "Review text must be $MAX_REVIEW_LENGTH characters or fewer."
    else -> null
}

/**
 * Pure aggregation helper mirroring the server-side Cloud Functions logic.
 * Computes average rating and star distribution strictly from APPROVED reviews.
 */
fun computeApprovedReviewStats(reviews: List<AppReview>, source: String = "computed"): AppReviewStats {
    var total = 0L
    var approved = 0L
    var pending = 0L
    var hidden = 0L
    var ratingSum = 0L
    var s1 = 0L
    var s2 = 0L
    var s3 = 0L
    var s4 = 0L
    var s5 = 0L

    for (r in reviews) {
        total++
        when (r.statusEnum) {
            ReviewStatus.APPROVED -> {
                approved++
                if (r.rating in MIN_RATING..MAX_RATING) {
                    ratingSum += r.rating
                    when (r.rating) {
                        1 -> s1++
                        2 -> s2++
                        3 -> s3++
                        4 -> s4++
                        5 -> s5++
                    }
                }
            }
            ReviewStatus.PENDING -> pending++
            ReviewStatus.HIDDEN -> hidden++
        }
    }

    val avg = if (approved > 0L) ratingSum.toDouble() / approved.toDouble() else 0.0
    return AppReviewStats(
        totalReviews = total,
        approvedCount = approved,
        pendingCount = pending,
        hiddenCount = hidden,
        averageApprovedRating = avg,
        star5Count = s5,
        star4Count = s4,
        star3Count = s3,
        star2Count = s2,
        star1Count = s1,
        source = source
    )
}
