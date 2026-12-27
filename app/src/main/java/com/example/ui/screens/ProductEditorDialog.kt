package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.BarcodeEngine
import com.example.data.model.BarcodeFormatType
import com.example.data.model.Business
import com.example.data.model.Product
import com.example.ui.components.BusinessLogoAvatar
import com.example.ui.components.encodeLogoUriToDataUrl

@Composable
fun ProductEditorDialog(
    business: Business,
    existingProducts: List<Product>,
    initial: Product?,
    onDismiss: () -> Unit,
    onSave: (Product) -> Unit
) {
    val context = LocalContext.current
    val otherProducts = remember(existingProducts, initial?.id) {
        existingProducts.filter { it.id != initial?.id }
    }
    val existingSkus = remember(otherProducts) { otherProducts.map { it.sku.trim().uppercase() }.toSet() }
    val existingBarcodes = remember(otherProducts) { otherProducts.map { it.barcode.trim().uppercase() }.toSet() }
    val existingBatches = remember(otherProducts) { otherProducts.mapNotNull { it.batchNumber.takeIf(String::isNotBlank) }.toSet() }

    // Essential fields (always visible)
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var sellingPrice by remember {
        mutableStateOf(
            if (initial != null && initial.sellingPrice > 0.0) initial.sellingPrice.toString()
            else initial?.sellingPrice?.takeIf { it > 0 }?.toString() ?: ""
        )
    }
    var stock by remember { mutableStateOf(if (initial != null) initial.stock.toString() else "0") }

    // Optional / Advanced fields
    var showAdvanced by remember { mutableStateOf(initial != null) }
    var secBasicOpen by remember { mutableStateOf(true) }
    var secPricingOpen by remember { mutableStateOf(true) }
    var secIdOpen by remember { mutableStateOf(false) }
    var secInvOpen by remember { mutableStateOf(false) }
    var secMoreOpen by remember { mutableStateOf(false) }

    var sku by remember { mutableStateOf(initial?.sku ?: "") }
    var category by remember { mutableStateOf(initial?.category ?: "General") }
    var brand by remember { mutableStateOf(initial?.brand ?: "") }
    var imageDataUrl by remember { mutableStateOf(initial?.imageDataUrl ?: "") }
    var purchasePrice by remember { mutableStateOf(if (initial != null && initial.purchasePrice > 0.0) initial.purchasePrice.toString() else "") }
    var discount by remember { mutableStateOf(if (initial != null && initial.discountPercent > 0.0) initial.discountPercent.toString() else "") }

    // Simple Barcode dropdown: "Automatic" (default Code 128) or specific format / manual
    var autoBarcode by remember { mutableStateOf(initial?.isAutoBarcode ?: true) }
    var format by remember { mutableStateOf(BarcodeFormatType.fromRaw(initial?.barcodeFormat ?: BarcodeFormatType.CODE_128.name)) }
    var manualBarcode by remember { mutableStateOf(initial?.barcode ?: "") }
    var barcodeMenuOpen by remember { mutableStateOf(false) }
    var showBarcodeHelp by remember { mutableStateOf(false) }

    var unit by remember { mutableStateOf(initial?.unit ?: "pcs") }
    var threshold by remember { mutableStateOf(initial?.lowStockThreshold?.toString() ?: "10") }
    var batch by remember { mutableStateOf(initial?.batchNumber ?: "") }
    var mfg by remember { mutableStateOf(initial?.mfgDate ?: "") }
    var exp by remember { mutableStateOf(initial?.expiryDate ?: "") }
    var description by remember { mutableStateOf(initial?.description ?: "") }
    var variantsText by remember { mutableStateOf(initial?.variants?.joinToString(", ") ?: "") }
    var secPublicOpen by remember { mutableStateOf(initial?.publicProductEnabled == true) }
    var publicProductEnabled by remember { mutableStateOf(initial?.publicProductEnabled ?: false) }
    var publishPrice by remember { mutableStateOf(initial?.publishPrice ?: business.publicPageConfig.showProductPriceDefault) }
    var publishAvailability by remember { mutableStateOf(initial?.publishAvailability ?: business.publicPageConfig.showProductAvailabilityDefault) }
    var publishBatch by remember { mutableStateOf(initial?.publishBatch ?: business.publicPageConfig.showProductBatchDefault) }
    var publishMfgDate by remember { mutableStateOf(initial?.publishMfgDate ?: business.publicPageConfig.showProductMfgDefault) }
    var publishExpiryDate by remember { mutableStateOf(initial?.publishExpiryDate ?: business.publicPageConfig.showProductExpiryDefault) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            encodeLogoUriToDataUrl(context, uri)?.let { imageDataUrl = it }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initial == null) "Add Product" else "Edit Product",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Essential Quick Add Fields — only Name & Selling Price required!
                Text(
                    "Only Product Name and Selling Price are required. SKU and barcode are generated automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorMsg = null },
                    label = { Text("Product Name *") },
                    placeholder = { Text("e.g. Organic Green Tea") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("product_name_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sellingPrice,
                        onValueChange = { sellingPrice = it; errorMsg = null },
                        label = { Text("Selling Price (${business.currency}) *") },
                        placeholder = { Text("0.00") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1.2f).testTag("product_price_input")
                    )
                    OutlinedTextField(
                        value = stock,
                        onValueChange = { stock = it.filter(Char::isDigit) },
                        label = { Text("Quantity") },
                        placeholder = { Text("0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.8f).testTag("product_qty_input")
                    )
                }

                // Simple one-control Barcode selector visible right below essentials
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { barcodeMenuOpen = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (autoBarcode && format == BarcodeFormatType.CODE_128) "Barcode: Automatic (Code 128)"
                            else if (autoBarcode) "Barcode: Auto (${format.label})"
                            else "Barcode: Manual (${format.label})",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    DropdownMenu(
                        expanded = barcodeMenuOpen,
                        onDismissRequest = { barcodeMenuOpen = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Automatic (Code 128 — Recommended)") },
                            onClick = {
                                autoBarcode = true
                                format = BarcodeFormatType.CODE_128
                                barcodeMenuOpen = false
                            }
                        )
                        BarcodeFormatType.entries.filter { it != BarcodeFormatType.CODE_128 }.forEach { fmt ->
                            DropdownMenuItem(
                                text = { Text("Auto (${fmt.label} — ${fmt.hint})") },
                                onClick = {
                                    autoBarcode = true
                                    format = fmt
                                    barcodeMenuOpen = false
                                    showAdvanced = true
                                    secIdOpen = true
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Enter Barcode Manually...") },
                            onClick = {
                                autoBarcode = false
                                barcodeMenuOpen = false
                                showAdvanced = true
                                secIdOpen = true
                            }
                        )
                    }
                }

                HorizontalDivider()

                // Toggle: Advanced Product Details (hidden by default for new products)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAdvanced = !showAdvanced }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Advanced Product Details", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            "SKU, cost price, category, image, dates, custom barcode",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = showAdvanced, onCheckedChange = { showAdvanced = it })
                }

                AnimatedVisibility(visible = showAdvanced) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // A. Basic Information
                        CollapsibleSection("A. Basic Information", secBasicOpen, { secBasicOpen = !secBasicOpen }) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = category,
                                    onValueChange = { category = it },
                                    label = { Text("Category") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = brand,
                                    onValueChange = { brand = it },
                                    label = { Text("Brand") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                BusinessLogoAvatar(imageDataUrl, name.ifBlank { "P" }, size = 44.dp)
                                OutlinedButton(onClick = {
                                    imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }) {
                                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (imageDataUrl.isBlank()) "Product Image" else "Replace Image")
                                }
                                if (imageDataUrl.isNotBlank()) {
                                    IconButton(onClick = { imageDataUrl = "" }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Remove image")
                                    }
                                }
                            }
                        }

                        // B. Pricing
                        CollapsibleSection("B. Pricing", secPricingOpen, { secPricingOpen = !secPricingOpen }) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = purchasePrice,
                                    onValueChange = { purchasePrice = it },
                                    label = { Text("Cost Price (optional)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = discount,
                                    onValueChange = { discount = it },
                                    label = { Text("Discount %") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier.weight(0.8f)
                                )
                            }
                            Text(
                                "Cost Price is optional and used only for internal profit calculations. Selling Price is printed on labels.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // C. Product Identification
                        CollapsibleSection("C. Product Identification", secIdOpen, { secIdOpen = !secIdOpen }) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = sku,
                                    onValueChange = { sku = it; errorMsg = null },
                                    label = { Text("SKU (blank = auto LP-000001)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { sku = BarcodeEngine.generateUniqueSku(existingSkus) }) {
                                    Text("Auto")
                                }
                            }
                            if (!autoBarcode) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = manualBarcode,
                                        onValueChange = { manualBarcode = it; errorMsg = null },
                                        label = { Text("${format.label} Barcode") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = {
                                        manualBarcode = BarcodeEngine.generateUniqueBarcode(format, sku, existingBarcodes)
                                    }) { Text("Gen") }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(4.dp))
                                TextButton(onClick = { showBarcodeHelp = !showBarcodeHelp }) {
                                    Text(if (showBarcodeHelp) "Hide barcode guide" else "Which barcode type should I use?")
                                }
                            }
                            AnimatedVisibility(visible = showBarcodeHelp) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        BarcodeFormatType.entries.forEach { f ->
                                            Text(BarcodeEngine.formatExplanation(f), style = MaterialTheme.typography.labelSmall)
                                        }
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            BarcodeEngine.INTERNAL_IDENTIFIER_NOTE,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }

                        // D. Inventory & Dates
                        CollapsibleSection("D. Inventory & Dates", secInvOpen, { secInvOpen = !secInvOpen }) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = unit,
                                    onValueChange = { unit = it },
                                    label = { Text("Unit") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = threshold,
                                    onValueChange = { threshold = it.filter(Char::isDigit) },
                                    label = { Text("Low Stock Alert") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = batch,
                                    onValueChange = { batch = it },
                                    label = { Text("Batch # (optional)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { batch = BarcodeEngine.generateBatchNumber(existingBatches) }) {
                                    Text("Auto")
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = mfg,
                                    onValueChange = { mfg = it },
                                    label = { Text("MFG Date") },
                                    placeholder = { Text("YYYY-MM-DD") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = exp,
                                    onValueChange = { exp = it },
                                    label = { Text("Expiry Date") },
                                    placeholder = { Text("YYYY-MM-DD") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // E. Additional Information
                        CollapsibleSection("E. Additional Information", secMoreOpen, { secMoreOpen = !secMoreOpen }) {
                            OutlinedTextField(
                                value = variantsText,
                                onValueChange = { variantsText = it },
                                label = { Text("Variants (comma-separated, optional)") },
                                placeholder = { Text("e.g. Small, Medium, Large") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = description,
                                onValueChange = { description = it },
                                label = { Text("Description (optional)") },
                                maxLines = 3,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        // F. Public Product QR Page
                        CollapsibleSection("F. Public Product QR Page", secPublicOpen, { secPublicOpen = !secPublicOpen }) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Publish Product QR Landing Page", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        if (business.publicProductsEnabled) "Cost price & exact stock count are never shared."
                                        else "Enable Public Product Pages in Settings to make live.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(checked = publicProductEnabled, onCheckedChange = { publicProductEnabled = it })
                            }
                            if (publicProductEnabled) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Show Selling Price", style = MaterialTheme.typography.bodySmall)
                                    Switch(checked = publishPrice, onCheckedChange = { publishPrice = it })
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Show Availability (In/Out of Stock)", style = MaterialTheme.typography.bodySmall)
                                    Switch(checked = publishAvailability, onCheckedChange = { publishAvailability = it })
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Show Batch Number", style = MaterialTheme.typography.bodySmall)
                                    Switch(checked = publishBatch, onCheckedChange = { publishBatch = it })
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Show MFG Date", style = MaterialTheme.typography.bodySmall)
                                    Switch(checked = publishMfgDate, onCheckedChange = { publishMfgDate = it })
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("Show Expiry Date", style = MaterialTheme.typography.bodySmall)
                                    Switch(checked = publishExpiryDate, onCheckedChange = { publishExpiryDate = it })
                                }
                                if (initial?.publicProductId?.isNotBlank() == true) {
                                    Text(
                                        "Public ID: ${initial.publicProductId}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }

                errorMsg?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                modifier = Modifier.testTag("save_product_button"),
                onClick = {
                    val trimmedName = name.trim()
                    val parsedPrice = sellingPrice.trim().toDoubleOrNull()
                    if (trimmedName.isEmpty()) {
                        errorMsg = "Please enter a product name."
                        return@Button
                    }
                    if (parsedPrice == null || parsedPrice < 0.0) {
                        errorMsg = "Please enter a valid selling price."
                        return@Button
                    }

                    val finalSku = if (sku.trim().isNotEmpty()) sku.trim()
                    else BarcodeEngine.generateUniqueSku(existingSkus)

                    if (finalSku.uppercase() in existingSkus) {
                        errorMsg = "SKU '$finalSku' is already used by another product in this workspace."
                        return@Button
                    }

                    val finalBarcode: String
                    if (autoBarcode && (initial == null || manualBarcode.isBlank() || initial.barcodeFormat != format.name)) {
                        finalBarcode = BarcodeEngine.generateUniqueBarcode(format, finalSku, existingBarcodes)
                    } else if (autoBarcode && initial != null && manualBarcode.isNotBlank()) {
                        // Preserve existing barcode when editing without changing format
                        finalBarcode = initial.barcode
                    } else {
                        val valErr = BarcodeEngine.validate(manualBarcode, format)
                        if (valErr != null) {
                            errorMsg = valErr
                            return@Button
                        }
                        val norm = BarcodeEngine.normalizeForEncoding(manualBarcode, format)
                        if (norm.uppercase() in existingBarcodes) {
                            errorMsg = "Barcode '$norm' is already assigned to another product."
                            return@Button
                        }
                        finalBarcode = norm
                    }

                    onSave(
                        Product(
                            id = initial?.id ?: "",
                            businessId = business.id,
                            ownerId = business.ownerId,
                            memberUids = business.memberUids,
                            name = trimmedName,
                            sku = finalSku,
                            productCode = finalSku,
                            category = category.trim().ifBlank { "General" },
                            brand = brand.trim(),
                            description = description.trim(),
                            imageDataUrl = imageDataUrl,
                            barcode = finalBarcode,
                            barcodeFormat = format.name,
                            isAutoBarcode = autoBarcode,
                            qrPayload = "$finalSku | $trimmedName | $finalBarcode",
                            purchasePrice = purchasePrice.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                            sellingPrice = parsedPrice,
                            discountPercent = (discount.trim().toDoubleOrNull() ?: 0.0).coerceIn(0.0, 100.0),
                            stock = (stock.trim().toLongOrNull() ?: 0L).coerceAtLeast(0L),
                            lowStockThreshold = (threshold.trim().toLongOrNull() ?: 10L).coerceAtLeast(0L),
                            unit = unit.trim().ifBlank { "pcs" },
                            batchNumber = batch.trim(),
                            mfgDate = mfg.trim(),
                            expiryDate = exp.trim(),
                            variants = variantsText.split(",").map { it.trim() }.filter { it.isNotBlank() }.distinct(),
                            publicProductEnabled = publicProductEnabled,
                            publicProductId = initial?.publicProductId.orEmpty(),
                            publishPrice = publishPrice,
                            publishAvailability = publishAvailability,
                            publishBatch = publishBatch,
                            publishMfgDate = publishMfgDate,
                            publishExpiryDate = publishExpiryDate
                        )
                    )
                }
            ) {
                Text(if (initial == null) "Save Product" else "Update")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun CollapsibleSection(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                    modifier = Modifier.size(18.dp)
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    content()
                }
            }
        }
    }
}
