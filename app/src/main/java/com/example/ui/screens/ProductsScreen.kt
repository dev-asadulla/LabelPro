package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.BarcodeEngine
import com.example.core.CsvEngine
import com.example.core.CurrencyFormatter
import com.example.data.model.BarcodeFormatType
import com.example.core.BillingEngine
import com.example.data.model.Business
import com.example.data.model.BusinessRole
import com.example.data.model.Product
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.BusinessLogoAvatar
import com.example.ui.components.EmptyCatalogCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.Amber600
import com.example.ui.theme.Crimson600
import com.example.ui.theme.Emerald600
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Sky500

@Composable
fun ProductsScreen(
    business: Business,
    products: List<Product>,
    currentRole: BusinessRole = BusinessRole.OWNER,
    onSaveProduct: (Product, () -> Unit) -> Unit,
    onDeleteProduct: (String) -> Unit,
    onImportProducts: (List<Product>, Int) -> Unit,
    onOpenLabelStudio: (Product) -> Unit
) {
    val canManage = BillingEngine.RolePermissions.canManageProducts(currentRole)
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var sortBy by remember { mutableStateOf("Name") }
    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var showScanner by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<Product?>(null) }

    val csvImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val text = try {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            } catch (_: Exception) {
                null
            }
            if (!text.isNullOrBlank()) {
                val report = CsvEngine.parseProductsWithReport(text, business, products)
                onImportProducts(report.products, report.skippedCount)
            }
        }
    }

    val categories = remember(products) {
        listOf("All") + products.map { it.category.ifBlank { "General" } }.distinct().sorted()
    }

    val filtered = remember(products, search, selectedCategory, sortBy) {
        products.filter { p ->
            val matchesCat = selectedCategory == "All" || p.category == selectedCategory
            val q = search.trim().lowercase()
            val matchesSearch = q.isEmpty() ||
                p.name.lowercase().contains(q) ||
                p.sku.lowercase().contains(q) ||
                p.brand.lowercase().contains(q) ||
                p.barcode.lowercase().contains(q)
            matchesCat && matchesSearch
        }.let { list ->
            when (sortBy) {
                "Price" -> list.sortedByDescending { it.sellingPrice }
                "Stock" -> list.sortedBy { it.stock }
                else -> list.sortedBy { it.name.lowercase() }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (canManage) {
                FloatingActionButton(
                    onClick = { editingProduct = null; showEditor = true },
                    containerColor = Sky500,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("add_product_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add product")
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search name, SKU, brand, barcode") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { showScanner = true }) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan barcode")
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canManage) {
                        OutlinedButton(
                            onClick = { csvImportLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/*")) },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Import CSV")
                        }
                    }
                    OutlinedButton(
                        enabled = products.isNotEmpty(),
                        onClick = {
                            val csv = CsvEngine.exportProducts(products)
                            BarcodeEngine.shareTextFile(context, csv, "labelpro_products.csv", "text/csv")
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Export CSV")
                    }
                    listOf("Name", "Price", "Stock").forEach { mode ->
                        FilterChip(
                            selected = sortBy == mode,
                            onClick = { sortBy = mode },
                            label = { Text("Sort: $mode") }
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat) }
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyCatalogCard(
                        title = "No products yet",
                        subtitle = if (canManage) "Add a product in seconds using just Name and Selling Price. SKU and barcode are generated automatically." else "No products have been added to this workspace yet."
                    ) {
                        if (canManage) {
                            Button(onClick = { editingProduct = null; showEditor = true }) {
                                Icon(Icons.Default.Add, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Add First Product")
                            }
                        }
                    }
                }
            } else {
                items(filtered, key = { it.id }) { prod ->
                    ProductRowCard(
                        product = prod,
                        currency = business.currency,
                        canManage = canManage,
                        onEdit = { editingProduct = prod; showEditor = true },
                        onDuplicate = {
                            val skus = products.map { it.sku }.toSet()
                            val codes = products.map { it.barcode }.toSet()
                            val newSku = BarcodeEngine.generateUniqueSku(skus)
                            val newCode = BarcodeEngine.generateUniqueBarcode(
                                BarcodeFormatType.fromRaw(prod.barcodeFormat),
                                newSku,
                                codes
                            )
                            onSaveProduct(
                                prod.copy(
                                    id = "",
                                    name = "${prod.name} (Copy)",
                                    sku = newSku,
                                    productCode = newSku,
                                    barcode = newCode,
                                    isAutoBarcode = true,
                                    qrPayload = "$newSku | ${prod.name} (Copy) | $newCode"
                                )
                            ) {}
                        },
                        onLabel = { onOpenLabelStudio(prod) },
                        onDelete = { deleteCandidate = prod }
                    )
                }
            }
        }
    }

    if (showEditor) {
        ProductEditorDialog(
            business = business,
            existingProducts = products,
            initial = editingProduct,
            onDismiss = { showEditor = false },
            onSave = { prod -> onSaveProduct(prod) { showEditor = false } }
        )
    }

    if (showScanner) {
        BarcodeScannerDialog(
            title = "Find Product by Barcode",
            onCodeScanned = { code ->
                search = code
                showScanner = false
            },
            onDismiss = { showScanner = false }
        )
    }

    deleteCandidate?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text("Delete Product?") },
            text = { Text("Remove '${target.name}' (${target.sku}) from this workspace? Billing history remains preserved.") },
            confirmButton = {
                Button(onClick = { onDeleteProduct(target.id); deleteCandidate = null }) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ProductRowCard(
    product: Product,
    currency: String,
    canManage: Boolean,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onLabel: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BusinessLogoAvatar(product.imageDataUrl, product.name, size = 42.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        product.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        listOfNotNull(
                            "SKU: ${product.sku}",
                            product.category.ifBlank { null },
                            product.brand.ifBlank { null }
                        ).joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${product.barcodeFormat}: ${product.barcode}",
                        fontFamily = JetBrainsMono,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        CurrencyFormatter.format(product.discountedPrice, currency),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Sky500
                    )
                    StatusPill(
                        label = "${product.stock} ${product.unit}",
                        color = if (product.lowStock) (if (product.stock == 0L) Crimson600 else Amber600) else Emerald600
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(onClick = onLabel) {
                    Icon(Icons.Default.Style, contentDescription = "Design label", tint = Sky500)
                }
                if (canManage) {
                    IconButton(onClick = onDuplicate) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate product")
                    }
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit product")
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete product", tint = Crimson600)
                    }
                }
            }
        }
    }
}
