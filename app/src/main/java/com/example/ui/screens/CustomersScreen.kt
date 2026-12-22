package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.BillingEngine
import com.example.core.CurrencyFormatter
import com.example.data.model.Business
import com.example.data.model.BusinessRole
import com.example.data.model.Customer
import com.example.data.model.Invoice
import com.example.ui.components.EmptyCatalogCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.Amber600
import com.example.ui.theme.Crimson600
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Sky500

@Composable
fun CustomersScreen(
    business: Business,
    customers: List<Customer>,
    invoices: List<Invoice>,
    currentRole: BusinessRole,
    onSaveCustomer: (Customer, () -> Unit) -> Unit,
    onDeleteCustomer: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Customer?>(null) }
    var selectedCustomer by remember { mutableStateOf<Customer?>(null) }
    val canManage = BillingEngine.RolePermissions.canManageCustomers(currentRole)

    val filtered = remember(customers, query) {
        if (query.isBlank()) customers.sortedByDescending { it.totalPurchases }
        else {
            val q = query.trim().lowercase()
            customers.filter {
                it.name.lowercase().contains(q) ||
                    it.phone.lowercase().contains(q) ||
                    it.email.lowercase().contains(q)
            }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search name or phone...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("customer_search_input")
                )
                if (canManage) {
                    Button(
                        onClick = { editing = null; showEditor = true },
                        modifier = Modifier.height(52.dp).testTag("add_customer_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add")
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyCatalogCard(
                    "No Customers Found",
                    "Add customers to track purchase history, invoice records, due balances, and loyalty points."
                )
            }
        } else {
            items(filtered, key = { it.id }) { c ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedCustomer = c },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(c.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val sub = listOf(c.phone, c.email).filter { it.isNotBlank() }.joinToString(" • ")
                                if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusPill("${c.loyaltyPoints} pts", Amber600)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Spent: ${CurrencyFormatter.format(c.totalPurchases, business.currency)} (${c.invoiceCount} inv.)",
                                style = MaterialTheme.typography.labelMedium,
                                color = Emerald600,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (c.outstandingBalance > 0.009) {
                                StatusPill("Due ${CurrencyFormatter.format(c.outstandingBalance, business.currency)}", Crimson600)
                            } else {
                                StatusPill("Clear", Sky500)
                            }
                        }
                        if (canManage) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                IconButton(onClick = { editing = c; showEditor = true }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit customer")
                                }
                                IconButton(onClick = { onDeleteCustomer(c.id) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete customer", tint = Crimson600)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        CustomerEditorDialog(
            initial = editing,
            onDismiss = { showEditor = false },
            onSave = { cust -> onSaveCustomer(cust) { showEditor = false } }
        )
    }

    selectedCustomer?.let { c ->
        val linkedInvoices = invoices.filter {
            it.customerId == c.id || (c.phone.isNotBlank() && it.customerPhone == c.phone)
        }.sortedByDescending { it.createdAt?.seconds ?: 0L }

        AlertDialog(
            onDismissRequest = { selectedCustomer = null },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(c.name, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Icon(Icons.Default.Star, contentDescription = null, tint = Amber600, modifier = Modifier.size(18.dp))
                    Text("${c.loyaltyPoints}", fontWeight = FontWeight.Bold, color = Amber600)
                }
            },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (c.phone.isNotBlank()) Text("Phone: ${c.phone}", style = MaterialTheme.typography.bodySmall)
                    if (c.email.isNotBlank()) Text("Email: ${c.email}", style = MaterialTheme.typography.bodySmall)
                    if (c.address.isNotBlank()) Text("Address: ${c.address}", style = MaterialTheme.typography.bodySmall)
                    if (c.notes.isNotBlank()) Text("Notes: ${c.notes}", style = MaterialTheme.typography.bodySmall)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total Purchases", style = MaterialTheme.typography.labelMedium)
                        Text(CurrencyFormatter.format(c.totalPurchases, business.currency), fontWeight = FontWeight.Bold, color = Emerald600)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Outstanding Due", style = MaterialTheme.typography.labelMedium)
                        Text(CurrencyFormatter.format(c.outstandingBalance, business.currency), fontWeight = FontWeight.Bold, color = if (c.outstandingBalance > 0) Crimson600 else Sky500)
                    }
                    HorizontalDivider()
                    Text("Invoice History (${linkedInvoices.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    if (linkedInvoices.isEmpty()) {
                        Text("No invoices linked to this customer yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        linkedInvoices.take(25).forEach { inv ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(inv.invoiceNumber, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                        Text("${inv.status} • ${inv.paymentStatus}", style = MaterialTheme.typography.labelSmall)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(CurrencyFormatter.format(inv.grandTotal, inv.currency), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                        if (inv.dueAmount > 0.009) {
                                            Text("Due ${CurrencyFormatter.format(inv.dueAmount, inv.currency)}", style = MaterialTheme.typography.labelSmall, color = Crimson600)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selectedCustomer = null }) { Text("Close") } }
        )
    }
}

@Composable
private fun CustomerEditorDialog(
    initial: Customer?,
    onDismiss: () -> Unit,
    onSave: (Customer) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var phone by remember { mutableStateOf(initial?.phone ?: "") }
    var email by remember { mutableStateOf(initial?.email ?: "") }
    var address by remember { mutableStateOf(initial?.address ?: "") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Customer" else "Edit Customer") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Customer Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(enabled = name.isNotBlank(), onClick = {
                onSave(
                    (initial ?: Customer()).copy(
                        name = name.trim(),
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
