package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.CurrencyFormatter
import com.example.data.model.AdminAuthStatus
import com.example.data.model.AppReview
import com.example.data.model.AppReviewStats
import com.example.data.model.AuditLog
import com.example.data.model.Business
import com.example.data.model.PlanTier
import com.example.data.model.PlatformAdminRecord
import com.example.data.model.ReviewStatus
import com.example.data.model.Subscription
import com.example.data.model.SubscriptionPlan
import com.example.data.model.UserProfile
import com.example.ui.components.MetricKpiCard
import com.example.ui.components.StatusPill
import com.example.ui.components.statusColor
import com.example.ui.theme.Crimson600
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Sky500

@Composable
fun SuperAdminScreen(
    currentUserUid: String,
    authStatus: AdminAuthStatus,
    allBusinesses: List<Business>,
    allSubscriptions: List<Subscription>,
    allUsers: List<UserProfile>,
    platformAdmins: List<PlatformAdminRecord>,
    plans: List<SubscriptionPlan>,
    auditLogs: List<AuditLog>,
    adminSecurityLogs: List<AuditLog>,
    adminReviews: List<AppReview> = emptyList(),
    adminReviewStats: AppReviewStats? = null,
    adminReviewsFilter: String = "ALL",
    adminReviewsLoading: Boolean = false,
    adminReviewsHasMore: Boolean = false,
    adminReviewsError: String? = null,
    adminReviewActionBusy: Boolean = false,
    onSetBusinessStatus: (String, String) -> Unit,
    onAssignPlan: (Business, String, String, String, String) -> Unit,
    onSavePlan: (SubscriptionPlan) -> Unit,
    onSetUserStatus: (String, String) -> Unit,
    onRefreshClaims: () -> Unit,
    onRefreshOverview: () -> Unit,
    onGrantAdmin: (String, String, String) -> Unit,
    onRevokeAdmin: (String, String) -> Unit,
    onFilterReviews: (String) -> Unit = {},
    onRefreshReviews: () -> Unit = {},
    onLoadMoreReviews: () -> Unit = {},
    onModerateReview: (String, ReviewStatus) -> Unit = { _, _ -> },
    onDeleteReview: (String) -> Unit = {}
) {
    var tab by remember { mutableIntStateOf(0) }
    var searchBiz by remember { mutableStateOf("") }
    var filterPlan by remember { mutableStateOf("ALL") }
    var assignTarget by remember { mutableStateOf<Business?>(null) }
    var editingPlan by remember { mutableStateOf<SubscriptionPlan?>(null) }
    var grantTarget by remember { mutableStateOf<UserProfile?>(null) }
    var revokeTarget by remember { mutableStateOf<PlatformAdminRecord?>(null) }
    var pendingReviewAction by remember { mutableStateOf<PendingReviewAction?>(null) }

    LaunchedEffect(tab) {
        if (tab == 5 && adminReviews.isEmpty() && !adminReviewsLoading && adminReviewsError == null) {
            onRefreshReviews()
        }
    }

    val planPriceMap = remember(plans) { plans.associateBy { it.planCode } }
    val activeSubs = allSubscriptions.filter { it.status == "ACTIVE" }
    val mrr = activeSubs.sumOf { sub ->
        val plan = planPriceMap[sub.planId]
        if (plan == null) 0.0
        else if (sub.billingCycle == "YEARLY") plan.yearlyPrice / 12.0 else plan.monthlyPrice
    }
    val arr = mrr * 12.0
    val activeAdminUids = remember(platformAdmins) {
        platformAdmins.filter { it.isActive }.map { it.effectiveUid }.toSet()
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ScrollableTabRow(selectedTabIndex = tab, edgePadding = 0.dp) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Analytics") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Tenants") })
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Plans") })
                Tab(selected = tab == 3, onClick = { tab = 3 }, text = { Text("Users") })
                Tab(selected = tab == 4, onClick = { tab = 4 }, text = { Text("Super Admin Management") })
                Tab(
                    selected = tab == 5,
                    onClick = { tab = 5 },
                    text = { Text("User Reviews & Ratings") },
                    modifier = Modifier.testTag("admin_tab_reviews")
                )
            }
        }

        when (tab) {
            0 -> {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricKpiCard("Businesses", allBusinesses.size.toString(), "${allBusinesses.count { it.status == "ACTIVE" }} active", Icons.Default.Business, Sky500, Modifier.weight(1f))
                            MetricKpiCard("Users", allUsers.size.toString(), "${allBusinesses.count { it.status == "SUSPENDED" }} suspended biz", Icons.Default.People, Emerald600, Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricKpiCard("MRR", CurrencyFormatter.format(mrr, "BDT"), "${activeSubs.size} active subs", Icons.Default.AttachMoney, Sky500, Modifier.weight(1f))
                            MetricKpiCard("ARR", CurrencyFormatter.format(arr, "BDT"), "Configured plan rates", Icons.Default.CheckCircle, Emerald600, Modifier.weight(1f))
                        }
                    }
                }
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Plan Distribution", style = MaterialTheme.typography.titleMedium)
                            PlanTier.entries.forEach { tier ->
                                val cnt = allBusinesses.count { it.planId == tier.name }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(tier.displayName, style = MaterialTheme.typography.bodyMedium)
                                    Text("$cnt businesses", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
                item { Text("Recent Security Audit Logs", style = MaterialTheme.typography.titleMedium) }
                items(auditLogs.sortedByDescending { it.createdAt?.seconds ?: 0L }.take(15), key = { it.id }) { log ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(log.action, style = MaterialTheme.typography.labelLarge, color = Sky500)
                                Text(log.actorEmail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(log.summary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            1 -> {
                item {
                    OutlinedTextField(value = searchBiz, onValueChange = { searchBiz = it }, placeholder = { Text("Search businesses") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("ALL", "FREE", "PRO", "BUSINESS", "ENTERPRISE").forEach { code ->
                            FilterChip(selected = filterPlan == code, onClick = { filterPlan = code }, label = { Text(code) })
                        }
                    }
                }
                val filteredBiz = allBusinesses.filter { b ->
                    (filterPlan == "ALL" || b.planId == filterPlan) &&
                        (searchBiz.isBlank() || b.name.lowercase().contains(searchBiz.lowercase()) || b.email.lowercase().contains(searchBiz.lowercase()))
                }
                items(filteredBiz, key = { it.id }) { biz ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(biz.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Text("${biz.ownerName} • ${biz.email}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    StatusPill(biz.planId, Sky500)
                                    StatusPill(biz.status, statusColor(biz.status))
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { assignTarget = biz }, modifier = Modifier.weight(1f)) { Text("Assign Plan") }
                                if (biz.status == "ACTIVE") {
                                    OutlinedButton(onClick = { onSetBusinessStatus(biz.id, "SUSPENDED") }, modifier = Modifier.weight(1f)) {
                                        Text("Suspend", color = Crimson600)
                                    }
                                } else {
                                    Button(onClick = { onSetBusinessStatus(biz.id, "ACTIVE") }, modifier = Modifier.weight(1f)) {
                                        Text("Reactivate")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                item {
                    Text(
                        "Configure dynamic SaaS plans stored in Firestore. Zero prices are hardcoded.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(PlanTier.entries, key = { it.name }) { tier ->
                    val existing = plans.firstOrNull { it.planCode == tier.name }
                    val plan = existing ?: SubscriptionPlan(
                        planCode = tier.name,
                        name = tier.displayName,
                        monthlyPrice = 0.0,
                        yearlyPrice = 0.0,
                        productLimit = 50L,
                        staffLimit = 1L,
                        monthlyPdfLimit = 20L,
                        barcodeLimit = 200L,
                        qrLimit = 100L,
                        trialDays = 14L,
                        features = listOf("Tenant Isolation", "Barcode & QR")
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${plan.name} (${plan.planCode})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    if (existing == null) "Not configured yet"
                                    else "${CurrencyFormatter.format(plan.monthlyPrice, plan.currency)}/mo • ${plan.productLimit} prod • ${plan.staffLimit} staff • ${plan.monthlyPdfLimit} PDF",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(onClick = { editingPlan = plan }) { Text(if (existing == null) "Configure" else "Edit") }
                        }
                    }
                }
            }

            3 -> {
                items(allUsers, key = { it.id }) { u ->
                    val isAdmin = u.userId in activeAdminUids
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(u.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(u.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (isAdmin) StatusPill("SUPER ADMIN", Sky500)
                                    StatusPill(u.accountStatus, statusColor(u.accountStatus))
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = {
                                    onSetUserStatus(u.userId, if (u.accountStatus == "ACTIVE") "SUSPENDED" else "ACTIVE")
                                }) {
                                    Text(if (u.accountStatus == "ACTIVE") "Suspend" else "Enable")
                                }
                                if (authStatus.isBootstrapOwner && !isAdmin && u.email.contains("@")) {
                                    TextButton(onClick = { grantTarget = u }) {
                                        Text("Grant Super Admin", color = Sky500)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            4 -> {
                superAdminManagementSection(
                    currentUserUid = currentUserUid,
                    authStatus = authStatus,
                    platformAdmins = platformAdmins,
                    allUsers = allUsers,
                    adminLogs = adminSecurityLogs,
                    onRefreshClaims = onRefreshClaims,
                    onRefreshOverview = onRefreshOverview,
                    onRequestGrant = { user -> grantTarget = user },
                    onRequestRevoke = { admin -> revokeTarget = admin }
                )
            }

            else -> {
                superAdminReviewsTabContent(
                    reviews = adminReviews,
                    stats = adminReviewStats,
                    statusFilter = adminReviewsFilter,
                    isLoading = adminReviewsLoading,
                    hasMore = adminReviewsHasMore,
                    errorMessage = adminReviewsError,
                    actionBusy = adminReviewActionBusy,
                    onFilterChange = onFilterReviews,
                    onRefresh = onRefreshReviews,
                    onLoadMore = onLoadMoreReviews,
                    onRequestAction = { action -> pendingReviewAction = action }
                )
            }
        }
    }

    pendingReviewAction?.let { pending ->
        ReviewModerationConfirmDialog(
            pending = pending,
            onConfirm = {
                pendingReviewAction = null
                when (pending.type) {
                    ReviewActionType.APPROVE -> onModerateReview(pending.review.userId, ReviewStatus.APPROVED)
                    ReviewActionType.HIDE -> onModerateReview(pending.review.userId, ReviewStatus.HIDDEN)
                    ReviewActionType.RESTORE -> onModerateReview(pending.review.userId, ReviewStatus.PENDING)
                    ReviewActionType.DELETE -> onDeleteReview(pending.review.userId)
                }
            },
            onDismiss = { pendingReviewAction = null }
        )
    }

    grantTarget?.let { target ->
        val uid = target.userId.ifBlank { target.id }
        AlertDialog(
            onDismissRequest = { grantTarget = null },
            title = { Text("Admin SDK Required to Grant") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Direct Android writes to platformAdmins are intentionally blocked by Firestore Security Rules. Granting Super Admin access also requires setting the 'superAdmin: true' Firebase Auth custom claim via Admin SDK.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text("Target UID: $uid", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    Text("Target Email: ${target.email}", style = MaterialTheme.typography.bodySmall)
                    Text("Display Name: ${target.displayName.ifBlank { target.email }}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Spark Free: manage primary owner bootstrap locally with functions/scripts/bootstrap-super-admin.ts. Blaze (optional): deploy grantSuperAdminAccess in functions/src/index.ts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = { grantTarget = null }) { Text("Close") }
            }
        )
    }

    revokeTarget?.let { admin ->
        AlertDialog(
            onDismissRequest = { revokeTarget = null },
            title = { Text("Admin SDK Required to Revoke") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Direct Android writes to platformAdmins are intentionally blocked by Firestore Security Rules. Secure revocation must mark platformAdmins/${admin.effectiveUid} as revoked, strip the 'superAdmin' custom claim, and revoke refresh tokens via Admin SDK.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text("Target UID: ${admin.effectiveUid}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    Text("Target Email: ${admin.email}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "Blaze (optional): deploy revokeSuperAdminAccess in functions/src/index.ts. On Spark Free, run a trusted local Admin SDK command using your service account credentials.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = { revokeTarget = null }) { Text("Close") }
            }
        )
    }

    assignTarget?.let { biz ->
        var planCode by remember { mutableStateOf(biz.planId) }
        var status by remember { mutableStateOf("ACTIVE") }
        var cycle by remember { mutableStateOf("MONTHLY") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { assignTarget = null },
            title = { Text("Assign Plan: ${biz.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PlanTier.entries.forEach { t ->
                            FilterChip(selected = planCode == t.name, onClick = { planCode = t.name }, label = { Text(t.displayName) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("TRIAL", "ACTIVE", "PAST_DUE", "SUSPENDED").forEach { st ->
                            FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("MONTHLY", "YEARLY").forEach { c ->
                            FilterChip(selected = cycle == c, onClick = { cycle = c }, label = { Text(c) })
                        }
                    }
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Payment / Support Reference") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    onAssignPlan(biz, planCode, status, cycle, note)
                    assignTarget = null
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { assignTarget = null }) { Text("Cancel") } }
        )
    }

    editingPlan?.let { plan ->
        var name by remember { mutableStateOf(plan.name) }
        var monthly by remember { mutableStateOf(plan.monthlyPrice.toString()) }
        var yearly by remember { mutableStateOf(plan.yearlyPrice.toString()) }
        var prodLimit by remember { mutableStateOf(plan.productLimit.toString()) }
        var staffLimit by remember { mutableStateOf(plan.staffLimit.toString()) }
        var pdfLimit by remember { mutableStateOf(plan.monthlyPdfLimit.toString()) }
        var barcodeLimit by remember { mutableStateOf(plan.barcodeLimit.toString()) }
        var qrLimit by remember { mutableStateOf(plan.qrLimit.toString()) }
        var trialDays by remember { mutableStateOf(plan.trialDays.toString()) }
        var visible by remember { mutableStateOf(plan.visible) }
        AlertDialog(
            onDismissRequest = { editingPlan = null },
            title = { Text("Configure ${plan.planCode}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Plan Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = monthly, onValueChange = { monthly = it }, label = { Text("Monthly (${plan.currency})") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = yearly, onValueChange = { yearly = it }, label = { Text("Yearly (${plan.currency})") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = prodLimit, onValueChange = { prodLimit = it.filter(Char::isDigit) }, label = { Text("Products") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = staffLimit, onValueChange = { staffLimit = it.filter(Char::isDigit) }, label = { Text("Staff") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = pdfLimit, onValueChange = { pdfLimit = it.filter(Char::isDigit) }, label = { Text("PDF/mo") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = barcodeLimit, onValueChange = { barcodeLimit = it.filter(Char::isDigit) }, label = { Text("Barcodes") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = qrLimit, onValueChange = { qrLimit = it.filter(Char::isDigit) }, label = { Text("QR") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = trialDays, onValueChange = { trialDays = it.filter(Char::isDigit) }, label = { Text("Trial d") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Visible to customers")
                        Switch(checked = visible, onCheckedChange = { visible = it })
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSavePlan(
                        plan.copy(
                            name = name.trim().ifBlank { plan.planCode },
                            monthlyPrice = monthly.toDoubleOrNull() ?: 0.0,
                            yearlyPrice = yearly.toDoubleOrNull() ?: 0.0,
                            productLimit = (prodLimit.toLongOrNull() ?: 50L).coerceAtLeast(1L),
                            staffLimit = (staffLimit.toLongOrNull() ?: 1L).coerceAtLeast(1L),
                            monthlyPdfLimit = (pdfLimit.toLongOrNull() ?: 20L).coerceAtLeast(1L),
                            barcodeLimit = (barcodeLimit.toLongOrNull() ?: 200L).coerceAtLeast(1L),
                            qrLimit = (qrLimit.toLongOrNull() ?: 100L).coerceAtLeast(1L),
                            trialDays = (trialDays.toLongOrNull() ?: 14L).coerceIn(0L, 365L),
                            visible = visible
                        )
                    )
                    editingPlan = null
                }) { Text("Save Plan") }
            },
            dismissButton = { TextButton(onClick = { editingPlan = null }) { Text("Cancel") } }
        )
    }
}
