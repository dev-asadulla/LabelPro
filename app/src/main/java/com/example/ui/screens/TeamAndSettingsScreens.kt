package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.BillingEngine
import com.example.core.CurrencyFormatter
import com.example.data.model.AdminAuthStatus
import com.example.data.model.Business
import com.example.data.model.BusinessMember
import com.example.data.model.BusinessRole
import com.example.data.model.UserNotification
import com.example.ui.components.BusinessLogoAvatar
import com.example.ui.components.StatusPill
import com.example.ui.components.encodeLogoUriToDataUrl
import com.example.ui.components.statusColor
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Sky500

@Composable
fun TeamScreen(
    business: Business,
    members: List<BusinessMember>,
    staffLimit: Long,
    currentRole: BusinessRole,
    onInvite: (String, String, String) -> Unit,
    onUpdateRole: (BusinessMember, String, String) -> Unit,
    onSyncLegacyRoles: () -> Unit = {}
) {
    var showInvite by remember { mutableStateOf(false) }
    val canManageStaff = BillingEngine.RolePermissions.canManageStaff(currentRole)
    val assignable = BusinessRole.assignableRoles
    val unsyncedCount = remember(members, business.memberRoles, business.memberUids, business.ownerId) {
        members.count { m ->
            val uid = m.userId.trim()
            uid.isNotBlank() &&
                uid != business.ownerId &&
                uid in business.memberUids &&
                m.status.equals("ACTIVE", ignoreCase = true) &&
                business.memberRoles[uid] != m.role
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Team & RBAC Access", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "${members.size} / $staffLimit member slots on ${business.planId} plan",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (canManageStaff) {
                            Button(onClick = { showInvite = true }) {
                                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Invite")
                            }
                        }
                    }
                    Text(
                        "Roles: Manager (all ops except staff/profile), Cashier (billing & customers), Inventory Staff (products & stock), Viewer (read-only). Workspace staff can never access Super Admin.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (canManageStaff && unsyncedCount > 0) {
                        Spacer(Modifier.height(4.dp))
                        OutlinedButton(onClick = onSyncLegacyRoles) {
                            Text("Sync $unsyncedCount legacy role(s) to security rules")
                        }
                    }
                }
            }
        }

        items(members, key = { it.id }) { m ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.displayName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(m.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusPill(BusinessRole.fromRaw(m.role).displayName, Sky500)
                            StatusPill(m.status, statusColor(m.status))
                        }
                    }
                    if (m.userId.isBlank() && m.status == "INVITED") {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Pending account link — no workspace access until assigned a verified user ID.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (canManageStaff && m.role != BusinessRole.OWNER.name) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            assignable.forEach { role ->
                                FilterChip(
                                    selected = m.role == role.name,
                                    onClick = { onUpdateRole(m, role.name, m.status) },
                                    label = { Text(role.displayName) }
                                )
                            }
                            if (m.status != "REVOKED") {
                                TextButton(onClick = { onUpdateRole(m, m.role, "REVOKED") }) { Text("Revoke") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showInvite) {
        var email by remember { mutableStateOf("") }
        var name by remember { mutableStateOf("") }
        var role by remember { mutableStateOf(BusinessRole.CASHIER.name) }
        AlertDialog(
            onDismissRequest = { showInvite = false },
            title = { Text("Invite Staff Member") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Google Email *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("Assign Role", style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        assignable.forEach { r ->
                            FilterChip(selected = role == r.name, onClick = { role = r.name }, label = { Text(r.displayName) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(enabled = email.contains("@"), onClick = {
                    onInvite(email, name, role)
                    showInvite = false
                }) { Text("Save Invite") }
            },
            dismissButton = { TextButton(onClick = { showInvite = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun BusinessSettingsScreen(
    business: Business,
    darkTheme: Boolean,
    currentRole: BusinessRole,
    adminAuthStatus: AdminAuthStatus,
    unreadNotifications: List<UserNotification>,
    onRefreshAdminClaims: () -> Unit,
    onMarkNotificationRead: (String) -> Unit,
    onToggleTheme: () -> Unit,
    onSave: (Business) -> Unit,
    onOpenPublicProfileSettings: () -> Unit = {},
    onOpenInvoiceCustomizer: () -> Unit = {},
    onMessage: (String) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val canEditProfile = BillingEngine.RolePermissions.canEditBusinessProfile(currentRole)

    var name by remember(business.id) { mutableStateOf(business.name) }
    var tagline by remember(business.id) { mutableStateOf(business.tagline) }
    var ownerName by remember(business.id) { mutableStateOf(business.ownerName) }
    var description by remember(business.id) { mutableStateOf(business.description) }
    var phone by remember(business.id) { mutableStateOf(business.phone) }
    var whatsapp by remember(business.id) { mutableStateOf(business.whatsapp) }
    var email by remember(business.id) { mutableStateOf(business.email) }
    var address by remember(business.id) { mutableStateOf(business.address) }
    var city by remember(business.id) { mutableStateOf(business.city) }
    var country by remember(business.id) { mutableStateOf(business.country) }
    var website by remember(business.id) { mutableStateOf(business.website) }
    var facebookUrl by remember(business.id) { mutableStateOf(business.facebookUrl) }
    var instagramUrl by remember(business.id) { mutableStateOf(business.instagramUrl) }
    var youtubeUrl by remember(business.id) { mutableStateOf(business.youtubeUrl) }
    var tiktokUrl by remember(business.id) { mutableStateOf(business.tiktokUrl) }
    var messengerUrl by remember(business.id) { mutableStateOf(business.messengerUrl) }
    var mapsUrl by remember(business.id) { mutableStateOf(business.mapsUrl) }
    var taxId by remember(business.id) { mutableStateOf(business.taxId) }
    var currency by remember(business.id) { mutableStateOf(business.currency) }
    var language by remember(business.id) { mutableStateOf(business.language) }
    var logoDataUrl by remember(business.id) { mutableStateOf(business.logoDataUrl) }
    var showBizOnLabels by remember(business.id) { mutableStateOf(business.showBusinessInfoOnLabels) }
    var defW by remember(business.id) { mutableStateOf(business.defaultLabelWidthMm.toString()) }
    var defH by remember(business.id) { mutableStateOf(business.defaultLabelHeightMm.toString()) }
    var showLandingPreview by remember { mutableStateOf(false) }

    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && canEditProfile) {
            encodeLogoUriToDataUrl(context, uri)?.let { logoDataUrl = it }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    modifier = Modifier.weight(1f).clickable { onOpenPublicProfileSettings() },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, Sky500)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Public Profile & QR Pages", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Text(
                            if (business.publicProfileEnabled) "Public profile enabled" else "Manage QR landing pages",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    modifier = Modifier.weight(1f).clickable { onOpenInvoiceCustomizer() },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Invoice Customizer", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Text("Themes, fonts, thermal & QR", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Business Profile & Contact", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        TextButton(onClick = { showLandingPreview = true }) {
                            Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Preview Card")
                        }
                    }
                    if (!canEditProfile) {
                        Text(
                            "Only the Business Owner can modify workspace branding and contact links.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BusinessLogoAvatar(logoDataUrl, name, size = 58.dp)
                        if (canEditProfile) {
                            OutlinedButton(onClick = {
                                logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }) {
                                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (logoDataUrl.isBlank()) "Upload Logo" else "Replace")
                            }
                            if (logoDataUrl.isNotBlank()) {
                                IconButton(onClick = { logoDataUrl = "" }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Remove logo")
                                }
                            }
                        }
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it }, enabled = canEditProfile, label = { Text("Business Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = tagline, onValueChange = { tagline = it.take(160) }, enabled = canEditProfile, label = { Text("Tagline (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = ownerName, onValueChange = { ownerName = it }, enabled = canEditProfile, label = { Text("Owner Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = description, onValueChange = { description = it }, enabled = canEditProfile, label = { Text("Description / Bio") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = phone, onValueChange = { phone = it }, enabled = canEditProfile, label = { Text("Phone") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = whatsapp, onValueChange = { whatsapp = it }, enabled = canEditProfile, label = { Text("WhatsApp") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = email, onValueChange = { email = it }, enabled = canEditProfile, label = { Text("Email") }, singleLine = true, modifier = Modifier.weight(1.2f))
                        OutlinedTextField(value = taxId, onValueChange = { taxId = it }, enabled = canEditProfile, label = { Text("VAT / Tax ID") }, singleLine = true, modifier = Modifier.weight(0.8f))
                    }
                    OutlinedTextField(value = address, onValueChange = { address = it }, enabled = canEditProfile, label = { Text("Address") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = city, onValueChange = { city = it }, enabled = canEditProfile, label = { Text("City") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = country, onValueChange = { country = it }, enabled = canEditProfile, label = { Text("Country") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = website, onValueChange = { website = it }, enabled = canEditProfile, label = { Text("Website URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = mapsUrl, onValueChange = { mapsUrl = it }, enabled = canEditProfile, label = { Text("Google Maps URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Text("Social Links (used in QR & Contact Card)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(value = facebookUrl, onValueChange = { facebookUrl = it }, enabled = canEditProfile, label = { Text("Facebook Page URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = messengerUrl, onValueChange = { messengerUrl = it }, enabled = canEditProfile, label = { Text("Messenger URL (https://m.me/...)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = instagramUrl, onValueChange = { instagramUrl = it }, enabled = canEditProfile, label = { Text("Instagram URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = youtubeUrl, onValueChange = { youtubeUrl = it }, enabled = canEditProfile, label = { Text("YouTube Channel URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = tiktokUrl, onValueChange = { tiktokUrl = it }, enabled = canEditProfile, label = { Text("TikTok URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            }
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Preferences & Defaults", style = MaterialTheme.typography.titleLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        CurrencyFormatter.supportedCurrencies.forEach { c ->
                            FilterChip(selected = currency == c, onClick = { if (canEditProfile) currency = c }, label = { Text(c) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = language == "en", onClick = { if (canEditProfile) language = "en" }, label = { Text("English") })
                        FilterChip(selected = language == "bn", onClick = { if (canEditProfile) language = "bn" }, label = { Text("বাংলা") })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = defW, onValueChange = { defW = it.filter(Char::isDigit) }, enabled = canEditProfile, label = { Text("Default W (mm)") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = defH, onValueChange = { defH = it.filter(Char::isDigit) }, enabled = canEditProfile, label = { Text("Default H (mm)") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Show business details on labels")
                        Switch(checked = showBizOnLabels, enabled = canEditProfile, onCheckedChange = { showBizOnLabels = it })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Dark Theme")
                        Switch(checked = darkTheme, onCheckedChange = { onToggleTheme() })
                    }
                    if (canEditProfile) {
                        Button(
                            onClick = {
                                onSave(
                                    business.copy(
                                        name = name.trim(),
                                        tagline = tagline.trim(),
                                        ownerName = ownerName.trim(),
                                        description = description.trim(),
                                        phone = phone.trim(),
                                        whatsapp = whatsapp.trim(),
                                        email = email.trim(),
                                        address = address.trim(),
                                        city = city.trim(),
                                        country = country.trim(),
                                        website = website.trim(),
                                        facebookUrl = facebookUrl.trim(),
                                        messengerUrl = messengerUrl.trim(),
                                        instagramUrl = instagramUrl.trim(),
                                        youtubeUrl = youtubeUrl.trim(),
                                        tiktokUrl = tiktokUrl.trim(),
                                        mapsUrl = mapsUrl.trim(),
                                        taxId = taxId.trim(),
                                        currency = currency,
                                        language = language,
                                        logoDataUrl = logoDataUrl,
                                        showBusinessInfoOnLabels = showBizOnLabels,
                                        defaultLabelWidthMm = (defW.toLongOrNull() ?: 50L).coerceIn(15L, 210L),
                                        defaultLabelHeightMm = (defH.toLongOrNull() ?: 30L).coerceIn(10L, 297L)
                                    )
                                )
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) { Text("Save Business Settings") }
                    }
                }
            }
        }

        if (unreadNotifications.isNotEmpty()) {
            items(unreadNotifications, key = { it.id }) { notif ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, Sky500)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(notif.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(notif.message, style = MaterialTheme.typography.bodySmall)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { onMarkNotificationRead(notif.id) }) { Text("Dismiss") }
                            TextButton(onClick = {
                                onMarkNotificationRead(notif.id)
                                onRefreshAdminClaims()
                            }) { Text("Refresh Claims") }
                        }
                    }
                }
            }
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Account Security", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        StatusPill(
                            if (adminAuthStatus.isAuthorized) "SUPER ADMIN" else "STANDARD",
                            if (adminAuthStatus.isAuthorized) Emerald600 else Sky500
                        )
                    }
                    Text(
                        adminAuthStatus.detail.ifBlank { "Administrator roles are assigned exclusively via trusted backend Cloud Functions." },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onRefreshAdminClaims,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Refresh Authorization Claims")
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp)
            ) { Text("Sign Out") }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showLandingPreview) {
        BusinessProfileLandingDialog(
            business = business.copy(
                name = name,
                description = description,
                phone = phone,
                whatsapp = whatsapp,
                email = email,
                address = address,
                city = city,
                country = country,
                website = website,
                facebookUrl = facebookUrl,
                instagramUrl = instagramUrl,
                youtubeUrl = youtubeUrl,
                tiktokUrl = tiktokUrl,
                mapsUrl = mapsUrl,
                logoDataUrl = logoDataUrl
            ),
            onDismiss = { showLandingPreview = false },
            onMessage = onMessage
        )
    }
}
