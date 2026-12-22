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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.CurrencyFormatter
import com.example.core.LabelPrintItem
import com.example.core.PdfEngine
import com.example.core.PdfLayoutMode
import com.example.data.model.Business
import com.example.data.model.LabelSizes
import com.example.data.model.LabelTemplate
import com.example.data.model.Product
import com.example.ui.components.EmptyCatalogCard
import com.example.ui.components.LabelPreviewCard
import com.example.ui.components.decodeDataUrlBitmap
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Sky500

@Composable
fun BulkLabelsScreen(
    business: Business,
    products: List<Product>,
    savedTemplates: List<LabelTemplate>,
    activeTemplate: LabelTemplate,
    preselectedQuantities: Map<String, Int>,
    onClearPreselection: () -> Unit,
    onUpdateTemplate: (LabelTemplate) -> Unit,
    onBulkBatchGenerated: (List<LabelPrintItem>, LabelTemplate, String, String) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var selectedBrand by remember { mutableStateOf("All") }
    var layoutMode by remember { mutableStateOf(PdfLayoutMode.A4_GRID) }
    var separatePdfs by remember { mutableStateOf(false) }
    var showPreviewDialog by remember { mutableStateOf(false) }

    val quantities = remember { mutableStateMapOf<String, Int>() }
    val qtyTexts = remember { mutableStateMapOf<String, String>() }
    val selectedIds = remember { mutableStateMapOf<String, Boolean>() }

    // Apply preselected quantities when duplicating a previous bulk batch
    LaunchedEffect(preselectedQuantities) {
        if (preselectedQuantities.isNotEmpty()) {
            selectedIds.clear()
            preselectedQuantities.forEach { (id, qty) ->
                if (products.any { it.id == id }) {
                    val safe = qty.coerceIn(1, 500)
                    selectedIds[id] = true
                    quantities[id] = safe
                    qtyTexts[id] = safe.toString()
                }
            }
            onClearPreselection()
        }
    }

    val categories = remember(products) {
        listOf("All") + products.map { it.category.ifBlank { "General" } }.distinct().sorted()
    }
    val brands = remember(products) {
        listOf("All") + products.mapNotNull { it.brand.takeIf(String::isNotBlank) }.distinct().sorted()
    }

    val filtered = remember(products, search, selectedCategory, selectedBrand) {
        products.filter { p ->
            val q = search.trim().lowercase()
            val matchQ = q.isEmpty() ||
                p.name.lowercase().contains(q) ||
                p.sku.lowercase().contains(q) ||
                p.barcode.lowercase().contains(q)
            val matchCat = selectedCategory == "All" || p.category == selectedCategory
            val matchBrand = selectedBrand == "All" || p.brand == selectedBrand
            matchQ && matchCat && matchBrand
        }
    }

    val selectedItems: List<LabelPrintItem> = remember(products, selectedIds.toMap(), quantities.toMap()) {
        products.filter { selectedIds[it.id] == true }.map { p ->
            LabelPrintItem(p, (quantities[p.id] ?: 1).coerceIn(1, 500))
        }
    }
    val totalLabels = selectedItems.sumOf { it.quantity }

    fun generateBulk() {
        if (selectedItems.isEmpty()) {
            onMessage("Select at least one product to generate labels.")
            return
        }
        val logoBmp = decodeDataUrlBitmap(business.logoDataUrl)
        val ts = System.currentTimeMillis()
        val file = if (separatePdfs) {
            PdfEngine.generateSeparatePdfsZip(
                context = context,
                business = business,
                template = activeTemplate,
                items = selectedItems,
                layoutMode = layoutMode,
                businessLogo = logoBmp,
                zipName = "labelpro_bulk_${ts}.zip"
            )
        } else {
            PdfEngine.generateLabelPdf(
                context = context,
                business = business,
                template = activeTemplate,
                items = selectedItems,
                layoutMode = layoutMode,
                businessLogo = logoBmp,
                outputName = "labelpro_bulk_${ts}.pdf"
            )
        }
        onBulkBatchGenerated(selectedItems, activeTemplate, layoutMode.name, file.name)
        PdfEngine.sharePdf(context, file)
        onMessage("Bulk batch ready: ${selectedItems.size} product(s), $totalLabels labels. Stock unchanged.")
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Common Template, Size, Style & Output Options
        item {
            LabelDesignerCard("Common Bulk Settings", initiallyExpanded = true) {
                if (savedTemplates.isNotEmpty()) {
                    Text("Saved Templates", style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        savedTemplates.forEach { tpl ->
                            FilterChip(
                                selected = activeTemplate.id == tpl.id && activeTemplate.name == tpl.name,
                                onClick = { onUpdateTemplate(tpl) },
                                label = { Text(tpl.name) }
                            )
                        }
                    }
                }
                Text("Style Preset (15 Available)", style = MaterialTheme.typography.labelMedium)
                LabelPresetPickerRow(
                    selectedPresetId = activeTemplate.stylePreset,
                    onSelectPreset = { id ->
                        onUpdateTemplate(activeTemplate.copy(stylePreset = id, bgHex = "", textHex = "", secondaryTextHex = "", accentHex = "", borderHex = "", barcodeBgHex = "", qrBgHex = ""))
                    }
                )
                Text("Label Size & Paper", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LabelSizes.standardMm.forEach { (w, h) ->
                        FilterChip(
                            selected = activeTemplate.widthMm == w && activeTemplate.heightMm == h,
                            onClick = { onUpdateTemplate(activeTemplate.copy(widthMm = w, heightMm = h)) },
                            label = { Text("${w}×${h}mm") }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PdfLayoutMode.entries.forEach { mode ->
                        FilterChip(
                            selected = layoutMode == mode,
                            onClick = { layoutMode = mode },
                            label = { Text(mode.label) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !separatePdfs,
                        onClick = { separatePdfs = false },
                        label = { Text("Single Combined PDF") }
                    )
                    FilterChip(
                        selected = separatePdfs,
                        onClick = { separatePdfs = true },
                        label = { Text("Separate PDFs (ZIP)") }
                    )
                }
            }
        }

        // Summary + Action Bar
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, Sky500.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                "${selectedItems.size} product(s) selected",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Total labels to generate: $totalLabels",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            enabled = selectedItems.isNotEmpty(),
                            onClick = { showPreviewDialog = true }
                        ) {
                            Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Preview")
                        }
                    }
                    Button(
                        enabled = selectedItems.isNotEmpty(),
                        onClick = { generateBulk() },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("bulk_generate_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(if (separatePdfs) Icons.Default.FolderZip else Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (separatePdfs) "Export $totalLabels Labels (Separate PDFs)"
                            else "Generate Combined PDF ($totalLabels Labels)"
                        )
                    }
                }
            }
        }

        // Search & Filter Bar
        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search products, SKU, barcode") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = {
                    filtered.forEach { p ->
                        selectedIds[p.id] = true
                        if (quantities[p.id] == null) quantities[p.id] = 1
                    }
                }) {
                    Icon(Icons.Default.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Select All")
                }
                OutlinedButton(onClick = { selectedIds.clear() }) {
                    Icon(Icons.Default.ClearAll, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Clear")
                }
                categories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat) }
                    )
                }
                if (brands.size > 1) {
                    brands.forEach { br ->
                        FilterChip(
                            selected = selectedBrand == br,
                            onClick = { selectedBrand = br },
                            label = { Text("Brand: $br") }
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyCatalogCard(
                    title = "No matching products",
                    subtitle = "Add products or adjust your search/category/brand filters."
                )
            }
        } else {
            items(filtered, key = { it.id }) { prod ->
                val checked = selectedIds[prod.id] == true
                val qty = quantities[prod.id] ?: 1
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f) else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (checked) Sky500 else MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { isOn ->
                                selectedIds[prod.id] = isOn
                                if (isOn && quantities[prod.id] == null) quantities[prod.id] = 1
                            }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                prod.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${prod.sku} • ${CurrencyFormatter.format(prod.discountedPrice, business.currency)} • Stock ${prod.stock}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                prod.barcode,
                                fontFamily = JetBrainsMono,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    val next = (qty - 1).coerceAtLeast(1)
                                    quantities[prod.id] = next
                                    qtyTexts[prod.id] = next.toString()
                                    selectedIds[prod.id] = true
                                }
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = "Decrease quantity", modifier = Modifier.size(18.dp))
                            }
                            OutlinedTextField(
                                value = qtyTexts[prod.id] ?: qty.toString(),
                                onValueChange = { raw ->
                                    val digits = raw.filter(Char::isDigit).take(3)
                                    qtyTexts[prod.id] = digits
                                    val parsed = digits.toIntOrNull()
                                    if (parsed != null && parsed >= 1) {
                                        quantities[prod.id] = parsed.coerceIn(1, 500)
                                        selectedIds[prod.id] = true
                                    }
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.width(58.dp)
                            )
                            IconButton(
                                onClick = {
                                    val next = (qty + 1).coerceAtMost(500)
                                    quantities[prod.id] = next
                                    qtyTexts[prod.id] = next.toString()
                                    selectedIds[prod.id] = true
                                }
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Increase quantity", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPreviewDialog) {
        AlertDialog(
            onDismissRequest = { showPreviewDialog = false },
            title = { Text("Bulk Preview (${selectedItems.size} items, $totalLabels labels)") },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.height(380.dp)) {
                    items(selectedItems, key = { it.product.id }) { item ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${item.product.name} — ${item.quantity} copy(s)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            LabelPreviewCard(business = business, product = item.product, template = activeTemplate)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showPreviewDialog = false; generateBulk() }) {
                    Text("Generate")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPreviewDialog = false }) { Text("Close") }
            }
        )
    }
}
