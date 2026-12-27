package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.BarcodeEngine
import com.example.core.BillingEngine
import com.example.core.InvoicePdfEngine
import com.example.core.PdfEngine
import com.example.core.QrPayloadEngine
import com.example.data.model.Business
import com.example.data.model.BusinessRole
import com.example.data.model.Product
import com.example.ui.components.BusinessLogoAvatar
import com.example.ui.components.encodeLogoUriToDataUrl
import com.example.ui.components.parseComposeColor
import com.example.ui.theme.JetBrainsMono

@Composable
fun PublicProfileSettingsScreen(
    business: Business,
    products: List<Product>,
    currentRole: BusinessRole,
    isBusy: Boolean,
    onBack: () -> Unit,
    onSave: (updated: Business, regeneratePublicId: Boolean, onSaved: (String) -> Unit) -> Unit,
    onSyncAllProducts: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val isOwner = BillingEngine.RolePermissions.canEditBusinessProfile(currentRole)

    var draft by remember(business.id) { mutableStateOf(business) }
    var showBusinessPreview by remember { mutableStateOf(false) }
    var showProductPreview by remember { mutableStateOf<Product?>(null) }
    var confirmRegenerate by remember { mutableStateOf(false) }

    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null && isOwner) {
            encodeLogoUriToDataUrl(context, uri)?.let { draft = draft.copy(logoDataUrl = it) }
        }
    }

    val publicBusinessUrl = remember(draft.publicBaseDomain, draft.publicBusinessId, draft.id) {
        QrPayloadEngine.buildPublicBusinessUrl(draft.publicBaseDomain, draft.publicBusinessId, draft.id)
    }
    val qrBitmap = remember(publicBusinessUrl) {
        if (publicBusinessUrl.isNotBlank()) BarcodeEngine.renderQrBitmap(publicBusinessUrl, sizePx = 512) else null
    }
    val publishedProducts = remember(products) { products.filter { it.publicProductEnabled } }

    fun copyText(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        onMessage("$label copied.")
    }

    fun shareText(label: String, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Share $label"))
    }

    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Public Profile & QR Pages", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    if (isOwner) "Owner-only controls for public QR landing pages"
                    else "Only the Business Owner can modify public pages",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isOwner) {
                Button(
                    enabled = !isBusy,
                    modifier = Modifier.testTag("save_public_profile_button"),
                    onClick = {
                        onSave(draft, false) { newPubId ->
                            draft = draft.copy(publicBusinessId = newPubId)
                        }
                    }
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save")
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Live QR & Public Link card
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Public Business Profile", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    if (draft.publicProfileEnabled) "Enabled — anyone with the QR link can view selected public fields."
                                    else "Disabled — public visitors see an unavailable message.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = draft.publicProfileEnabled,
                                enabled = isOwner,
                                onCheckedChange = { draft = draft.copy(publicProfileEnabled = it) }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (qrBitmap != null) {
                                Image(
                                    bitmap = qrBitmap.asImageBitmap(),
                                    contentDescription = "Business Public QR Code",
                                    modifier = Modifier
                                        .size(96.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color.White)
                                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                                        .padding(4.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Stable QR Link", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    publicBusinessUrl.ifBlank { "Save once to generate a unique public ID." },
                                    fontFamily = JetBrainsMono,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (draft.publicBaseDomain.isBlank()) {
                                    Text(
                                        "Add your hosted HTTPS domain below so external browsers can open this page directly.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showBusinessPreview = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Preview")
                            }
                            OutlinedButton(
                                enabled = publicBusinessUrl.isNotBlank(),
                                onClick = { copyText("Business Public URL", publicBusinessUrl) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Copy")
                            }
                            OutlinedButton(
                                enabled = publicBusinessUrl.isNotBlank(),
                                onClick = { shareText("Business QR Link", publicBusinessUrl) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Share")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                enabled = qrBitmap != null,
                                onClick = {
                                    qrBitmap?.let { BarcodeEngine.shareBitmapPng(context, it, "business_profile_qr.png") }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("PNG")
                            }
                            OutlinedButton(
                                enabled = qrBitmap != null,
                                onClick = {
                                    qrBitmap?.let {
                                        val file = InvoicePdfEngine.generateQrOrBarcodePdf(
                                            context, draft.name.ifBlank { "Business QR" }, publicBusinessUrl, it, "business_profile_qr.pdf"
                                        )
                                        PdfEngine.sharePdf(context, file)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("PDF")
                            }
                            if (isOwner) {
                                OutlinedButton(
                                    onClick = { confirmRegenerate = true },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("New ID")
                                }
                            }
                        }
                    }
                }
            }

            // 2. Hosting Domain & Branding
            item {
                SectionCard("Domain, Logo & Brand Colors") {
                    OutlinedTextField(
                        value = draft.publicBaseDomain,
                        onValueChange = { draft = draft.copy(publicBaseDomain = it.trim()) },
                        enabled = isOwner,
                        label = { Text("Hosted HTTPS Domain (e.g. https://your-site.web.app)") },
                        supportingText = { Text("Host the included web-public/ folder on Firebase Hosting, Cloudflare Pages, Netlify, or Vercel.") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BusinessLogoAvatar(draft.logoDataUrl, draft.name, size = 50.dp)
                        if (isOwner) {
                            OutlinedButton(onClick = {
                                logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }) {
                                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (draft.logoDataUrl.isBlank()) "Upload Logo" else "Replace Logo")
                            }
                            if (draft.logoDataUrl.isNotBlank()) {
                                IconButton(onClick = { draft = draft.copy(logoDataUrl = "") }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Remove logo")
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = draft.tagline,
                        onValueChange = { draft = draft.copy(tagline = it.take(160)) },
                        enabled = isOwner,
                        label = { Text("Business Tagline") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draft.description,
                        onValueChange = { draft = draft.copy(description = it.take(600)) },
                        enabled = isOwner,
                        label = { Text("Public Description") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val cfg = draft.publicPageConfig
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HexField("Primary HEX", cfg.primaryHex, isOwner, Modifier.weight(1f)) {
                            draft = draft.copy(publicPageConfig = cfg.copy(primaryHex = it))
                        }
                        HexField("Accent HEX", cfg.accentHex, isOwner, Modifier.weight(1f)) {
                            draft = draft.copy(publicPageConfig = cfg.copy(accentHex = it))
                        }
                    }
                }
            }

            // 3. Contact, Social & WhatsApp Default Message
            item {
                val cfg = draft.publicPageConfig
                SectionCard("Contact, Social & WhatsApp Links") {
                    OutlinedTextField(value = draft.phone, onValueChange = { draft = draft.copy(phone = it) }, enabled = isOwner, label = { Text("Phone Number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = draft.whatsapp, onValueChange = { draft = draft.copy(whatsapp = it) }, enabled = isOwner, label = { Text("WhatsApp Number (with country code)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = cfg.whatsappDefaultMessage,
                        onValueChange = { draft = draft.copy(publicPageConfig = cfg.copy(whatsappDefaultMessage = it.take(300))) },
                        enabled = isOwner,
                        label = { Text("Default WhatsApp Message") },
                        placeholder = { Text("Hello! I would like to inquire about your products.") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(value = draft.email, onValueChange = { draft = draft.copy(email = it) }, enabled = isOwner, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = draft.address, onValueChange = { draft = draft.copy(address = it) }, enabled = isOwner, label = { Text("Address") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = draft.website, onValueChange = { draft = draft.copy(website = it) }, enabled = isOwner, label = { Text("Website URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = draft.facebookUrl, onValueChange = { draft = draft.copy(facebookUrl = it) }, enabled = isOwner, label = { Text("Facebook Page URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = draft.messengerUrl, onValueChange = { draft = draft.copy(messengerUrl = it) }, enabled = isOwner, label = { Text("Messenger URL (https://m.me/...)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = draft.instagramUrl, onValueChange = { draft = draft.copy(instagramUrl = it) }, enabled = isOwner, label = { Text("Instagram URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = draft.youtubeUrl, onValueChange = { draft = draft.copy(youtubeUrl = it) }, enabled = isOwner, label = { Text("YouTube URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = draft.tiktokUrl, onValueChange = { draft = draft.copy(tiktokUrl = it) }, enabled = isOwner, label = { Text("TikTok URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = draft.mapsUrl, onValueChange = { draft = draft.copy(mapsUrl = it) }, enabled = isOwner, label = { Text("Google Maps URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            }

            // 4. Visibility Toggles (Public Business Profile)
            item {
                val cfg = draft.publicPageConfig
                SectionCard("Visible Business Fields & Buttons") {
                    Text(
                        "Hidden fields are cleared from the public document so they are never exposed to visitors.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ToggleLine("Show Logo", cfg.showLogo, isOwner) { draft = draft.copy(publicPageConfig = cfg.copy(showLogo = it)) }
                    ToggleLine("Show Tagline", cfg.showTagline, isOwner) { draft = draft.copy(publicPageConfig = cfg.copy(showTagline = it)) }
                    ToggleLine("Show Description", cfg.showDescription, isOwner) { draft = draft.copy(publicPageConfig = cfg.copy(showDescription = it)) }
                    ToggleLine("Show Address", cfg.showAddress, isOwner) { draft = draft.copy(publicPageConfig = cfg.copy(showAddress = it)) }
                    ToggleLine("Call Button (Phone)", cfg.showPhone, isOwner) { draft = draft.copy(publicPageConfig = cfg.copy(showPhone = it)) }
                    ToggleLine("WhatsApp Button", cfg.showWhatsapp, isOwner) { draft = draft.copy(publicPageConfig = cfg.copy(showWhatsapp = it)) }
                    ToggleLine("Email Button", cfg.showEmail, isOwner) { draft = draft.copy(publicPageConfig = cfg.copy(showEmail = it)) }
                    ToggleLine("Website Button", cfg.showWebsite, isOwner) { draft = draft.copy(publicPageConfig = cfg.copy(showWebsite = it)) }
                    ToggleLine("Facebook Button", cfg.showFacebook, isOwner) { draft = draft.copy(publicPageConfig = cfg.copy(showFacebook = it)) }
                    ToggleLine("Messenger Button", cfg.showMessenger, isOwner) { draft = draft.copy(publicPageConfig = cfg.copy(showMessenger = it)) }
                    ToggleLine("Instagram Button", cfg.showInstagram, isOwner) { draft = draft.copy(publicPageConfig = cfg.copy(showInstagram = it)) }
                    ToggleLine("YouTube Button", cfg.showYoutube, isOwner) { draft = draft.copy(publicPageConfig = cfg.copy(showYoutube = it)) }
                    ToggleLine("TikTok Button", cfg.showTiktok, isOwner) { draft = draft.copy(publicPageConfig = cfg.copy(showTiktok = it)) }
                    ToggleLine("Google Maps Button", cfg.showMaps, isOwner) { draft = draft.copy(publicPageConfig = cfg.copy(showMaps = it)) }
                }
            }

            // 5. Public Product QR Pages Policy
            item {
                val cfg = draft.publicPageConfig
                SectionCard("Public Product QR Pages") {
                    ToggleLine(
                        "Enable Public Product Pages",
                        draft.publicProductsEnabled,
                        isOwner
                    ) { draft = draft.copy(publicProductsEnabled = it) }
                    Text(
                        "Cost prices, exact stock quantities, low-stock thresholds, and customer records are NEVER published.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider()
                    ToggleLine("Default: Show Selling Price", cfg.showProductPriceDefault, isOwner) {
                        draft = draft.copy(publicPageConfig = cfg.copy(showProductPriceDefault = it))
                    }
                    ToggleLine("Default: Show In Stock / Out of Stock", cfg.showProductAvailabilityDefault, isOwner) {
                        draft = draft.copy(publicPageConfig = cfg.copy(showProductAvailabilityDefault = it))
                    }
                    ToggleLine("Default: Show Batch Number", cfg.showProductBatchDefault, isOwner) {
                        draft = draft.copy(publicPageConfig = cfg.copy(showProductBatchDefault = it))
                    }
                    ToggleLine("Default: Show MFG Date", cfg.showProductMfgDefault, isOwner) {
                        draft = draft.copy(publicPageConfig = cfg.copy(showProductMfgDefault = it))
                    }
                    ToggleLine("Default: Show Expiry Date", cfg.showProductExpiryDefault, isOwner) {
                        draft = draft.copy(publicPageConfig = cfg.copy(showProductExpiryDefault = it))
                    }
                    if (isOwner) {
                        OutlinedButton(
                            onClick = onSyncAllProducts,
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sync ${publishedProducts.size} Published Product(s)")
                        }
                    }
                    if (publishedProducts.isNotEmpty()) {
                        Text("Published Products Preview:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        publishedProducts.take(5).forEach { p ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(p.name, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                TextButton(onClick = { showProductPreview = p }) { Text("Preview") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBusinessPreview) {
        BusinessProfileLandingDialog(
            business = draft,
            onDismiss = { showBusinessPreview = false },
            onMessage = onMessage
        )
    }

    showProductPreview?.let { prod ->
        ProductLandingPreviewDialog(
            business = draft,
            product = prod,
            onDismiss = { showProductPreview = null },
            onMessage = onMessage
        )
    }

    if (confirmRegenerate) {
        AlertDialog(
            onDismissRequest = { confirmRegenerate = false },
            title = { Text("Regenerate Business QR ID?") },
            text = {
                Text("This permanently disables your previous public QR URL. Any previously printed business profile QR codes will show as unavailable.")
            },
            confirmButton = {
                Button(onClick = {
                    confirmRegenerate = false
                    onSave(draft, true) { newPubId ->
                        draft = draft.copy(publicBusinessId = newPubId)
                    }
                }) { Text("Regenerate") }
            },
            dismissButton = { TextButton(onClick = { confirmRegenerate = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
private fun ToggleLine(label: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun HexField(label: String, value: String, enabled: Boolean, modifier: Modifier, onChange: (String) -> Unit) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(parseComposeColor(value, Color.Gray))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp))
        )
        OutlinedTextField(
            value = value,
            onValueChange = { onChange(it.trim().uppercase().take(7)) },
            enabled = enabled,
            label = { Text(label) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
            modifier = Modifier.weight(1f)
        )
    }
}
