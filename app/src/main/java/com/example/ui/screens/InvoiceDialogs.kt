package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.CurrencyFormatter
import com.example.data.model.Customer
import com.example.data.model.Invoice
import com.example.data.model.InvoiceDiscountType
import com.example.data.model.InvoiceLineItem
import com.example.data.model.PaymentMethod
import com.example.data.model.Product
import com.example.ui.theme.Crimson600
import com.example.ui.theme.Emerald600
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Sky500

@Composable
fun ProductCartPickerDialog(
    products: List<Product>,
    currency: String,
    onPick: (Product, String) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(products, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) products
        else products.filter {
            it.name.lowercase().contains(q) ||
                it.sku.lowercase().contains(q) ||
                it.barcode.lowercase().contains(q) ||
                it.brand.lowercase().contains(q)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Products to Invoice") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search name, SKU, barcode...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.id }) { prod ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(prod.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${prod.sku} • ${CurrencyFormatter.format(prod.discountedPrice, currency)} • Stock: ${prod.stock}",
                                            fontFamily = JetBrainsMono,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (prod.stock <= 0L) Crimson600 else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    OutlinedButton(onClick = { onPick(prod, "") }) {
                                        Icon(Icons.Default.Add, contentDescription = "Add ${prod.name}")
                                    }
                                }
                                if (prod.variants.isNotEmpty()) {
                                    Spacer(Modifier.height(4.dp))
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        prod.variants.forEach { v ->
                                            FilterChip(
                                                selected = false,
                                                onClick = { onPick(prod, v) },
                                                label = { Text("+ $v") }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("Done") } }
    )
}

@Composable
fun CustomerPickerDialog(
    customers: List<Customer>,
    currency: String,
    onPick: (Customer) -> Unit,
    onDismiss: () -> Unit
) {
    var q by remember { mutableStateOf("") }
    val filtered = remember(customers, q) {
        val term = q.trim().lowercase()
        if (term.isEmpty()) customers
        else customers.filter { it.name.lowercase().contains(term) || it.phone.lowercase().contains(term) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Customer") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = q,
                    onValueChange = { q = it },
                    placeholder = { Text("Search name or phone") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(filtered, key = { it.id }) { c ->
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable { onPick(c) },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(c.name, style = MaterialTheme.typography.titleSmall)
                                    Text(c.phone.ifBlank { "No phone" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text("${c.loyaltyPoints} pts", style = MaterialTheme.typography.labelSmall, color = Sky500)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun LineItemEditDialog(
    item: InvoiceLineItem,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (InvoiceLineItem) -> Unit
) {
    var qty by remember { mutableStateOf(item.quantity.toString()) }
    var price by remember { mutableStateOf(item.unitPrice.toString()) }
    var discType by remember { mutableStateOf(InvoiceDiscountType.fromRaw(item.discountType)) }
    var discVal by remember { mutableStateOf(item.discountValue.toString()) }
    var variant by remember { mutableStateOf(item.variant) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit: ${item.productName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qty,
                        onValueChange = { qty = it.filter(Char::isDigit) },
                        label = { Text("Qty") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = price,
                        onValueChange = { price = it },
                        label = { Text("Unit Price ($currency)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1.2f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    InvoiceDiscountType.entries.forEach { t ->
                        FilterChip(
                            selected = discType == t,
                            onClick = { discType = t },
                            label = { Text(if (t == InvoiceDiscountType.FIXED) "Flat" else "%") }
                        )
                    }
                    OutlinedTextField(
                        value = discVal,
                        onValueChange = { discVal = it },
                        label = { Text("Discount") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = variant,
                    onValueChange = { variant = it },
                    label = { Text("Variant (optional, e.g. Large / Blue)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    item.copy(
                        quantity = (qty.toLongOrNull() ?: 1L).coerceAtLeast(1L),
                        unitPrice = (price.toDoubleOrNull() ?: item.unitPrice).coerceAtLeast(0.0),
                        discountType = discType.name,
                        discountValue = (discVal.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0),
                        variant = variant.trim()
                    )
                )
            }) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun InvoiceDetailDialog(
    invoice: Invoice,
    onDownloadPdf: () -> Unit,
    onPrint: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(invoice.invoiceNumber, fontFamily = JetBrainsMono) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Customer: ${invoice.customerName} ${invoice.customerPhone}", style = MaterialTheme.typography.bodySmall)
                Text("Status: ${invoice.status} • Payment: ${invoice.paymentStatus} (${invoice.paymentMethod})", style = MaterialTheme.typography.bodySmall)
                if (invoice.cancelReason.isNotBlank()) {
                    Text("Cancel Reason: ${invoice.cancelReason}", style = MaterialTheme.typography.bodySmall, color = Crimson600)
                }
                HorizontalDivider()
                invoice.items.forEachIndexed { idx, line ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${idx + 1}. ${line.productName}" + (if (line.variant.isNotBlank()) " (${line.variant})" else ""), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text("${line.quantity} × ${CurrencyFormatter.format(line.unitPrice, invoice.currency)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(CurrencyFormatter.format(line.lineTotal, invoice.currency), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }
                }
                HorizontalDivider()
                Text("Subtotal: ${CurrencyFormatter.format(invoice.subtotal, invoice.currency)}", style = MaterialTheme.typography.bodySmall)
                if (invoice.invoiceDiscountAmount > 0.0) {
                    Text("Invoice Discount: -${CurrencyFormatter.format(invoice.invoiceDiscountAmount, invoice.currency)}", style = MaterialTheme.typography.bodySmall)
                }
                if (invoice.taxAmount > 0.0) {
                    Text("VAT/Tax (${invoice.taxPercent}%): ${CurrencyFormatter.format(invoice.taxAmount, invoice.currency)}", style = MaterialTheme.typography.bodySmall)
                }
                if (invoice.deliveryCharge > 0.0) {
                    Text("Delivery: ${CurrencyFormatter.format(invoice.deliveryCharge, invoice.currency)}", style = MaterialTheme.typography.bodySmall)
                }
                Text("Grand Total: ${CurrencyFormatter.format(invoice.grandTotal, invoice.currency)}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Sky500)
                Text("Paid: ${CurrencyFormatter.format(invoice.paidAmount, invoice.currency)} • Due: ${CurrencyFormatter.format(invoice.dueAmount, invoice.currency)}", style = MaterialTheme.typography.bodySmall, color = if (invoice.dueAmount > 0.0) Crimson600 else Emerald600)
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = onPrint) { Text("Print") }
                Button(onClick = onDownloadPdf) { Text("PDF") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun RecordPaymentDialog(
    invoice: Invoice,
    onDismiss: () -> Unit,
    onConfirm: (Double, String) -> Unit
) {
    var amtText by remember { mutableStateOf(invoice.dueAmount.toString()) }
    var method by remember { mutableStateOf(PaymentMethod.fromRaw(invoice.paymentMethod)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record Payment: ${invoice.invoiceNumber}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Remaining Due: ${CurrencyFormatter.format(invoice.dueAmount, invoice.currency)}", style = MaterialTheme.typography.bodySmall, color = Crimson600)
                OutlinedTextField(
                    value = amtText,
                    onValueChange = { amtText = it },
                    label = { Text("Payment Amount (${invoice.currency})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PaymentMethod.entries.forEach { pm ->
                        FilterChip(selected = method == pm, onClick = { method = pm }, label = { Text(pm.displayName) })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val amt = amtText.toDoubleOrNull() ?: 0.0
                if (amt > 0.0) onConfirm(amt, method.name)
            }) { Text("Save Payment") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun CancelInvoiceDialog(
    invoice: Invoice,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cancel ${invoice.invoiceNumber}?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (invoice.stockDeducted) "This will restore sold item quantities back into inventory, reverse customer dues/points, and record an audit log."
                    else "This will cancel the draft invoice without changing inventory.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Cancellation Reason") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(reason) }) { Text("Confirm Cancel") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Keep Invoice") } }
    )
}
