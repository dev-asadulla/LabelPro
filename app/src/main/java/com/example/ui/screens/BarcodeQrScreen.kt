package com.example.ui.screens

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.BarcodeEngine
import com.example.core.CurrencyFormatter
import com.example.core.InvoicePdfEngine
import com.example.core.PdfEngine
import com.example.core.QrCodeCategory
import com.example.core.QrPayloadEngine
import com.example.data.model.BarcodeFormatType
import com.example.data.model.Business
import com.example.data.model.DynamicQrRecord
import com.example.data.model.Product
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.EmptyCatalogCard
import com.example.ui.components.StatusPill
import com.example.ui.components.decodeDataUrlBitmap
import com.example.ui.theme.Amber600
import com.example.ui.theme.Emerald600
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Sky500
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

@Composable
fun BarcodeQrScreen(
    business: Business,
    products: List<Product>,
    dynamicQrs: List<DynamicQrRecord>,
    onSaveDynamicQr: (DynamicQrRecord, (String) -> Unit) -> Unit,
    onDeleteDynamicQr: (String) -> Unit,
    onRecordDynamicQrScan: (String, String) -> Unit,
    onTrackGeneration: (Long, Long) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) } // 0 = Barcode, 1 = Static QR, 2 = Dynamic QR
    var format by remember { mutableStateOf(BarcodeFormatType.CODE_128) }
    var barcodeValue by remember {
        mutableStateOf(
            products.firstOrNull()?.barcode ?: BarcodeEngine.generateAutoBarcode(BarcodeFormatType.CODE_128)
        )
    }

    var qrCategory by remember { mutableStateOf(QrCodeCategory.COMBINED_PROFILE) }
    var selectedProductId by remember { mutableStateOf(products.firstOrNull()?.id ?: "") }
    val selectedProduct = remember(products, selectedProductId) {
        products.firstOrNull { it.id == selectedProductId } ?: products.firstOrNull()
    }
    var qrCustomInput by remember { mutableStateOf("") }
    var qrExtraNote by remember { mutableStateOf("") } // WhatsApp message or Email subject
    var qrSizePx by remember { mutableIntStateOf(640) }
    var fgHex by remember { mutableStateOf("#0EA5E9") }
    var ecLevel by remember { mutableStateOf(ErrorCorrectionLevel.M) }
    var includeLogo by remember { mutableStateOf(business.logoDataUrl.isNotBlank()) }

    var showScanner by remember { mutableStateOf(false) }
    var showProfileLanding by remember { mutableStateOf(false) }
    var scannedProduct by remember { mutableStateOf<Product?>(null) }
    var scannedDynamicQr by remember { mutableStateOf<DynamicQrRecord?>(null) }
    var showDynamicEditor by remember { mutableStateOf(false) }
    var editingDynamicQr by remember { mutableStateOf<DynamicQrRecord?>(null) }
    var previewDynamicQr by remember { mutableStateOf<DynamicQrRecord?>(null) }
    var dynamicBaseUrl by remember { mutableStateOf("") }

    val logoBitmap = remember(business.logoDataUrl, includeLogo) {
        if (includeLogo) decodeDataUrlBitmap(business.logoDataUrl) else null
    }
    val fgInt = remember(fgHex) {
        try { AndroidColor.parseColor(fgHex) } catch (_: Exception) { AndroidColor.BLACK }
    }

    val qrPayload = remember(qrCategory, business, selectedProduct, qrCustomInput, qrExtraNote) {
        QrPayloadEngine.buildPayload(
            category = qrCategory,
            business = business,
            product = selectedProduct,
            customInput = qrCustomInput,
            whatsAppMessage = qrExtraNote,
            emailSubject = qrExtraNote
        )
    }

    val barcodeLooksLikeUrl = remember(barcodeValue) {
        val lower = barcodeValue.trim().lowercase()
        lower.startsWith("http://") || lower.startsWith("https://") || lower.contains("www.")
    }
    val validationErr = remember(barcodeValue, format) { BarcodeEngine.validate(barcodeValue, format) }
    val barcodeBitmap = remember(barcodeValue, format, fgInt, validationErr) {
        if (validationErr == null) BarcodeEngine.renderBarcodeBitmap(barcodeValue, format, 760, 220, fgInt) else null
    }
    val qrBitmap = remember(qrPayload, qrSizePx, fgInt, ecLevel, logoBitmap) {
        if (qrPayload.isBlank()) null
        else BarcodeEngine.renderQrBitmap(qrPayload, qrSizePx, fgInt, AndroidColor.WHITE, ecLevel, logoBitmap)
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Barcode") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("QR Studio") })
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Dynamic (${dynamicQrs.size})") })
            }
        }

        if (tab == 2) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Dynamic QR Codes", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "Update destination targets anytime without reprinting the QR.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                modifier = Modifier.testTag("create_dynamic_qr_btn"),
                                onClick = { editingDynamicQr = null; showDynamicEditor = true }
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("New")
                            }
                        }
                        OutlinedTextField(
                            value = dynamicBaseUrl,
                            onValueChange = { dynamicBaseUrl = it },
                            label = { Text("Optional Public Redirect Domain (HTTPS)") },
                            placeholder = { Text("Leave blank for internal labelpro://qr link") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { showScanner = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Scan & Resolve QR")
                            }
                        }
                    }
                }
            }

            if (dynamicQrs.isEmpty()) {
                item {
                    EmptyCatalogCard(
                        "No Dynamic QR Codes Yet",
                        "Create a Dynamic QR code whose destination URL or message can be changed after printing."
                    )
                }
            } else {
                items(dynamicQrs, key = { it.id }) { rec ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(rec.label.ifBlank { "Untitled QR" }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        rec.targetContent,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                StatusPill("${rec.scanCount} scans", if (rec.active) Emerald600 else Amber600)
                            }
                            Text(
                                QrPayloadEngine.buildDynamicQrPayload(business.id, rec.id, dynamicBaseUrl),
                                fontFamily = JetBrainsMono,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = { previewDynamicQr = rec }) {
                                    Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("View / Export")
                                }
                                IconButton(onClick = { editingDynamicQr = rec; showDynamicEditor = true }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit Dynamic QR target")
                                }
                                IconButton(onClick = { onDeleteDynamicQr(rec.id) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Dynamic QR", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Product quick-pick strip for Barcode & Product Info QR
            if (products.isNotEmpty() && (tab == 0 || qrCategory == QrCodeCategory.PRODUCT_INFO)) {
                item {
                    Text("Load from Product", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        products.take(15).forEach { prod ->
                            FilterChip(
                                selected = selectedProduct?.id == prod.id,
                                onClick = {
                                    selectedProductId = prod.id
                                    format = BarcodeFormatType.fromRaw(prod.barcodeFormat)
                                    barcodeValue = prod.barcode.ifBlank { prod.sku }
                                },
                                label = { Text(prod.name, maxLines = 1) }
                            )
                        }
                    }
                }
            }

            // QR Category selector (all 12 types)
            if (tab == 1) {
                item {
                    Text("QR Code Type (12 Modes)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        QrCodeCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = qrCategory == cat,
                                onClick = {
                                    qrCategory = cat
                                    qrCustomInput = ""
                                    qrExtraNote = ""
                                },
                                label = { Text(cat.label) }
                            )
                        }
                    }
                }
            }

            // Preview card (always solid white for reliable scanning)
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shadowElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (tab == 0) {
                            if (barcodeBitmap != null) {
                                Image(
                                    bitmap = barcodeBitmap.asImageBitmap(),
                                    contentDescription = "Generated barcode",
                                    modifier = Modifier.fillMaxWidth().height(110.dp),
                                    contentScale = ContentScale.Fit
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    BarcodeEngine.normalizeForEncoding(barcodeValue, format),
                                    fontFamily = JetBrainsMono,
                                    color = Color(0xFF0F172A),
                                    style = MaterialTheme.typography.titleMedium
                                )
                            } else {
                                Text(validationErr ?: "Enter a valid barcode", color = MaterialTheme.colorScheme.error)
                            }
                        } else {
                            if (qrBitmap != null) {
                                Image(
                                    bitmap = qrBitmap.asImageBitmap(),
                                    contentDescription = "Generated QR code",
                                    modifier = Modifier.size(210.dp),
                                    contentScale = ContentScale.Fit
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    qrCategory.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color(0xFF0F172A),
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    qrPayload,
                                    fontFamily = JetBrainsMono,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF475569),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else {
                                Text(
                                    "Fill in the field below (or configure your Business Profile in Settings) to generate this QR code.",
                                    color = Color(0xFF475569),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }

            // Controls card
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (tab == 0) {
                            Text("Barcode Format", style = MaterialTheme.typography.titleSmall)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                BarcodeFormatType.entries.forEach { fmt ->
                                    FilterChip(
                                        selected = format == fmt,
                                        onClick = { format = fmt },
                                        label = { Text(fmt.label) }
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = barcodeValue,
                                onValueChange = { barcodeValue = it },
                                label = { Text("${format.label} Value (SKU / Product ID)") },
                                supportingText = { Text(validationErr ?: format.hint) },
                                isError = validationErr != null,
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (barcodeLooksLikeUrl) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Amber600.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, Amber600.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Default.Info, contentDescription = null, tint = Amber600, modifier = Modifier.size(18.dp))
                                        Text(
                                            "Barcodes are designed for SKUs and product IDs, not URLs. Switch to QR Studio for websites or social links.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                            Text(
                                BarcodeEngine.INTERNAL_IDENTIFIER_NOTE,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        barcodeValue = BarcodeEngine.generateAutoBarcode(format)
                                        onTrackGeneration(1L, 0L)
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Auto")
                                }
                                OutlinedButton(
                                    onClick = { showScanner = true },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Scan")
                                }
                            }
                        } else {
                            // Context-specific inputs for the 12 QR categories
                            when (qrCategory) {
                                QrCodeCategory.COMBINED_PROFILE -> {
                                    Text(
                                        "Combined Business Contact QR encodes your workspace profile card. Scanning inside LabelPro opens your clickable contact landing page (phone, WhatsApp, website, socials, maps).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedButton(
                                        onClick = { showProfileLanding = true },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Preview Business Card")
                                    }
                                }
                                QrCodeCategory.VCARD -> Text(
                                    "Uses your Business Profile fields (name, phone, WhatsApp, email, address, website). Edit them in Settings.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                QrCodeCategory.BUSINESS_PROFILE -> Text(
                                    "Plain-text summary of your business contact details readable by any phone camera.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                QrCodeCategory.PRODUCT_INFO -> Text(
                                    if (selectedProduct != null) "Selected: ${selectedProduct!!.name} (${selectedProduct!!.sku})"
                                    else "Add a product first or select one above.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                QrCodeCategory.WHATSAPP -> {
                                    OutlinedTextField(
                                        value = qrCustomInput,
                                        onValueChange = { qrCustomInput = it },
                                        label = { Text("WhatsApp Number (blank = ${business.whatsapp.ifBlank { business.phone.ifBlank { "profile" } }})") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = qrExtraNote,
                                        onValueChange = { qrExtraNote = it },
                                        label = { Text("Pre-filled Message (optional)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                QrCodeCategory.EMAIL -> {
                                    OutlinedTextField(
                                        value = qrCustomInput,
                                        onValueChange = { qrCustomInput = it },
                                        label = { Text("Email (blank = ${business.email.ifBlank { "profile" }})") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = qrExtraNote,
                                        onValueChange = { qrExtraNote = it },
                                        label = { Text("Subject (optional)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                else -> {
                                    OutlinedTextField(
                                        value = qrCustomInput,
                                        onValueChange = { qrCustomInput = it },
                                        label = { Text("${qrCategory.label} Input (blank uses profile)") },
                                        maxLines = if (qrCategory == QrCodeCategory.CUSTOM_TEXT) 3 else 1,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { showScanner = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Scan & Validate QR / Barcode")
                                }
                            }

                            Text("Export Resolution (px)", style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(256, 512, 640, 1024).forEach { sz ->
                                    FilterChip(
                                        selected = qrSizePx == sz,
                                        onClick = { qrSizePx = sz },
                                        label = { Text("${sz}px") }
                                    )
                                }
                            }

                            Text("Error Correction", style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(ErrorCorrectionLevel.L, ErrorCorrectionLevel.M, ErrorCorrectionLevel.Q, ErrorCorrectionLevel.H).forEach { lvl ->
                                    FilterChip(selected = ecLevel == lvl, onClick = { ecLevel = lvl }, label = { Text(lvl.name) })
                                }
                            }

                            if (business.logoDataUrl.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Embed Business Logo in QR", style = MaterialTheme.typography.bodyMedium)
                                    Switch(checked = includeLogo, onCheckedChange = { includeLogo = it })
                                }
                            }
                        }

                        Text("Foreground Ink Color", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf("#0EA5E9", "#38BDF8", "#000000", "#059669", "#7C3AED", "#DC2626").forEach { hex ->
                                val c = Color(AndroidColor.parseColor(hex))
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(c)
                                        .clickable { fgHex = hex }
                                        .padding(4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (fgHex == hex) {
                                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(Color.White))
                                    }
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                enabled = if (tab == 0) barcodeBitmap != null else qrBitmap != null,
                                onClick = {
                                    if (tab == 0 && barcodeBitmap != null) {
                                        BarcodeEngine.shareBitmapPng(context, barcodeBitmap, "barcode_${barcodeValue}.png")
                                        onTrackGeneration(1L, 0L)
                                    } else if (tab == 1 && qrBitmap != null) {
                                        BarcodeEngine.shareBitmapPng(context, qrBitmap, "labelpro_qr_${qrCategory.name.lowercase()}.png")
                                        onTrackGeneration(0L, 1L)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("PNG")
                            }
                            OutlinedButton(
                                enabled = if (tab == 0) validationErr == null else qrPayload.isNotBlank(),
                                onClick = {
                                    val svg = BarcodeEngine.generateSvg(
                                        value = if (tab == 0) barcodeValue else qrPayload,
                                        isQr = tab == 1,
                                        type = format,
                                        fgHex = fgHex,
                                        errorCorrection = ecLevel
                                    )
                                    if (svg != null) {
                                        BarcodeEngine.shareTextFile(
                                            context, svg,
                                            if (tab == 0) "barcode_${barcodeValue}.svg" else "labelpro_qr.svg",
                                            "image/svg+xml"
                                        )
                                        if (tab == 0) onTrackGeneration(1L, 0L) else onTrackGeneration(0L, 1L)
                                    } else {
                                        onMessage("Could not generate SVG for this value.")
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("SVG")
                            }
                            OutlinedButton(
                                enabled = if (tab == 0) barcodeBitmap != null else qrBitmap != null,
                                onClick = {
                                    val bmp = if (tab == 0) barcodeBitmap else qrBitmap
                                    if (bmp != null) {
                                        val pdf = InvoicePdfEngine.generateQrOrBarcodePdf(
                                            context = context,
                                            title = if (tab == 0) "${business.name} — ${format.label}" else "${business.name} — ${qrCategory.label} QR",
                                            subtitle = if (tab == 0) barcodeValue else qrPayload,
                                            bitmap = bmp,
                                            outputName = if (tab == 0) "barcode_${barcodeValue}.pdf" else "qr_${qrCategory.name.lowercase()}.pdf"
                                        )
                                        PdfEngine.sharePdf(context, pdf)
                                        if (tab == 0) onTrackGeneration(1L, 0L) else onTrackGeneration(0L, 1L)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("PDF")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showProfileLanding) {
        BusinessProfileLandingDialog(
            business = business,
            onDismiss = { showProfileLanding = false },
            onMessage = onMessage
        )
    }

    scannedProduct?.let { prod ->
        AlertDialog(
            onDismissRequest = { scannedProduct = null },
            title = { Text(prod.name, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("SKU: ${prod.sku}", fontFamily = JetBrainsMono)
                    Text("Barcode: ${prod.barcode} (${prod.barcodeFormat})", fontFamily = JetBrainsMono)
                    Text("Selling Price: ${CurrencyFormatter.format(prod.discountedPrice, business.currency)}", fontWeight = FontWeight.Bold)
                    Text("Stock on Hand: ${prod.stock} ${prod.unit}")
                    if (prod.batchNumber.isNotBlank()) Text("Batch: ${prod.batchNumber}")
                    if (prod.expiryDate.isNotBlank()) Text("Expiry: ${prod.expiryDate}")
                }
            },
            confirmButton = { TextButton(onClick = { scannedProduct = null }) { Text("Done") } }
        )
    }

    scannedDynamicQr?.let { rec ->
        AlertDialog(
            onDismissRequest = { scannedDynamicQr = null },
            title = { Text("Dynamic QR: ${rec.label}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Category: ${rec.category}")
                    Text("Destination:", style = MaterialTheme.typography.labelMedium)
                    Text(rec.targetContent, fontFamily = JetBrainsMono, color = Sky500)
                    Text("Total scans logged: ${rec.scanCount + 1}", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                val safe = QrPayloadEngine.normalizeSafeUrl(rec.targetContent)
                if (safe.isNotBlank() && (rec.targetContent.contains(".") || rec.targetContent.startsWith("http", true))) {
                    Button(onClick = {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safe)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (_: Exception) {
                            onMessage("No app available to open link.")
                        }
                        scannedDynamicQr = null
                    }) { Text("Open Link") }
                } else {
                    TextButton(onClick = { scannedDynamicQr = null }) { Text("Close") }
                }
            },
            dismissButton = { TextButton(onClick = { scannedDynamicQr = null }) { Text("Close") } }
        )
    }

    if (showDynamicEditor) {
        DynamicQrEditorDialog(
            initial = editingDynamicQr,
            onDismiss = { showDynamicEditor = false },
            onSave = { rec ->
                onSaveDynamicQr(rec) { showDynamicEditor = false }
            }
        )
    }

    previewDynamicQr?.let { rec ->
        val payload = QrPayloadEngine.buildDynamicQrPayload(business.id, rec.id, dynamicBaseUrl)
        val bmp = remember(payload, rec.fgHex, rec.sizePx) {
            val fg = try { AndroidColor.parseColor(rec.fgHex) } catch (_: Exception) { AndroidColor.BLACK }
            BarcodeEngine.renderQrBitmap(payload, rec.sizePx.toInt().coerceIn(256, 1024), fg, AndroidColor.WHITE, ErrorCorrectionLevel.M, logoBitmap)
        }
        AlertDialog(
            onDismissRequest = { previewDynamicQr = null },
            title = { Text(rec.label.ifBlank { "Dynamic QR" }) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (bmp != null) {
                        Image(bitmap = bmp.asImageBitmap(), contentDescription = "Dynamic QR", modifier = Modifier.size(200.dp))
                    }
                    Text(payload, fontFamily = JetBrainsMono, style = MaterialTheme.typography.labelSmall)
                    Text("Target: ${rec.targetContent}", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(enabled = bmp != null, onClick = {
                    bmp?.let {
                        val pdf = InvoicePdfEngine.generateQrOrBarcodePdf(context, rec.label, payload, it, "dynamic_qr_${rec.id}.pdf")
                        PdfEngine.sharePdf(context, pdf)
                        onTrackGeneration(0L, 1L)
                    }
                }) { Text("Share PDF") }
            },
            dismissButton = { TextButton(onClick = { previewDynamicQr = null }) { Text("Close") } }
        )
    }

    if (showScanner) {
        BarcodeScannerDialog(
            title = "Scan Barcode or QR Code",
            onCodeScanned = { code ->
                showScanner = false
                val bizId = QrPayloadEngine.parseInternalBusinessProfileId(code)
                val dynRef = QrPayloadEngine.parseDynamicQrReference(code)
                when {
                    bizId != null && bizId == business.id -> {
                        showProfileLanding = true
                    }
                    dynRef != null && dynRef.first == business.id -> {
                        val matched = dynamicQrs.firstOrNull { it.id == dynRef.second }
                        if (matched != null) {
                            onRecordDynamicQrScan(dynRef.first, dynRef.second)
                            scannedDynamicQr = matched
                        } else {
                            onMessage("Dynamic QR not found in this workspace.")
                        }
                    }
                    else -> {
                        val match = products.firstOrNull {
                            it.barcode.equals(code, ignoreCase = true) || it.sku.equals(code, ignoreCase = true)
                        }
                        if (match != null) {
                            selectedProductId = match.id
                            format = BarcodeFormatType.fromRaw(match.barcodeFormat)
                            barcodeValue = match.barcode
                            scannedProduct = match
                        } else {
                            barcodeValue = code
                            onMessage("Scanned: $code (no matching product in catalog)")
                        }
                    }
                }
            },
            onDismiss = { showScanner = false }
        )
    }
}

@Composable
private fun DynamicQrEditorDialog(
    initial: DynamicQrRecord?,
    onDismiss: () -> Unit,
    onSave: (DynamicQrRecord) -> Unit
) {
    var label by remember { mutableStateOf(initial?.label ?: "") }
    var target by remember { mutableStateOf(initial?.targetContent ?: "") }
    var category by remember { mutableStateOf(initial?.category ?: "WEBSITE") }
    var active by remember { mutableStateOf(initial?.active ?: true) }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Create Dynamic QR" else "Update Dynamic QR Target") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it; err = null },
                    label = { Text("QR Name / Label *") },
                    placeholder = { Text("e.g. Storefront Promo Menu") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = target,
                    onValueChange = { target = it; err = null },
                    label = { Text("Destination URL or Content *") },
                    placeholder = { Text("https://example.com/offer") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("WEBSITE", "WHATSAPP", "FACEBOOK", "INSTAGRAM", "YOUTUBE", "CUSTOM_TEXT").forEach { c ->
                        FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c) })
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Active")
                    Switch(checked = active, onCheckedChange = { active = it })
                }
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(onClick = {
                val urlCats = setOf("WEBSITE", "FACEBOOK", "INSTAGRAM", "YOUTUBE", "TIKTOK")
                val trimmedTarget = target.trim()
                val safeTarget = if (category in urlCats) QrPayloadEngine.normalizeSafeUrl(trimmedTarget) else trimmedTarget
                when {
                    label.isBlank() || trimmedTarget.isBlank() -> err = "Label and destination are required."
                    category in urlCats && safeTarget.isBlank() -> err = "Enter a valid http(s) URL."
                    else -> onSave(
                        (initial ?: DynamicQrRecord()).copy(
                            label = label.trim(),
                            category = category,
                            targetContent = safeTarget,
                            active = active
                        )
                    )
                }
            }) { Text(if (initial == null) "Create" else "Update") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
