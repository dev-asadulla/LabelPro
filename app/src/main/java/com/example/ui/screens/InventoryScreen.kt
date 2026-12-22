package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.BillingEngine
import com.example.core.CurrencyFormatter
import com.example.data.model.Business
import com.example.data.model.BusinessRole
import com.example.data.model.InventoryTransaction
import com.example.data.model.Product
import com.example.data.model.PurchaseItem
import com.example.data.model.PurchaseRecord
import com.example.data.model.StockTxType
import com.example.data.model.Supplier
import com.example.ui.components.EmptyCatalogCard
import com.example.ui.components.MetricKpiCard
import com.example.ui.components.StatusPill
import com.example.ui.components.statusColor
import com.example.ui.theme.Amber600
import com.example.ui.theme.Crimson600
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Sky500
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun InventoryScreen(
    business: Business,
    products: List<Product>,
    transactions: List<InventoryTransaction>,
    suppliers: List<Supplier>,
    purchases: List<PurchaseRecord>,
    currentRole: BusinessRole,
    onAdjustStock: (Product, StockTxType, Long, String) -> Unit,
    onSaveSupplier: (Supplier, () -> Unit) -> Unit,
    onDeleteSupplier: (String) -> Unit,
    onRecordPurchase: (String, String, String, List<PurchaseItem>, String, () -> Unit) -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var targetProduct by remember { mutableStateOf<Product?>(null) }
    var txType by remember { mutableStateOf(StockTxType.STOCK_IN) }
    var showSupplierDialog by remember { mutableStateOf(false) }
    var editingSupplier by remember { mutableStateOf<Supplier?>(null) }
    var showPurchaseDialog by remember { mutableStateOf(false) }
    val dateFmt = remember { SimpleDateFormat("dd MMM • HH:mm", Locale.US) }
    val canManage = BillingEngine.RolePermissions.canManageInventory(currentRole)

    val lowStock = products.filter { it.lowStock }
    val outOfStock = products.filter { it.stock <= 0L }
    val expiring = products.filter { it.expiryDate.isNotBlank() }.sortedBy { it.expiryDate }

    val costVal = products.sumOf { it.purchasePrice * it.stock.coerceAtLeast(0L) }
    val retailVal = products.sumOf { it.discountedPrice * it.stock.coerceAtLeast(0L) }
    val totalUnits = products.sumOf { it.stock.coerceAtLeast(0L) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ScrollableTabRow(selectedTabIndex = tab, edgePadding = 0.dp) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Stock") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Low (${lowStock.size})") })
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Expiry") })
                Tab(selected = tab == 3, onClick = { tab = 3 }, text = { Text("Ledger") })
                Tab(selected = tab == 4, onClick = { tab = 4 }, text = { Text("Suppliers (${suppliers.size})") })
                Tab(selected = tab == 5, onClick = { tab = 5 }, text = { Text("Purchases (${purchases.size})") })
                Tab(selected = tab == 6, onClick = { tab = 6 }, text = { Text("Report") })
            }
        }

        if (!canManage && tab in setOf(0, 1, 4, 5)) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Read-only view for role ${currentRole.displayName}. Contact an Owner/Manager/Inventory Staff to adjust stock.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        when (tab) {
            0 -> {
                if (products.isEmpty()) {
                    item {
                        EmptyCatalogCard("No Inventory Items", "Add products first to perform Stock In, Stock Out, or adjustments.")
                    }
                } else {
                    items(products, key = { it.id }) { prod ->
                        StockItemCard(prod, canManage) { type -> txType = type; targetProduct = prod }
                    }
                }
            }
            1 -> {
                if (lowStock.isEmpty()) {
                    item {
                        EmptyCatalogCard("All Stock Healthy", "No products are below their low-stock alert threshold.")
                    }
                } else {
                    items(lowStock, key = { it.id }) { prod ->
                        StockItemCard(prod, canManage) { type -> txType = type; targetProduct = prod }
                    }
                }
            }
            2 -> {
                if (expiring.isEmpty()) {
                    item {
                        EmptyCatalogCard("No Expiry Dates Tracked", "Add expiry dates on products to monitor upcoming batches.")
                    }
                } else {
                    items(expiring, key = { it.id }) { prod ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(prod.name, style = MaterialTheme.typography.titleMedium)
                                    Text("Batch: ${prod.batchNumber.ifBlank { "—" }} • MFG: ${prod.mfgDate.ifBlank { "—" }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatusPill("EXP ${prod.expiryDate}", Amber600)
                            }
                        }
                    }
                }
            }
            3 -> {
                if (transactions.isEmpty()) {
                    item {
                        EmptyCatalogCard("Empty Stock Ledger", "Sales, returns, purchases, and manual adjustments appear here with full audit history.")
                    }
                } else {
                    items(transactions.sortedByDescending { it.createdAt?.seconds ?: 0L }, key = { it.id }) { tx ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tx.productName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${tx.type} • ${tx.previousStock} → ${tx.newStock} ${if (tx.note.isNotBlank()) "• ${tx.note}" else ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        tx.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "Just now",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusPill(
                                    label = "${if (tx.quantityDelta >= 0) "+" else ""}${tx.quantityDelta}",
                                    color = statusColor(tx.type)
                                )
                            }
                        }
                    }
                }
            }
            4 -> {
                if (canManage) {
                    item {
                        Button(onClick = { editingSupplier = null; showSupplierDialog = true }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Supplier")
                        }
                    }
                }
                if (suppliers.isEmpty()) {
                    item { EmptyCatalogCard("No Suppliers", "Add suppliers to link them to purchase orders and restocking records.") }
                } else {
                    items(suppliers, key = { it.id }) { s ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(s.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                    val meta = listOf(s.company, s.phone, s.email).filter { it.isNotBlank() }.joinToString(" • ")
                                    if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (s.address.isNotBlank()) Text(s.address, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (canManage) {
                                    Row {
                                        IconButton(onClick = { editingSupplier = s; showSupplierDialog = true }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit supplier")
                                        }
                                        IconButton(onClick = { onDeleteSupplier(s.id) }) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete supplier", tint = Crimson600)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            5 -> {
                if (canManage) {
                    item {
                        Button(
                            enabled = products.isNotEmpty(),
                            onClick = { showPurchaseDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Record Purchase Order (Stock In)")
                        }
                    }
                }
                if (purchases.isEmpty()) {
                    item { EmptyCatalogCard("No Purchase Records", "Record supplier purchases here to atomically increment stock and update unit cost.") }
                } else {
                    items(purchases.sortedByDescending { it.createdAt?.seconds ?: 0L }, key = { it.id }) { p ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(p.referenceNo.ifBlank { "Purchase" }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            "${p.supplierName.ifBlank { "General Supplier" }} • ${p.items.size} item(s)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        CurrencyFormatter.format(p.totalAmount, p.currency),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Emerald600
                                    )
                                }
                                Text(
                                    p.createdAt?.toDate()?.let { dateFmt.format(it) } ?: "Just now",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
            else -> {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricKpiCard("Cost Value", CurrencyFormatter.format(costVal, business.currency), "$totalUnits total units", Icons.Default.Add, Sky500, Modifier.weight(1f))
                            MetricKpiCard("Retail Value", CurrencyFormatter.format(retailVal, business.currency), "At discounted price", Icons.Default.Add, Emerald600, Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricKpiCard("Low Stock", lowStock.size.toString(), "At or below threshold", Icons.Default.Add, Amber600, Modifier.weight(1f))
                            MetricKpiCard("Out of Stock", outOfStock.size.toString(), "Zero units available", Icons.Default.Add, Crimson600, Modifier.weight(1f))
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Inventory Summary", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("Total Products: ${products.size}", style = MaterialTheme.typography.bodyMedium)
                                Text("Tracked Expiring Batches: ${expiring.size}", style = MaterialTheme.typography.bodyMedium)
                                Text("Potential Gross Margin: ${CurrencyFormatter.format((retailVal - costVal).coerceAtLeast(0.0), business.currency)}", style = MaterialTheme.typography.bodyMedium, color = Emerald600, fontWeight = FontWeight.SemiBold)
                                Text("Stock Ledger Entries: ${transactions.size}", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }

    targetProduct?.let { prod ->
        StockAdjustDialog(
            product = prod,
            initialType = txType,
            onDismiss = { targetProduct = null },
            onConfirm = { type, qty, note ->
                onAdjustStock(prod, type, qty, note)
                targetProduct = null
            }
        )
    }

    if (showSupplierDialog) {
        SupplierEditorDialog(
            initial = editingSupplier,
            onDismiss = { showSupplierDialog = false },
            onSave = { s -> onSaveSupplier(s) { showSupplierDialog = false } }
        )
    }

    if (showPurchaseDialog) {
        PurchaseOrderDialog(
            business = business,
            products = products,
            suppliers = suppliers,
            onDismiss = { showPurchaseDialog = false },
            onSubmit = { supId, supName, ref, items, note ->
                onRecordPurchase(supId, supName, ref, items, note) { showPurchaseDialog = false }
            }
        )
    }
}

@Composable
private fun StockItemCard(product: Product, canManage: Boolean, onAction: (StockTxType) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(product.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("SKU: ${product.sku} • Threshold: ${product.lowStockThreshold}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusPill(
                    "${product.stock} ${product.unit}",
                    if (product.lowStock) (if (product.stock == 0L) Crimson600 else Amber600) else Emerald600
                )
            }
            if (canManage) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onAction(StockTxType.STOCK_IN) }, modifier = Modifier.weight(1f)) { Text("Stock In") }
                    OutlinedButton(onClick = { onAction(StockTxType.STOCK_OUT) }, modifier = Modifier.weight(1f)) { Text("Out") }
                    OutlinedButton(onClick = { onAction(StockTxType.ADJUSTMENT) }, modifier = Modifier.weight(1f)) { Text("Set") }
                }
            }
        }
    }
}

@Composable
private fun StockAdjustDialog(
    product: Product,
    initialType: StockTxType,
    onDismiss: () -> Unit,
    onConfirm: (StockTxType, Long, String) -> Unit
) {
    var type by remember { mutableStateOf(initialType) }
    var qtyText by remember { mutableStateOf("10") }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update Stock: ${product.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Current: ${product.stock} ${product.unit}", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(StockTxType.STOCK_IN, StockTxType.STOCK_OUT, StockTxType.ADJUSTMENT).forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.displayName) })
                    }
                }
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it.filter(Char::isDigit) },
                    label = { Text(if (type == StockTxType.ADJUSTMENT) "New Exact Stock" else "Quantity") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Reason / Note") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                val qty = qtyText.toLongOrNull() ?: 0L
                onConfirm(type, qty, note)
            }) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun SupplierEditorDialog(
    initial: Supplier?,
    onDismiss: () -> Unit,
    onSave: (Supplier) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var company by remember { mutableStateOf(initial?.company ?: "") }
    var phone by remember { mutableStateOf(initial?.phone ?: "") }
    var email by remember { mutableStateOf(initial?.email ?: "") }
    var address by remember { mutableStateOf(initial?.address ?: "") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Supplier" else "Edit Supplier") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Contact Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = company, onValueChange = { company = it }, label = { Text("Company") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(enabled = name.isNotBlank(), onClick = {
                onSave(
                    (initial ?: Supplier()).copy(
                        name = name.trim(),
                        company = company.trim(),
                        phone = phone.trim(),
                        email = email.trim(),
                        address = address.trim(),
                        notes = notes.trim()
                    )
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun PurchaseOrderDialog(
    business: Business,
    products: List<Product>,
    suppliers: List<Supplier>,
    onDismiss: () -> Unit,
    onSubmit: (String, String, String, List<PurchaseItem>, String) -> Unit
) {
    var selectedSupplier by remember { mutableStateOf(suppliers.firstOrNull()) }
    var refNo by remember { mutableStateOf("PO-${System.currentTimeMillis() % 100000}") }
    var note by remember { mutableStateOf("") }
    var selectedProduct by remember { mutableStateOf(products.firstOrNull()) }
    var qtyText by remember { mutableStateOf("10") }
    var costText by remember { mutableStateOf(selectedProduct?.purchasePrice?.takeIf { it > 0 }?.toString() ?: "") }
    val items = remember { mutableStateListOf<PurchaseItem>() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record Purchase Order") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = refNo, onValueChange = { refNo = it }, label = { Text("PO Reference #") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (suppliers.isNotEmpty()) {
                    Text("Supplier", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        suppliers.take(6).forEach { s ->
                            FilterChip(selected = selectedSupplier?.id == s.id, onClick = { selectedSupplier = s }, label = { Text(s.name, maxLines = 1) })
                        }
                    }
                }
                Text("Add Product", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    products.take(6).forEach { p ->
                        FilterChip(
                            selected = selectedProduct?.id == p.id,
                            onClick = {
                                selectedProduct = p
                                costText = p.purchasePrice.takeIf { it > 0 }?.toString() ?: ""
                            },
                            label = { Text(p.name, maxLines = 1) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it.filter(Char::isDigit) },
                        label = { Text("Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = costText,
                        onValueChange = { costText = it },
                        label = { Text("Unit Cost") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedButton(
                    enabled = selectedProduct != null && (qtyText.toLongOrNull() ?: 0L) > 0L,
                    onClick = {
                        val p = selectedProduct ?: return@OutlinedButton
                        val q = (qtyText.toLongOrNull() ?: 1L).coerceAtLeast(1L)
                        val c = (costText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                        items.add(PurchaseItem(p.id, p.name, p.sku, q, c, BillingEngine.roundMoney(q * c)))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Add Line Item") }

                items.forEachIndexed { idx, line ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${line.productName} × ${line.quantity}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Text(CurrencyFormatter.format(line.lineTotal, business.currency), style = MaterialTheme.typography.labelMedium)
                        IconButton(onClick = { items.removeAt(idx) }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Remove line", modifier = Modifier.size(16.dp))
                        }
                    }
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Note (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                enabled = items.isNotEmpty(),
                onClick = {
                    onSubmit(
                        selectedSupplier?.id ?: "",
                        selectedSupplier?.name ?: "General Supplier",
                        refNo.trim(),
                        items.toList(),
                        note.trim()
                    )
                }
            ) { Text("Save & Stock In") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
