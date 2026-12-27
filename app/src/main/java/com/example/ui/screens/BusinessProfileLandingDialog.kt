package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.example.core.CurrencyFormatter
import com.example.core.QrPayloadEngine
import com.example.data.model.Business
import com.example.data.model.Product
import com.example.ui.components.BusinessLogoAvatar
import com.example.ui.components.parseComposeColor
import com.example.ui.theme.Crimson600
import com.example.ui.theme.Emerald600
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Sky500

@Composable
fun BusinessProfileLandingDialog(
    business: Business,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val cfg = business.publicPageConfig
    val primaryTint = parseComposeColor(cfg.primaryHex, Sky500)
    val accentTint = parseComposeColor(cfg.accentHex, Emerald600)
    val publicUrl = QrPayloadEngine.buildPublicBusinessUrl(business.publicBaseDomain, business.publicBusinessId, business.id)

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
                if (cfg.showLogo) {
                    BusinessLogoAvatar(business.logoDataUrl, business.name, size = 48.dp)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        business.name.ifBlank { "Business Profile" },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (cfg.showTagline && business.tagline.isNotBlank()) {
                        Text(
                            business.tagline,
                            style = MaterialTheme.typography.bodySmall,
                            color = primaryTint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val loc = listOf(business.city, business.country).filter { it.isNotBlank() }.joinToString(", ")
                    if (cfg.showAddress && loc.isNotBlank()) {
                        Text(loc, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                if (cfg.showDescription && business.description.isNotBlank()) {
                    Text(
                        business.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (cfg.showPhone && business.phone.isNotBlank()) {
                    ContactActionRow("Call", business.phone, Icons.Default.Call, primaryTint) {
                        val digits = business.phone.filter { it.isDigit() || it == '+' }
                        if (digits.isNotBlank()) openScheme("tel:$digits")
                    }
                }
                if (cfg.showWhatsapp && business.whatsapp.isNotBlank()) {
                    ContactActionRow("WhatsApp", business.whatsapp, Icons.Default.Chat, accentTint) {
                        val waUrl = QrPayloadEngine.buildWhatsAppOrderUrl(business.whatsapp, cfg.whatsappDefaultMessage)
                        if (waUrl.isNotBlank()) openSafe(waUrl)
                    }
                }
                if (cfg.showMessenger && business.messengerUrl.isNotBlank()) {
                    ContactActionRow("Messenger", business.messengerUrl, Icons.Default.Chat, Color(0xFF0084FF)) {
                        val mUrl = QrPayloadEngine.buildSafeMessengerUrl(business.messengerUrl)
                        if (mUrl.isNotBlank()) openSafe(mUrl) else onMessage("Invalid Messenger URL.")
                    }
                }
                if (cfg.showEmail && business.email.isNotBlank()) {
                    ContactActionRow("Email", business.email, Icons.Default.Email, primaryTint) {
                        openScheme("mailto:${business.email.trim()}")
                    }
                }
                if (cfg.showWebsite && business.website.isNotBlank()) {
                    ContactActionRow("Website", business.website, Icons.Default.Language, primaryTint) {
                        openSafe(business.website)
                    }
                }
                if (cfg.showFacebook && business.facebookUrl.isNotBlank()) {
                    ContactActionRow("Facebook", business.facebookUrl, Icons.Default.Public, Color(0xFF2563EB)) {
                        openSafe(business.facebookUrl)
                    }
                }
                if (cfg.showInstagram && business.instagramUrl.isNotBlank()) {
                    ContactActionRow("Instagram", business.instagramUrl, Icons.Default.Public, Color(0xFFE11D48)) {
                        openSafe(business.instagramUrl)
                    }
                }
                if (cfg.showYoutube && business.youtubeUrl.isNotBlank()) {
                    ContactActionRow("YouTube", business.youtubeUrl, Icons.Default.Public, Color(0xFFDC2626)) {
                        openSafe(business.youtubeUrl)
                    }
                }
                if (cfg.showTiktok && business.tiktokUrl.isNotBlank()) {
                    ContactActionRow("TikTok", business.tiktokUrl, Icons.Default.Public, MaterialTheme.colorScheme.onSurface) {
                        openSafe(business.tiktokUrl)
                    }
                }
                if (cfg.showMaps && business.mapsUrl.isNotBlank()) {
                    ContactActionRow("Google Maps", "Open location pin", Icons.Default.Map, accentTint) {
                        openSafe(business.mapsUrl)
                    }
                }
                if (cfg.showAddress && business.address.isNotBlank()) {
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
                            Icon(Icons.Default.LocationOn, contentDescription = null, tint = primaryTint)
                            Text(business.address, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (publicUrl.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Public Business URL", publicUrl))
                            onMessage("Public URL copied.")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy Public URL")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun ProductLandingPreviewDialog(
    business: Business,
    product: Product,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val cfg = business.publicPageConfig
    val primaryTint = parseComposeColor(cfg.primaryHex, Sky500)
    val accentTint = parseComposeColor(cfg.accentHex, Emerald600)
    val productUrl = QrPayloadEngine.buildPublicProductUrl(business.publicBaseDomain, product.publicProductId, product.id)

    fun openSafe(raw: String) {
        val safe = QrPayloadEngine.normalizeSafeUrl(raw)
        if (safe.isBlank()) {
            onMessage("Invalid URL.")
            return
        }
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safe)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            onMessage("No app available to open link.")
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(business.name, style = MaterialTheme.typography.labelMedium, color = primaryTint, fontWeight = FontWeight.SemiBold)
                Text(product.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!business.publicProductsEnabled || !product.publicProductEnabled) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Public page is currently disabled for this product.",
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    BusinessLogoAvatar(product.imageDataUrl, product.name, size = 64.dp)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (product.publishPrice) {
                            Text(
                                CurrencyFormatter.format(product.discountedPrice, business.currency),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = primaryTint
                            )
                        }
                        if (product.publishAvailability) {
                            val inStock = product.stock > 0L
                            Text(
                                if (inStock) "In Stock" else "Out of Stock",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (inStock) accentTint else Crimson600,
                                modifier = Modifier
                                    .background((if (inStock) accentTint else Crimson600).copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                if (product.description.isNotBlank()) {
                    Text(product.description, style = MaterialTheme.typography.bodyMedium)
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        if (product.sku.isNotBlank()) Text("SKU: ${product.sku}", fontFamily = JetBrainsMono, style = MaterialTheme.typography.labelSmall)
                        if (product.barcode.isNotBlank()) Text("Barcode: ${product.barcode}", fontFamily = JetBrainsMono, style = MaterialTheme.typography.labelSmall)
                        if (product.category.isNotBlank()) Text("Category: ${product.category}", style = MaterialTheme.typography.bodySmall)
                        if (product.brand.isNotBlank()) Text("Brand: ${product.brand}", style = MaterialTheme.typography.bodySmall)
                        if (product.variants.isNotEmpty()) Text("Variants: ${product.variants.joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
                        if (product.publishBatch && product.batchNumber.isNotBlank()) Text("Batch: ${product.batchNumber}", style = MaterialTheme.typography.bodySmall)
                        if (product.publishMfgDate && product.mfgDate.isNotBlank()) Text("MFG: ${product.mfgDate}", style = MaterialTheme.typography.bodySmall)
                        if (product.publishExpiryDate && product.expiryDate.isNotBlank()) Text("Expiry: ${product.expiryDate}", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (cfg.showWhatsapp && business.whatsapp.isNotBlank()) {
                    Button(
                        onClick = {
                            val msg = QrPayloadEngine.buildProductOrderMessage(product.name, productUrl, business.name)
                            openSafe(QrPayloadEngine.buildWhatsAppOrderUrl(business.whatsapp, msg))
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = accentTint),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Order on WhatsApp")
                    }
                }
                Text(
                    "Private cost price, exact stock count, and customer info are never shown on public pages.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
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
