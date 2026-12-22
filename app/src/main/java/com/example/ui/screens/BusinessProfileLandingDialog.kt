package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.QrPayloadEngine
import com.example.data.model.Business
import com.example.ui.components.BusinessLogoAvatar
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Sky500

@Composable
fun BusinessProfileLandingDialog(
    business: Business,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current

    fun openSafe(rawUrl: String) {
        val safe = QrPayloadEngine.normalizeSafeUrl(rawUrl)
        if (safe.isBlank()) {
            onMessage("Link is empty or uses an unsupported scheme.")
            return
        }
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safe)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            onMessage("No app available to open this link.")
        }
    }

    fun openScheme(uriStr: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uriStr)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            onMessage("No app available for this action.")
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BusinessLogoAvatar(business.logoDataUrl, business.name, size = 48.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        business.name.ifBlank { "Business Profile" },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val loc = listOf(business.city, business.country).filter { it.isNotBlank() }.joinToString(", ")
                    if (loc.isNotBlank()) {
                        Text(loc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (business.description.isNotBlank()) {
                    Text(
                        business.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                }

                if (business.phone.isNotBlank()) {
                    ContactActionRow("Call", business.phone, Icons.Default.Call, Sky500) {
                        val digits = business.phone.filter { it.isDigit() || it == '+' }
                        if (digits.isNotBlank()) openScheme("tel:$digits")
                    }
                }
                if (business.whatsapp.isNotBlank()) {
                    ContactActionRow("WhatsApp", business.whatsapp, Icons.Default.Chat, Emerald600) {
                        val digits = business.whatsapp.filter { it.isDigit() }
                        if (digits.isNotBlank()) openSafe("https://wa.me/$digits")
                    }
                }
                if (business.email.isNotBlank()) {
                    ContactActionRow("Email", business.email, Icons.Default.Email, Sky500) {
                        openScheme("mailto:${business.email.trim()}")
                    }
                }
                if (business.website.isNotBlank()) {
                    ContactActionRow("Website", business.website, Icons.Default.Language, Sky500) {
                        openSafe(business.website)
                    }
                }
                if (business.facebookUrl.isNotBlank()) {
                    ContactActionRow("Facebook", business.facebookUrl, Icons.Default.Public, Color(0xFF2563EB)) {
                        openSafe(business.facebookUrl)
                    }
                }
                if (business.instagramUrl.isNotBlank()) {
                    ContactActionRow("Instagram", business.instagramUrl, Icons.Default.Public, Color(0xFFE11D48)) {
                        openSafe(business.instagramUrl)
                    }
                }
                if (business.youtubeUrl.isNotBlank()) {
                    ContactActionRow("YouTube", business.youtubeUrl, Icons.Default.Public, Color(0xFFDC2626)) {
                        openSafe(business.youtubeUrl)
                    }
                }
                if (business.tiktokUrl.isNotBlank()) {
                    ContactActionRow("TikTok", business.tiktokUrl, Icons.Default.Public, MaterialTheme.colorScheme.onSurface) {
                        openSafe(business.tiktokUrl)
                    }
                }
                if (business.mapsUrl.isNotBlank()) {
                    ContactActionRow("Google Maps", "Open location pin", Icons.Default.Map, Emerald600) {
                        openSafe(business.mapsUrl)
                    }
                }
                if (business.address.isNotBlank()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(business.address, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                val hasAny = listOf(
                    business.description, business.phone, business.whatsapp, business.email,
                    business.website, business.facebookUrl, business.instagramUrl,
                    business.youtubeUrl, business.tiktokUrl, business.mapsUrl, business.address
                ).any { it.isNotBlank() }
                if (!hasAny) {
                    Text(
                        "No contact details configured yet. Update your Business Profile in Settings.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun ContactActionRow(
    label: String,
    value: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open $label", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
