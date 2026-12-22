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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.InventoryTransaction
import com.example.data.model.Product
import com.example.data.model.StockTxType
import com.example.ui.components.EmptyCatalogCard
import com.example.ui.components.StatusPill
import com.example.ui.components.statusColor
import com.example.ui.theme.Amber600
import com.example.ui.theme.Crimson600
import com.example.ui.theme.Emerald600
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun InventoryScreen(
    products: List<Product>,
    transactions: List<InventoryTransaction>,
    onAdjustStock: (Product, StockTxType, Long, String) -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var targetProduct by remember { mutableStateOf<Product?>(null) }
    var txType by remember { mutableStateOf(StockTxType.STOCK_IN) }
    val dateFmt = remember { SimpleDateFormat("dd MMM • HH:mm", Locale.US) }

    val lowStock = products.filter { it.lowStock }
    val expiring = products.filter { it.expiryDate.isNotBlank() }.sortedBy { it.expiryDate }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            TabRow(selectedTabIndex = tab) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Stock") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Low (${lowStock.size})") })
                Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Expiry") })
                Tab(selected = tab == 3, onClick = { tab = 3 }, text = { Text("Ledger") })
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
                        StockItemCard(prod) { type -> txType = type; targetProduct = prod }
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
                        StockItemCard(prod) { type -> txType = type; targetProduct = prod }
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
            else -> {
                if (transactions.isEmpty()) {
                    item {
                        EmptyCatalogCard("Empty Stock Ledger", "Label printing never changes stock. All manual stock movements appear here.")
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
                                        "${tx.previousStock} → ${tx.newStock} ${tx.note.ifBlank { "" }}",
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
}

@Composable
private fun StockItemCard(product: Product, onAction: (StockTxType) -> Unit) {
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
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onAction(StockTxType.STOCK_IN) }, modifier = Modifier.weight(1f)) { Text("Stock In") }
                OutlinedButton(onClick = { onAction(StockTxType.STOCK_OUT) }, modifier = Modifier.weight(1f)) { Text("Out") }
                OutlinedButton(onClick = { onAction(StockTxType.ADJUSTMENT) }, modifier = Modifier.weight(1f)) { Text("Set") }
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
                    StockTxType.entries.forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.displayName) })
                    }
                }
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it.filter(Char::isDigit) },
                    label = { Text(if (type == StockTxType.ADJUSTMENT) "New Exact Stock" else "Quantity") },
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
