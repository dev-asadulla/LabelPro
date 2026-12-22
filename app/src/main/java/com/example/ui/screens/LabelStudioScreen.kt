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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.core.BarcodeEngine
import com.example.core.LabelPrintItem
import com.example.core.PdfEngine
import com.example.core.PdfLayoutMode
import com.example.data.model.BarcodeFormatType
import com.example.data.model.Business
import com.example.data.model.LabelPresets
import com.example.data.model.LabelSizes
import com.example.data.model.LabelTemplate
import com.example.data.model.Product
import com.example.ui.components.LabelPreviewCard
import com.example.ui.components.decodeDataUrlBitmap

@Composable
fun LabelStudioScreen(
    business: Business,
    products: List<Product>,
    savedTemplates: List<LabelTemplate>,
    focusedProductId: String,
    initialModeTab: Int = 0,
    bulkPreselectedQuantities: Map<String, Int> = emptyMap(),
    onClearBulkPreselection: () -> Unit = {},
    onSaveTemplate: (LabelTemplate) -> Unit,
    onBatchGenerated: (Product, Long, String, Long, Long, String, String) -> Unit,
    onBulkBatchGenerated: (List<LabelPrintItem>, LabelTemplate, String, String) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var studioTab by remember { mutableIntStateOf(initialModeTab) }
    LaunchedEffect(initialModeTab, bulkPreselectedQuantities) {
        if (bulkPreselectedQuantities.isNotEmpty()) studioTab = 1
    }

    val initialProduct = remember(products, focusedProductId) {
        products.firstOrNull { it.id == focusedProductId }
            ?: products.firstOrNull()
            ?: Product(
                businessId = business.id,
                ownerId = business.ownerId,
                name = "Sample Product",
                sku = "LP-000001",
                barcode = BarcodeEngine.generateAutoBarcode(BarcodeFormatType.CODE_128, "LP-000001"),
                barcodeFormat = BarcodeFormatType.CODE_128.name,
                sellingPrice = 450.0,
                discountPercent = 10.0,
                batchNumber = "B202612-001",
                mfgDate = "2026-12-01",
                expiryDate = "2028-12-01"
            )
    }

    var selectedProduct by remember(initialProduct.id) { mutableStateOf(initialProduct) }
    var template by remember(business.id) {
        mutableStateOf(
            LabelTemplate(
                businessId = business.id,
                ownerId = business.ownerId,
                memberUids = business.memberUids,
                name = "Classic White",
                widthMm = business.defaultLabelWidthMm.coerceIn(15L, 210L),
                heightMm = business.defaultLabelHeightMm.coerceIn(10L, 297L),
                stylePreset = LabelPresets.resolve(business.defaultTemplate).id,
                showBusinessName = business.showBusinessInfoOnLabels,
                showLogo = true,
                showSku = true,
                showPrice = true,
                showDiscount = true,
                showBarcode = true,
                showQr = true,
                codeMode = "BOTH"
            )
        )
    }
    var widthInput by remember(business.id) { mutableStateOf(template.widthMm.toString()) }
    var heightInput by remember(business.id) { mutableStateOf(template.heightMm.toString()) }
    var layoutMode by remember { mutableStateOf(PdfLayoutMode.A4_GRID) }
    var printQty by remember { mutableIntStateOf(6) }
    var printQtyInput by remember { mutableStateOf("6") }

    fun exportOrPrint(isPrint: Boolean) {
        val safeW = (widthInput.toLongOrNull() ?: template.widthMm).coerceIn(15L, 210L)
        val safeH = (heightInput.toLongOrNull() ?: template.heightMm).coerceIn(10L, 297L)
        val safeQty = (printQtyInput.toIntOrNull() ?: printQty).coerceIn(1, 500)
        val safeTemplate = template.copy(widthMm = safeW, heightMm = safeH)
        template = safeTemplate
        widthInput = safeW.toString()
        heightInput = safeH.toString()
        printQty = safeQty
        printQtyInput = safeQty.toString()

        val fileName = "labelpro_${selectedProduct.sku}_${System.currentTimeMillis()}.pdf"
        val logoBmp = decodeDataUrlBitmap(business.logoDataUrl)
        val pdfFile = PdfEngine.generateLabelPdf(
            context = context,
            business = business,
            template = safeTemplate,
            items = listOf(LabelPrintItem(selectedProduct, safeQty)),
            layoutMode = layoutMode,
            businessLogo = logoBmp,
            outputName = fileName
        )
        onBatchGenerated(
            selectedProduct,
            safeQty.toLong(),
            safeTemplate.name,
            safeTemplate.widthMm,
            safeTemplate.heightMm,
            layoutMode.name,
            fileName
        )
        if (isPrint) PdfEngine.printPdf(context, pdfFile, "LabelPro - ${selectedProduct.name}")
        else PdfEngine.sharePdf(context, pdfFile)
        onMessage("$printQty label(s) exported (${layoutMode.label}, ${template.widthMm}×${template.heightMm}mm). Stock unchanged.")
    }

    Column {
        TabRow(selectedTabIndex = studioTab) {
            Tab(selected = studioTab == 0, onClick = { studioTab = 0 }, text = { Text("Single Designer") })
            Tab(selected = studioTab == 1, onClick = { studioTab = 1 }, text = { Text("Bulk Generator") })
        }

        if (studioTab == 1) {
            BulkLabelsScreen(
                business = business,
                products = products,
                savedTemplates = savedTemplates,
                activeTemplate = template,
                preselectedQuantities = bulkPreselectedQuantities,
                onClearPreselection = onClearBulkPreselection,
                onUpdateTemplate = { template = it },
                onBulkBatchGenerated = onBulkBatchGenerated,
                onMessage = onMessage
            )
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Real-time Exact Preview
                item {
                    Text("Live Preview (${template.widthMm}×${template.heightMm} mm • Matches PDF)", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    LabelPreviewCard(
                        business = business,
                        product = selectedProduct,
                        template = template
                    )
                }

                // Export & Print Actions
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { exportOrPrint(isPrint = false) },
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export PDF")
                        }
                        OutlinedButton(
                            onClick = { exportOrPrint(isPrint = true) },
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Print")
                        }
                    }
                }

                // Product picker
                if (products.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            products.forEach { prod ->
                                FilterChip(
                                    selected = selectedProduct.id == prod.id,
                                    onClick = { selectedProduct = prod },
                                    label = { Text(prod.name) }
                                )
                            }
                        }
                    }
                }

                // 15 Style Presets & Saved Templates
                item {
                    LabelDesignerCard("Style Presets (15 Styles)", initiallyExpanded = true) {
                        LabelPresetPickerRow(
                            selectedPresetId = template.stylePreset,
                            onSelectPreset = { id ->
                                val spec = LabelPresets.resolve(id)
                                template = template.copy(
                                    stylePreset = spec.id,
                                    name = spec.displayName,
                                    bgHex = "",
                                    textHex = "",
                                    secondaryTextHex = "",
                                    accentHex = "",
                                    borderHex = "",
                                    barcodeBgHex = "",
                                    qrBgHex = ""
                                )
                            }
                        )
                        if (savedTemplates.isNotEmpty()) {
                            Text("Saved Templates", style = MaterialTheme.typography.labelMedium)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                savedTemplates.forEach { tpl ->
                                    FilterChip(
                                        selected = template.id == tpl.id && template.id.isNotBlank(),
                                        onClick = { template = tpl },
                                        label = { Text(tpl.name) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Paper & Dimensions
                item {
                    LabelDesignerCard("Label Dimensions & Print Mode", initiallyExpanded = false) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PdfLayoutMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = layoutMode == mode,
                                    onClick = { layoutMode = mode },
                                    label = { Text(mode.label) }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            LabelSizes.standardMm.forEach { (w, h) ->
                                FilterChip(
                                    selected = template.widthMm == w && template.heightMm == h,
                                    onClick = {
                                        template = template.copy(widthMm = w, heightMm = h)
                                        widthInput = w.toString()
                                        heightInput = h.toString()
                                    },
                                    label = { Text("${w}×${h}mm") }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = widthInput,
                                onValueChange = { raw ->
                                    val digits = raw.filter(Char::isDigit).take(3)
                                    widthInput = digits
                                    digits.toLongOrNull()?.let { parsed ->
                                        if (parsed in 15L..210L) {
                                            template = template.copy(widthMm = parsed)
                                        }
                                    }
                                },
                                label = { Text("Width mm") },
                                placeholder = { Text("15–210") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = heightInput,
                                onValueChange = { raw ->
                                    val digits = raw.filter(Char::isDigit).take(3)
                                    heightInput = digits
                                    digits.toLongOrNull()?.let { parsed ->
                                        if (parsed in 10L..297L) {
                                            template = template.copy(heightMm = parsed)
                                        }
                                    }
                                },
                                label = { Text("Height mm") },
                                placeholder = { Text("10–297") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = printQtyInput,
                                onValueChange = { raw ->
                                    val digits = raw.filter(Char::isDigit).take(3)
                                    printQtyInput = digits
                                    digits.toIntOrNull()?.let { parsed ->
                                        printQty = parsed.coerceIn(1, 500)
                                    }
                                },
                                label = { Text("Copies") },
                                placeholder = { Text("1–500") },
                                singleLine = true,
                                modifier = Modifier.weight(0.8f)
                            )
                        }
                    }
                }

                // Barcode & QR Placement
                item {
                    LabelDesignerCard("Barcode & QR Placement", initiallyExpanded = false) {
                        LabelPlacementControls(template = template, onChange = { template = it })
                    }
                }

                // Margins, Padding & Spacing
                item {
                    LabelDesignerCard("Margins, Padding & Spacing", initiallyExpanded = false) {
                        LabelMarginControls(template = template, onChange = { template = it })
                    }
                }

                // Custom Color System
                item {
                    LabelDesignerCard("Custom Colors & HEX Picker", initiallyExpanded = false) {
                        LabelColorControls(template = template, onChange = { template = it })
                    }
                }

                // Footer & Visible Elements
                item {
                    LabelDesignerCard("Content & Footer Alignment", initiallyExpanded = false) {
                        LabelFooterControls(template = template, onChange = { template = it })
                        ToggleRow("Business Name", template.showBusinessName) { template = template.copy(showBusinessName = it) }
                        ToggleRow("Business Logo", template.showLogo) { template = template.copy(showLogo = it) }
                        ToggleRow("SKU Code", template.showSku) { template = template.copy(showSku = it) }
                        ToggleRow("Selling Price", template.showPrice) { template = template.copy(showPrice = it) }
                        ToggleRow("Discount Badge", template.showDiscount) { template = template.copy(showDiscount = it) }
                        ToggleRow("Batch Number", template.showBatch) { template = template.copy(showBatch = it) }
                        ToggleRow("MFG Date", template.showMfgDate) { template = template.copy(showMfgDate = it) }
                        ToggleRow("Expiry Date", template.showExpiryDate) { template = template.copy(showExpiryDate = it) }
                    }
                }

                // Save Template
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = template.name,
                                onValueChange = { template = template.copy(name = it) },
                                label = { Text("Template Name") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(onClick = { onSaveTemplate(template) }) {
                                Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Save")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
