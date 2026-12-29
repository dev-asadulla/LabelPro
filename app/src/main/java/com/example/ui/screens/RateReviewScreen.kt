package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.core.AppStrings
import com.example.data.model.AppReview
import com.example.data.model.MAX_RATING
import com.example.data.model.MAX_REVIEW_LENGTH
import com.example.data.model.ReviewStatus
import com.example.data.model.validateReviewInput
import com.example.ui.components.StatusPill
import com.example.ui.theme.Amber600
import com.example.ui.theme.Crimson600
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Sky500
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun RateReviewScreen(
    strings: AppStrings,
    existingReview: AppReview?,
    isBusy: Boolean,
    errorMessage: String?,
    onClearError: () -> Unit,
    onSubmitOrUpdate: (rating: Int, reviewText: String, appVersion: String, onComplete: (Boolean) -> Unit) -> Unit,
    onDelete: (onComplete: (Boolean) -> Unit) -> Unit
) {
    var isEditing by remember { mutableStateOf(false) }
    var selectedRating by remember { mutableIntStateOf(existingReview?.rating ?: 0) }
    var reviewText by remember { mutableStateOf(existingReview?.reviewText.orEmpty()) }
    var localError by remember { mutableStateOf<String?>(null) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    LaunchedEffect(existingReview?.userId, existingReview?.rating, existingReview?.reviewText, existingReview?.status) {
        if (!isEditing) {
            selectedRating = existingReview?.rating ?: 0
            reviewText = existingReview?.reviewText.orEmpty()
        }
        if (existingReview?.isHidden == true) {
            isEditing = false
        }
    }

    val starLabels = listOf(
        1 to "Needs work",
        2 to "Fair",
        3 to "Good",
        4 to "Very good",
        5 to "Excellent"
    ).toMap()

    val showForm = existingReview == null || (isEditing && !existingReview.isHidden)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 20.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 620.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Amber600.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.RateReview,
                            contentDescription = null,
                            tint = Amber600,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = strings.rateReviewTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = strings.rateReviewSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Server or local error banner
            val activeError = localError ?: errorMessage
            AnimatedVisibility(visible = !activeError.isNullOrBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = "Error",
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = activeError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (showForm) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (existingReview == null) "How would you rate your experience?" else "Update your rating & feedback",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            (1..MAX_RATING).forEach { star ->
                                val selected = star <= selectedRating
                                val scale by animateFloatAsState(
                                    targetValue = if (selected) 1.12f else 1f,
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                    label = "star_scale_$star"
                                )
                                IconButton(
                                    onClick = {
                                        selectedRating = star
                                        localError = null
                                        onClearError()
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier.testTag("review_star_$star")
                                ) {
                                    Icon(
                                        imageVector = if (selected) Icons.Default.Star else Icons.Outlined.StarOutline,
                                        contentDescription = "Rate $star out of 5 stars",
                                        tint = if (selected) Amber600 else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .scale(scale)
                                    )
                                }
                            }
                        }

                        Text(
                            text = starLabels[selectedRating] ?: "Tap a star to select your rating",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selectedRating > 0) Amber600 else MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = reviewText,
                            onValueChange = { next ->
                                if (next.length <= MAX_REVIEW_LENGTH) {
                                    reviewText = next
                                    localError = null
                                    onClearError()
                                }
                            },
                            enabled = !isBusy,
                            label = { Text("Optional review") },
                            placeholder = { Text(strings.reviewCommentHint) },
                            minLines = 4,
                            maxLines = 8,
                            supportingText = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("One active review per account")
                                    Text(
                                        text = "${reviewText.length} / $MAX_REVIEW_LENGTH",
                                        color = if (reviewText.length >= MAX_REVIEW_LENGTH) Crimson600
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("review_text_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (existingReview != null) {
                                OutlinedButton(
                                    onClick = {
                                        isEditing = false
                                        selectedRating = existingReview.rating
                                        reviewText = existingReview.reviewText
                                        localError = null
                                        onClearError()
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("cancel_edit_review_button")
                                ) {
                                    Text(strings.cancel)
                                }
                            }
                            Button(
                                onClick = {
                                    val err = validateReviewInput(selectedRating, reviewText.trim())
                                    if (err != null) {
                                        localError = err
                                        return@Button
                                    }
                                    localError = null
                                    onSubmitOrUpdate(
                                        selectedRating,
                                        reviewText.trim(),
                                        BuildConfig.VERSION_NAME
                                    ) { ok ->
                                        if (ok) isEditing = false
                                    }
                                },
                                enabled = !isBusy && selectedRating in 1..MAX_RATING,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("submit_review_button")
                            ) {
                                if (isBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text(if (existingReview == null) strings.submitReview else strings.updateReview)
                            }
                        }
                    }
                }
            } else if (existingReview != null) {
                val statusColor = when (existingReview.statusEnum) {
                    ReviewStatus.APPROVED -> Emerald600
                    ReviewStatus.PENDING -> Amber600
                    ReviewStatus.HIDDEN -> Crimson600
                }
                val statusIcon = when (existingReview.statusEnum) {
                    ReviewStatus.APPROVED -> Icons.Default.CheckCircle
                    ReviewStatus.PENDING -> Icons.Default.Schedule
                    ReviewStatus.HIDDEN -> Icons.Default.VisibilityOff
                }
                val statusNote = when (existingReview.statusEnum) {
                    ReviewStatus.APPROVED -> strings.reviewApprovedNote
                    ReviewStatus.PENDING -> strings.reviewPendingNote
                    ReviewStatus.HIDDEN -> strings.reviewHiddenNote
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.yourReview,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            StatusPill(label = existingReview.statusEnum.displayLabel, color = statusColor)
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            (1..MAX_RATING).forEach { star ->
                                Icon(
                                    imageVector = if (star <= existingReview.rating) Icons.Default.Star else Icons.Outlined.StarOutline,
                                    contentDescription = if (star == 1) "${existingReview.rating} out of 5 stars" else null,
                                    tint = if (star <= existingReview.rating) Amber600 else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${existingReview.rating} / 5",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (existingReview.reviewText.isNotBlank()) {
                            Text(
                                text = existingReview.reviewText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        } else {
                            Text(
                                text = "Rating submitted without written comment.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = statusColor.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.25f))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = statusIcon,
                                    contentDescription = null,
                                    tint = statusColor,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = statusNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        HorizontalDivider()

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Submitted: ${formatReviewDate(existingReview.createdAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Last updated: ${formatReviewDate(existingReview.updatedAt)} • App v${existingReview.appVersion.ifBlank { BuildConfig.VERSION_NAME }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (existingReview.businessName.isNotBlank()) {
                                Text(
                                    text = "Workspace at submission: ${existingReview.businessName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Sky500
                                )
                            }
                        }

                        if (!existingReview.isHidden) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        selectedRating = existingReview.rating
                                        reviewText = existingReview.reviewText
                                        isEditing = true
                                        localError = null
                                        onClearError()
                                    },
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("edit_review_button")
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.editReview)
                                }
                                OutlinedButton(
                                    onClick = { showDeleteDialog = true },
                                    enabled = !isBusy,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Crimson600),
                                    border = BorderStroke(1.dp, Crimson600.copy(alpha = 0.5f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("delete_review_button")
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.deleteReview)
                                }
                            }
                        }
                    }
                }
            }

            Text(
                text = "Your review is tied to your signed-in account and remains yours even if you switch business workspaces.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
            )
            Spacer(Modifier.height(12.dp))
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete your review?") },
            text = {
                Text("This permanently removes your submitted rating and review. You can submit a new review later.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        onDelete { ok ->
                            if (ok) {
                                isEditing = false
                                selectedRating = 0
                                reviewText = ""
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Crimson600),
                    modifier = Modifier.testTag("confirm_delete_review_button")
                ) {
                    Text(strings.delete)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

internal fun formatReviewDate(ts: Timestamp?): String {
    if (ts == null) return "Just now"
    return SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(ts.toDate())
}
