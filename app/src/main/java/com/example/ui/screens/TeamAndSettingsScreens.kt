package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.DeleteOutline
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
    onInvite: (String, String, String) -> Unit,
    onUpdateRole: (String, String, String) -> Unit
) {
    var showInvite by remember { mutableStateOf(false) }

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
                Row(
                    modifier = Modifier.padding(16.dp),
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
                    Button(onClick = { showInvite = true }) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Invite")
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
                            StatusPill(m.role, Sky500)
                            StatusPill(m.status, statusColor(m.status))
                        }
                    }
                    if (m.role != "OWNER") {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("MANAGER", "STAFF", "VIEWER").forEach { role ->
                                FilterChip(
                                    selected = m.role == role,
                                    onClick = { onUpdateRole(m.id, role, m.status) },
                                    label = { Text(role) }
                                )
                            }
                            if (m.status != "REVOKED") {
                                TextButton(onClick = { onUpdateRole(m.id, m.role, "REVOKED") }) { Text("Revoke") }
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
        var role by remember { mutableStateOf(BusinessRole.STAFF.name) }
        AlertDialog(
            onDismissRequest = { showInvite = false },
            title = { Text("Invite Staff Member") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Google Email *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("MANAGER", "STAFF", "VIEWER").forEach { r ->
                            FilterChip(selected = role == r, onClick = { role = r }, label = { Text(r) })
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
    adminAuthStatus: AdminAuthStatus,
    unreadNotifications: List<UserNotification>,
    onRefreshAdminClaims: () -> Unit,
    onMarkNotificationRead: (String) -> Unit,
    onToggleTheme: () -> Unit,
    onSave: (Business) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    var name by remember(business.id) { mutableStateOf(business.name) }
    var ownerName by remember(business.id) { mutableStateOf(business.ownerName) }
    var phone by remember(business.id) { mutableStateOf(business.phone) }
    var email by remember(business.id) { mutableStateOf(business.email) }
    var address by remember(business.id) { mutableStateOf(business.address) }
    var city by remember(business.id) { mutableStateOf(business.city) }
    var country by remember(business.id) { mutableStateOf(business.country) }
    var website by remember(business.id) { mutableStateOf(business.website) }
    var taxId by remember(business.id) { mutableStateOf(business.taxId) }
    var currency by remember(business.id) { mutableStateOf(business.currency) }
    var language by remember(business.id) { mutableStateOf(business.language) }
    var logoDataUrl by remember(business.id) { mutableStateOf(business.logoDataUrl) }
    var showBizOnLabels by remember(business.id) { mutableStateOf(business.showBusinessInfoOnLabels) }
    var defW by remember(business.id) { mutableStateOf(business.defaultLabelWidthMm.toString()) }
    var defH by remember(business.id) { mutableStateOf(business.defaultLabelHeightMm.toString()) }

    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            encodeLogoUriToDataUrl(context, uri)?.let { logoDataUrl = it }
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
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Branding & Business Profile", style = MaterialTheme.typography.titleLarge)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BusinessLogoAvatar(logoDataUrl, name, size = 58.dp)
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
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Business Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = ownerName, onValueChange = { ownerName = it }, label = { Text("Owner Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = taxId, onValueChange = { taxId = it }, label = { Text("VAT / Tax ID") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("City") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = country, onValueChange = { country = it }, label = { Text("Country") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = website, onValueChange = { website = it }, label = { Text("Website") }, singleLine = true, modifier = Modifier.fillMaxWidth())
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
                            FilterChip(selected = currency == c, onClick = { currency = c }, label = { Text(c) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = language == "en", onClick = { language = "en" }, label = { Text("English") })
                        FilterChip(selected = language == "bn", onClick = { language = "bn" }, label = { Text("বাংলা") })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = defW, onValueChange = { defW = it.filter(Char::isDigit) }, label = { Text("Default W (mm)") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = defH, onValueChange = { defH = it.filter(Char::isDigit) }, label = { Text("Default H (mm)") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Show business details on labels")
                        Switch(checked = showBizOnLabels, onCheckedChange = { showBizOnLabels = it })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Dark Theme")
                        Switch(checked = darkTheme, onCheckedChange = { onToggleTheme() })
                    }
                    Button(
                        onClick = {
                            onSave(
                                business.copy(
                                    name = name,
                                    ownerName = ownerName,
                                    phone = phone,
                                    email = email,
                                    address = address,
                                    city = city,
                                    country = country,
                                    website = website,
                                    taxId = taxId,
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
}
