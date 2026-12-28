package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AdminAuthStatus
import com.example.data.model.AuditLog
import com.example.data.model.PlatformAdminRecord
import com.example.data.model.UserProfile
import com.example.ui.components.StatusPill
import com.example.ui.theme.Crimson600
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Sky500
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun formatAdminTimestamp(seconds: Long?): String {
    if (seconds == null || seconds <= 0L) return "pending"
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(seconds * 1000L))
}

internal fun LazyListScope.superAdminManagementSection(
    currentUserUid: String,
    authStatus: AdminAuthStatus,
    platformAdmins: List<PlatformAdminRecord>,
    allUsers: List<UserProfile>,
    adminLogs: List<AuditLog>,
    onRefreshClaims: () -> Unit,
    onRefreshOverview: () -> Unit,
    onRequestGrant: (UserProfile) -> Unit,
    onRequestRevoke: (PlatformAdminRecord) -> Unit
) {
    item {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, if (authStatus.isAuthorized) Emerald600.copy(alpha = 0.5f) else Crimson600)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.VerifiedUser, null, tint = if (authStatus.isAuthorized) Emerald600 else Crimson600)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Super Admin Management", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("Admin SDK–managed access • Client writes blocked", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    StatusPill(if (authStatus.isAuthorized) "VERIFIED" else "LOCKED", if (authStatus.isAuthorized) Emerald600 else Crimson600)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(if (authStatus.isEmailVerified) "Email verified" else "Unverified", if (authStatus.isEmailVerified) Emerald600 else Crimson600)
                    StatusPill(if (authStatus.hasCustomClaim) "Claim verified" else "No claim", if (authStatus.hasCustomClaim) Emerald600 else Crimson600)
                    StatusPill(if (authStatus.hasActiveRecord) "Admin active" else "No approval", if (authStatus.hasActiveRecord) Emerald600 else Crimson600)
                }
                Text(authStatus.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onRefreshClaims, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Refresh, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Refresh access")
                    }
                    Button(onClick = onRefreshOverview, modifier = Modifier.weight(1f)) { Text("Refresh data") }
                }
            }
        }
    }

    item {
        Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Admin SDK–only privilege changes", fontWeight = FontWeight.Bold)
                Text(
                    "Super Admin access requires both a verified 'superAdmin: true' Auth custom claim and an active platformAdmins/{uid} document. Firestore Security Rules intentionally block all client-side writes to platformAdmins to prevent privilege escalation.",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "Spark Free: use the trusted Admin SDK script (functions/scripts/bootstrap-super-admin.ts) for initial owner setup. Blaze (optional): deploy functions/src/index.ts to enable in-app grant/revoke Cloud Functions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!authStatus.isBootstrapOwner) Text("Only trusted Firebase Admin SDK tooling can grant or revoke Super Admin access.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    item { Text("Super Admin Accounts (${platformAdmins.size})", style = MaterialTheme.typography.titleSmall) }
    if (platformAdmins.isEmpty()) {
        item { Text("No additional Super Admin accounts have been approved yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    } else {
        items(platformAdmins.sortedByDescending { it.isBootstrapOwner }, key = { it.effectiveUid }) { admin ->
            val isSelf = admin.effectiveUid == currentUserUid
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, if (admin.isBootstrapOwner) Sky500 else MaterialTheme.colorScheme.outline)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Shield, null, tint = if (admin.isActive) Sky500 else Crimson600, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(admin.displayName.ifBlank { admin.email }, fontWeight = FontWeight.SemiBold)
                            Text(admin.email, style = MaterialTheme.typography.bodySmall)
                            Text("UID: ${admin.effectiveUid}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusPill(admin.status.uppercase(), if (admin.isActive) Emerald600 else Crimson600)
                    }
                    if (authStatus.isBootstrapOwner && admin.isActive && !admin.isBootstrapOwner && !isSelf) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { onRequestRevoke(admin) }) { Text("Revoke instructions", color = Crimson600) }
                        }
                    }
                }
            }
        }
    }

    if (authStatus.isBootstrapOwner) {
        item { Text("Approve Existing Users (${allUsers.size})", style = MaterialTheme.typography.titleSmall) }
        items(allUsers.filter { u -> u.userId.isNotBlank() && u.email.contains("@") && platformAdmins.none { it.effectiveUid == u.userId && it.isActive } }, key = { it.userId }) { user ->
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(user.displayName.ifBlank { user.email }, fontWeight = FontWeight.SemiBold)
                        Text(user.email, style = MaterialTheme.typography.bodySmall)
                        Text("UID: ${user.userId}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(onClick = { onRequestGrant(user) }) { Text("View details") }
                }
            }
        }
    }

    if (adminLogs.isNotEmpty()) {
        item { Text("Administrator Audit Logs", style = MaterialTheme.typography.titleSmall) }
        items(adminLogs.sortedByDescending { it.createdAt?.seconds ?: 0L }.take(25), key = { it.id }) { log ->
            Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(log.action, style = MaterialTheme.typography.labelLarge, color = Sky500)
                    Text(log.summary, style = MaterialTheme.typography.bodySmall)
                    Text("${log.actorEmail.ifBlank { log.actorUid }} • ${formatAdminTimestamp(log.createdAt?.seconds)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
