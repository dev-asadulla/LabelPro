package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AppReview
import com.example.data.model.AppReviewStats
import com.example.data.model.ReviewStatus
import com.example.ui.components.MetricKpiCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.Amber600
import com.example.ui.theme.Crimson600
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Sky500
import java.util.Locale

data class PendingReviewAction(
    val review: AppReview,
    val type: ReviewActionType
)

enum class ReviewActionType {
    APPROVE,
    HIDE,
    RESTORE,
    DELETE
}

fun LazyListScope.superAdminReviewsTabContent(
    reviews: List<AppReview>,
    stats: AppReviewStats?,
    statusFilter: String,
    isLoading: Boolean,
    hasMore: Boolean,
    errorMessage: String?,
    actionBusy: Boolean,
    onFilterChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onRequestAction: (PendingReviewAction) -> Unit
) {
    item(key = "reviews_header_row") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "User Reviews & Ratings",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                val sourceLabel = when (stats?.source) {
                    "server_trigger" -> "Stats source: Cloud Functions trigger"
                    "firestore_aggregation" -> "Stats source: Server aggregation (Spark Free)"
                    else -> "Averages count APPROVED reviews only"
                }
                Text(
                    text = sourceLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onRefresh,
                enabled = !isLoading,
                modifier = Modifier.testTag("admin_reviews_refresh_button")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh reviews")
            }
        }
    }

    item(key = "reviews_kpi_cards") {
        val avgText = if ((stats?.approvedCount ?: 0L) > 0L) {
            String.format(Locale.US, "%.2f ★", stats?.averageApprovedRating ?: 0.0)
        } else {
            "—"
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricKpiCard(
                    title = "Total Reviews",
                    value = (stats?.totalReviews ?: 0L).toString(),
                    subtitle = "${stats?.approvedCount ?: 0L} approved",
                    icon = Icons.Default.Star,
                    accent = Sky500,
                    modifier = Modifier.weight(1f)
                )
                MetricKpiCard(
                    title = "Avg Approved",
                    value = avgText,
                    subtitle = "Approved only",
                    icon = Icons.Default.CheckCircle,
                    accent = Emerald600,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricKpiCard(
                    title = "Pending",
                    value = (stats?.pendingCount ?: 0L).toString(),
                    subtitle = "Awaiting review",
                    icon = Icons.Default.Star,
                    accent = Amber600,
                    modifier = Modifier.weight(1f)
                )
                MetricKpiCard(
                    title = "Hidden",
                    value = (stats?.hiddenCount ?: 0L).toString(),
                    subtitle = "Excluded from avg",
                    icon = Icons.Default.VisibilityOff,
                    accent = Crimson600,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    item(key = "reviews_distribution") {
        val totalApproved = (stats?.approvedCount ?: 0L).coerceAtLeast(1L)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Approved Rating Distribution",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                (5 downTo 1).forEach { star ->
                    val count = stats?.countForStar(star) ?: 0L
                    val fraction = if ((stats?.approvedCount ?: 0L) > 0L) {
                        count.toFloat() / totalApproved.toFloat()
                    } else 0f
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "$star ★",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.width(34.dp)
                        )
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier
                                .weight(1f)
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = Amber600,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                        Text(
                            text = count.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.width(36.dp)
                        )
                    }
                }
            }
        }
    }

    item(key = "reviews_filter_chips") {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("ALL", "PENDING", "APPROVED", "HIDDEN").forEach { filter ->
                FilterChip(
                    selected = statusFilter == filter,
                    onClick = { onFilterChange(filter) },
                    label = { Text(filter) },
                    modifier = Modifier.testTag("admin_reviews_filter_${filter.lowercase()}")
                )
            }
        }
    }

    if (!errorMessage.isNullOrBlank()) {
        item(key = "reviews_error_banner") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    }

    if (isLoading && reviews.isEmpty()) {
        item(key = "reviews_loading") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 28.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }
    } else if (reviews.isEmpty()) {
        item(key = "reviews_empty") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.StarOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = "No reviews found",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (statusFilter == "ALL") "User ratings and reviews submitted in More → Rate & Review will appear here."
                        else "No reviews currently match the $statusFilter filter.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    } else {
        items(reviews, key = { it.userId }) { review ->
            AdminReviewCard(
                review = review,
                actionBusy = actionBusy,
                onRequestAction = onRequestAction
            )
        }
    }

    if (hasMore) {
        item(key = "reviews_load_more") {
            OutlinedButton(
                onClick = onLoadMore,
                enabled = !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_reviews_load_more_button")
            ) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text("Load More Reviews")
            }
        }
    }
}

@Composable
private fun AdminReviewCard(
    review: AppReview,
    actionBusy: Boolean,
    onRequestAction: (PendingReviewAction) -> Unit
) {
    val statusColor = when (review.statusEnum) {
        ReviewStatus.APPROVED -> Emerald600
        ReviewStatus.PENDING -> Amber600
        ReviewStatus.HIDDEN -> Crimson600
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = review.userName.ifBlank { "Unnamed User" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "UID: ${review.userId}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (review.businessName.isNotBlank()) {
                        Text(
                            text = "Business: ${review.businessName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Sky500
                        )
                    }
                }
                StatusPill(label = review.statusEnum.displayLabel, color = statusColor)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                (1..5).forEach { star ->
                    Icon(
                        imageVector = if (star <= review.rating) Icons.Default.Star else Icons.Outlined.StarOutline,
                        contentDescription = if (star == 1) "${review.rating} out of 5 stars" else null,
                        tint = if (star <= review.rating) Amber600 else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "${review.rating}/5 • App v${review.appVersion.ifBlank { "1.0" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (review.reviewText.isNotBlank()) {
                Text(
                    text = review.reviewText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            } else {
                Text(
                    text = "(Rating only — no written review)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = "Submitted: ${formatReviewDate(review.createdAt)} • Updated: ${formatReviewDate(review.updatedAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (review.statusEnum != ReviewStatus.APPROVED) {
                    Button(
                        onClick = { onRequestAction(PendingReviewAction(review, ReviewActionType.APPROVE)) },
                        enabled = !actionBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = Emerald600),
                        modifier = Modifier.testTag("admin_approve_review_${review.userId}")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Approve")
                    }
                }
                if (review.statusEnum != ReviewStatus.HIDDEN) {
                    OutlinedButton(
                        onClick = { onRequestAction(PendingReviewAction(review, ReviewActionType.HIDE)) },
                        enabled = !actionBusy,
                        modifier = Modifier.testTag("admin_hide_review_${review.userId}")
                    ) {
                        Icon(Icons.Default.VisibilityOff, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Hide")
                    }
                } else {
                    OutlinedButton(
                        onClick = { onRequestAction(PendingReviewAction(review, ReviewActionType.RESTORE)) },
                        enabled = !actionBusy,
                        modifier = Modifier.testTag("admin_restore_review_${review.userId}")
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Restore")
                    }
                }
                OutlinedButton(
                    onClick = { onRequestAction(PendingReviewAction(review, ReviewActionType.DELETE)) },
                    enabled = !actionBusy,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Crimson600),
                    border = BorderStroke(1.dp, Crimson600.copy(alpha = 0.5f)),
                    modifier = Modifier.testTag("admin_delete_review_${review.userId}")
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Delete")
                }
            }
        }
    }
}

private data class ReviewDialogCopy(
    val title: String,
    val body: String,
    val confirmLabel: String,
    val isDestructive: Boolean
)

@Composable
fun ReviewModerationConfirmDialog(
    pending: PendingReviewAction,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val copy = when (pending.type) {
        ReviewActionType.APPROVE -> ReviewDialogCopy(
            title = "Approve review?",
            body = "Approve ${pending.review.userName}'s ${pending.review.rating}-star review and include it in approved rating statistics?",
            confirmLabel = "Approve",
            isDestructive = false
        )
        ReviewActionType.HIDE -> ReviewDialogCopy(
            title = "Hide review?",
            body = "Hide ${pending.review.userName}'s review? It will be excluded from rating averages and the user will not be able to edit or delete it while hidden.",
            confirmLabel = "Hide",
            isDestructive = false
        )
        ReviewActionType.RESTORE -> ReviewDialogCopy(
            title = "Restore review to Pending?",
            body = "Restore ${pending.review.userName}'s review from HIDDEN back to PENDING so it can be re-evaluated?",
            confirmLabel = "Restore",
            isDestructive = false
        )
        ReviewActionType.DELETE -> ReviewDialogCopy(
            title = "Permanently delete review?",
            body = "Delete ${pending.review.userName}'s review (${pending.review.userId}) permanently? This cannot be undone.",
            confirmLabel = "Delete",
            isDestructive = true
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(copy.title) },
        text = { Text(copy.body) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = if (copy.isDestructive) {
                    ButtonDefaults.buttonColors(containerColor = Crimson600)
                } else {
                    ButtonDefaults.buttonColors()
                },
                modifier = Modifier.testTag("confirm_admin_review_action_button")
            ) {
                Text(copy.confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
