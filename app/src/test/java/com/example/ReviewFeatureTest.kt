package com.example

import com.example.data.model.AppReview
import com.example.data.model.MAX_REVIEW_LENGTH
import com.example.data.model.ReviewStatus
import com.example.data.model.computeApprovedReviewStats
import com.example.data.model.validateReviewInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewFeatureTest {

    @Test
    fun validateReviewInput_acceptsFiveStarAndRatingOnly() {
        assertNull(validateReviewInput(5, "Excellent app!"))
        assertNull(validateReviewInput(4, ""))
        assertNull(validateReviewInput(1, "x".repeat(MAX_REVIEW_LENGTH)))
    }

    @Test
    fun validateReviewInput_rejectsInvalidRatingAndOversizedText() {
        assertNotNull(validateReviewInput(0, "Too low"))
        assertNotNull(validateReviewInput(6, "Too high"))
        assertNotNull(validateReviewInput(5, "x".repeat(MAX_REVIEW_LENGTH + 1)))
    }

    @Test
    fun computeApprovedReviewStats_excludesPendingAndHiddenFromAverageAndDistribution() {
        val reviews = listOf(
            AppReview(userId = "u1", rating = 5, status = "APPROVED"),
            AppReview(userId = "u2", rating = 3, status = "APPROVED"),
            AppReview(userId = "u3", rating = 1, status = "PENDING"),
            AppReview(userId = "u4", rating = 2, status = "HIDDEN"),
            AppReview(userId = "u5", rating = 4, status = "APPROVED")
        )

        val stats = computeApprovedReviewStats(reviews)
        assertEquals(5L, stats.totalReviews)
        assertEquals(3L, stats.approvedCount)
        assertEquals(1L, stats.pendingCount)
        assertEquals(1L, stats.hiddenCount)
        assertEquals(4.0, stats.averageApprovedRating, 0.0001)
        assertEquals(1L, stats.star5Count)
        assertEquals(1L, stats.star4Count)
        assertEquals(1L, stats.star3Count)
        assertEquals(0L, stats.star2Count)
        assertEquals(0L, stats.star1Count)
    }

    @Test
    fun reviewOwnershipAndHiddenState_areIndependentOfWorkspace() {
        val pending = AppReview(userId = "owner_uid", businessId = "biz_1", rating = 5, status = "PENDING")
        val afterSwitch = pending.copy(businessId = "biz_2", businessName = "Second Branch")
        assertEquals("owner_uid", afterSwitch.userId)
        assertFalse(afterSwitch.isHidden)

        val hidden = pending.copy(status = "HIDDEN")
        assertTrue(hidden.isHidden)
        assertEquals(ReviewStatus.HIDDEN, hidden.statusEnum)
        assertEquals(ReviewStatus.PENDING, ReviewStatus.fromRaw("UNKNOWN"))
    }
}
