package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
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
import com.example.data.model.PlatformAdminInvite
import com.example.data.model.PlatformAdminRecord
import com.example.ui.components.StatusPill
import com.example.ui.theme.Amber600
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
    backendNotice: String?,
    platformAdmins: List<PlatformAdminRecord>,
    adminInvites: List<PlatformAdminInvite>,
    adminLogs: List<AuditLog>,
    onRefreshClaims: () -> Unit,
    onRefreshOverview: () -> Unit,
    onOpenInviteDialog: () -> Unit,
    onOpenGrantByEmailDialog: (String) -> Unit,
    onRequestRevoke: (PlatformAdminRecord) -> Unit,
    onCancelInvite: (String, String) -> Unit
) {
    // 1. Live Authorization Status Card
    item {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, if (authStatus.isAuthorized) Emerald600.copy(alpha = 0.5f) else Amber600)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = if (authStatus.isAuthorized) Emerald600 else Amber600)
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Super Admin Management", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Secured by Firebase Custom Claims + Cloud Functions", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    StatusPill(
                        if (authStatus.isAuthorized) "VERIFIED" else "LOCKED",
                        if (authStatus.isAuthorized) Emerald600 else Crimson600
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(
                        if (authStatus.hasCustomClaim) "Claim: true" else "Claim: missing",
                        if (authStatus.hasCustomClaim) Emerald600 else Crimson600
                    )
                    StatusPill(
                        if (authStatus.isEmailVerified) "Email Verified" else "Unverified",
                        if (authStatus.isEmailVerified) Emerald600 else Amber600
                    )
                    StatusPill(
                        if (authStatus.hasActiveRecord) "Record: active" else "Record: inactive",
                        if (authStatus.hasActiveRecord) Emerald600 else Crimson600
                    )
                }
                Text(authStatus.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onRefreshClaims, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Refresh Token")
                    }
                    Button(onClick = onRefreshOverview, modifier = Modifier.weight(1f)) {
                        Text("Sync Backend")
                    }
                }
            }
        }
    }

    // 2. Honest Cloud Functions Backend Availability Banner (shown only when backend call fails)
    if (!backendNotice.isNullOrBlank()) {
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                border = BorderStroke(1.dp, Amber600)
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Default.WarningAmber, contentDescription = null, tint = Amber600)
                    Spacer(Modifier.width(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Cloud Functions Backend Status", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Text(backendNotice, style = MaterialTheme.typography.bodySmall)
                        Text(
                            "Privileged grants, revocations, and token invalidations never run from the client. Deploy functions/ to execute them.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    // 3. Actions Card
    item {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Provision Administrators", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Invite by email to verify Firebase Auth account status, then grant the superAdmin: true custom claim via Cloud Functions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpenInviteDialog, modifier = Modifier.weight(1f)) {
                        Text("Invite by Email")
                    }
                    Button(onClick = { onOpenGrantByEmailDialog("") }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Grant Access")
                    }
                }
            }
        }
    }

    // 4. Super Admin Accounts List
    item {
        Text("Super Admin Accounts (${platformAdmins.size})", style = MaterialTheme.typography.titleSmall)
    }
    if (platformAdmins.isEmpty()) {
        item {
            Text(
                "No platformAdmins records returned yet. Run the one-time backend bootstrap script first.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        items(platformAdmins.sortedByDescending { it.isBootstrapOwner }, key = { it.effectiveUid }) { admin ->
            val isSelf = admin.effectiveUid == currentUserUid
            val statusLabel = admin.status.ifBlank { "active" }.uppercase()
            val canRevoke = admin.isActive && !admin.isBootstrapOwner && !isSelf
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = if (admin.isBootstrapOwner) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                } else {
                    MaterialTheme.colorScheme.surface
                },
                border = BorderStroke(1.dp, if (admin.isBootstrapOwner) Sky500 else MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.Shield, contentDescription = null, tint = if (admin.isActive) Sky500 else Crimson600, modifier = Modifier.size(16.dp))
                                Text(admin.displayName.ifBlank { admin.email }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            }
                            Text(admin.email, style = MaterialTheme.typography.bodySmall)
                            Text(
                                "UID: ${admin.effectiveUid.take(16)} • Role: ${admin.role}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Created by ${admin.effectiveCreatedBy} • ${formatAdminTimestamp(admin.createdAt?.seconds ?: admin.assignedAt?.seconds)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!admin.isActive && admin.revokedBy.isNotBlank()) {
                                Text(
                                    "Revoked by ${admin.revokedBy} • ${formatAdminTimestamp(admin.revokedAt?.seconds)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Crimson600
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            StatusPill(statusLabel, if (admin.isActive) Emerald600 else Crimson600)
                            if (admin.isBootstrapOwner) {
                                StatusPill("OWNER", Sky500)
                            }
                            admin.claimVerified?.let { claimOk ->
                                StatusPill(
                                    if (claimOk) "claim: true" else "no claim",
                                    if (claimOk) Emerald600 else Amber600
                                )
                            }
                        }
                    }
                    if (canRevoke) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { onRequestRevoke(admin) }) {
                                Text("Revoke Access & Tokens", color = Crimson600)
                            }
                        }
                    }
                }
            }
        }
    }

    // 5. Invitation & Authorization History
    if (adminInvites.isNotEmpty()) {
        item { Spacer(Modifier.height(4.dp)); Text("Invitation & Authorization History", style = MaterialTheme.typography.titleSmall) }
        items(adminInvites.sortedByDescending { it.createdAt?.seconds ?: 0L }, key = { it.id }) { inv ->
            val pillColor = when (inv.status.uppercase()) {
                "ACCEPTED", "ACTIVE" -> Emerald600
                "REVOKED" -> Crimson600
                else -> Amber600
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(inv.email, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                inv.note.ifBlank { "Invited by ${inv.invitedByEmail}" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Auth account: ${if (inv.accountExists) "Found" else "Not found"} • Verified: ${if (inv.emailVerified) "Yes" else "No"} • ${formatAdminTimestamp(inv.createdAt?.seconds)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(inv.status, pillColor)
                    }
                    if (inv.status.equals("PENDING", ignoreCase = true)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { onCancelInvite(inv.id, inv.email) }) {
                                Text("Cancel", color = Crimson600)
                            }
                            if (inv.accountExists && inv.emailVerified) {
                                TextButton(onClick = { onOpenGrantByEmailDialog(inv.email) }) {
                                    Text("Grant Access", color = Sky500)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 6. Administrator Audit Log
    if (adminLogs.isNotEmpty()) {
        item { Spacer(Modifier.height(4.dp)); Text("Administrator Audit Logs", style = MaterialTheme.typography.titleSmall) }
        items(adminLogs.sortedByDescending { it.createdAt?.seconds ?: 0L }.take(25), key = { it.id }) { log ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(log.action, style = MaterialTheme.typography.labelLarge, color = Sky500)
                        Text(formatAdminTimestamp(log.createdAt?.seconds), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(log.summary, style = MaterialTheme.typography.bodySmall)
                    Text("Actor: ${log.actorEmail.ifBlank { log.actorUid }}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
