package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCartCheckout
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableStateListOf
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
import com.example.core.AppStrings
import com.example.core.BillingEngine
import com.example.core.CurrencyFormatter
import com.example.core.InvoicePdfEngine
import com.example.core.PdfEngine
import com.example.core.QrPayloadEngine
import com.example.core.BarcodeEngine
import com.example.data.model.Business
import com.example.data.model.BusinessRole
import com.example.data.model.Customer
import com.example.data.model.Invoice
import com.example.data.model.InvoiceDiscountType
import com.example.data.model.InvoiceLineItem
import com.example.data.model.InvoiceStatus
import com.example.data.model.InvoiceTemplate
import com.example.data.model.PaymentMethod
import com.example.data.model.Product
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.EmptyCatalogCard
import com.example.ui.components.StatusPill
import com.example.ui.components.decodeDataUrlBitmap
import com.example.ui.theme.Amber600
import com.example.ui.theme.Crimson600
import com.example.ui.theme.Emerald600
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Sky500
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun BillingScreen(
    business: Business,
    products: List<Product>,
    customers: List<Customer>,
    invoices: List<Invoice>,
    invoiceTemplates: List<InvoiceTemplate> = emptyList(),
    currentRole: BusinessRole,
    isSubmitting: Boolean,
    strings: AppStrings,
    currentUserId: String,
    onSaveDraft: (Invoice, (String) -> Unit) -> Unit,
    onCompleteInvoice: (Invoice, (String) -> Unit) -> Unit,
    onDeleteDraft: (String) -> Unit,
    onRecordPayment: (String, Double, String) -> Unit,
    onCancelInvoice: (Invoice, String) -> Unit,
    onOpenInvoiceCustomizer: () -> Unit = {},
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var activeTab by remember { mutableIntStateOf(0) }
    var selectedTemplateId by remember { mutableStateOf("") }
    val activeTemplate = remember(invoiceTemplates, selectedTemplateId) {
        invoiceTemplates.firstOrNull { it.id == selectedTemplateId }
            ?: invoiceTemplates.firstOrNull { it.isDefault }
            ?: invoiceTemplates.firstOrNull()
            ?: InvoiceTemplate()
    }
    fun exportInvoiceFile(inv: Invoice): java.io.File {
        val invTemplate = inv.invoiceTemplateId
            .takeIf { it.isNotBlank() }
            ?.let { id -> invoiceTemplates.firstOrNull { it.id == id } }
            ?: activeTemplate
        return InvoicePdfEngine.generateInvoicePdf(
            context = context,
            business = business,
            invoice = inv,
            businessLogo = decodeDataUrlBitmap(business.logoDataUrl),
            template = invTemplate,
            dynamicQrBitmap = if (invTemplate.includeDynamicBusinessQr) {
                val url = QrPayloadEngine.buildPublicBusinessUrl(business.publicBaseDomain, business.publicBusinessId, business.id)
                BarcodeEngine.renderQrBitmap(url, sizePx = 320)
            } else null
        )
    }
    val canCreate = BillingEngine.RolePermissions.canCreateInvoice(currentRole)
    val canCancel = BillingEngine.RolePermissions.canCancelInvoice(currentRole)

    // Cart state (supports 100+ items cleanly)
    var editingDraft by remember { mutableStateOf<Invoice?>(null) }
    val cartItems = remember { mutableStateListOf<InvoiceLineItem>() }
    var selectedCustomer by remember { mutableStateOf<Customer?>(null) }
    var customerNameInput by remember { mutableStateOf("Walk-in Customer") }
    var customerPhoneInput by remember { mutableStateOf("") }
    var invDiscountType by remember { mutableStateOf(InvoiceDiscountType.FIXED) }
    var invDiscountText by remember { mutableStateOf("0") }
    var taxText by remember { mutableStateOf("0") }
    var deliveryText by remember { mutableStateOf("0") }
    var paidText by remember { mutableStateOf("") }
    var payFullToggle by remember { mutableStateOf(true) }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var notes by remember { mutableStateOf("") }

    // Dialog toggles
    var showProductPicker by remember { mutableStateOf(false) }
    var showCustomerPicker by remember { mutableStateOf(false) }
    var showScanner by remember { mutableStateOf(false) }
    var editingLineIndex by remember { mutableStateOf<Int?>(null) }
    var historySearch by remember { mutableStateOf("") }
    var historyFilter by remember { mutableStateOf("ALL") }
    var detailInvoice by remember { mutableStateOf<Invoice?>(null) }
    var paymentInvoice by remember { mutableStateOf<Invoice?>(null) }
    var cancelTarget by remember { mutableStateOf<Invoice?>(null) }

    val productsById = remember(products) { products.associateBy { it.id } }
    val existingNumbers = remember(invoices) { invoices.map { it.invoiceNumber }.toSet() }
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy • HH:mm", Locale.US) }

    fun resetCart() {
        editingDraft = null
        cartItems.clear()
        selectedCustomer = null
        customerNameInput = "Walk-in Customer"
        customerPhoneInput = ""
        invDiscountType = InvoiceDiscountType.FIXED
        invDiscountText = "0"
        taxText = "0"
        deliveryText = "0"
        paidText = ""
        payFullToggle = true
        paymentMethod = PaymentMethod.CASH
        notes = ""
    }

    fun loadDraftIntoCart(inv: Invoice) {
        editingDraft = inv
        cartItems.clear()
        cartItems.addAll(inv.items.map(BillingEngine::normalizeLineItem))
        selectedCustomer = customers.firstOrNull { it.id == inv.customerId }
        customerNameInput = inv.customerName
        customerPhoneInput = inv.customerPhone
        invDiscountType = InvoiceDiscountType.fromRaw(inv.invoiceDiscountType)
        invDiscountText = if (inv.invoiceDiscountValue == 0.0) "0" else inv.invoiceDiscountValue.toBigDecimal().stripTrailingZeros().toPlainString()
        taxText = if (inv.taxPercent == 0.0) "0" else inv.taxPercent.toBigDecimal().stripTrailingZeros().toPlainString()
        deliveryText = if (inv.deliveryCharge == 0.0) "0" else inv.deliveryCharge.toBigDecimal().stripTrailingZeros().toPlainString()
        payFullToggle = inv.dueAmount <= 0.009
        paidText = if (payFullToggle) "" else inv.paidAmount.toBigDecimal().stripTrailingZeros().toPlainString()
        paymentMethod = PaymentMethod.fromRaw(inv.paymentMethod)
        notes = inv.notes
        activeTab = 0
    }

    fun addProductToCart(prod: Product, variant: String = "") {
        if (cartItems.size >= BillingEngine.MAX_LINE_ITEMS) {
            onMessage("Maximum ${BillingEngine.MAX_LINE_ITEMS} items per invoice reached.")
            return
        }
        val currentTotalForProduct = cartItems.filter { it.productId == prod.id }.sumOf { it.quantity }
        val idx = cartItems.indexOfFirst { it.productId == prod.id && it.variant == variant }
        if (idx >= 0) {
            val cur = cartItems[idx]
            val nextTotal = currentTotalForProduct + 1L
            if (prod.stock < nextTotal) {
                onMessage("Only ${prod.stock} ${prod.unit} available for '${prod.name}' (already $currentTotalForProduct in cart).")
                return
            }
            cartItems[idx] = BillingEngine.normalizeLineItem(cur.copy(quantity = cur.quantity + 1L))
        } else {
            if (prod.stock <= currentTotalForProduct) {
                onMessage("'${prod.name}' has ${prod.stock} ${prod.unit} available ($currentTotalForProduct in cart). You can still save as Draft.")
            }
            val line = BillingEngine.normalizeLineItem(
                InvoiceLineItem(
                    productId = prod.id,
                    productName = prod.name,
                    sku = prod.sku,
                    barcode = prod.barcode,
                    variant = variant,
                    unit = prod.unit.ifBlank { "pcs" },
                    quantity = 1L,
                    unitPrice = prod.discountedPrice,
                    costPrice = prod.purchasePrice
                )
            )
            cartItems.add(line)
        }
    }

    val invDiscVal = invDiscountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val taxVal = taxText.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0
    val delivVal = deliveryText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val rawTotals = BillingEngine.calculateTotals(
        items = cartItems.toList(),
        invoiceDiscountType = invDiscountType,
        invoiceDiscountValue = invDiscVal,
        taxPercent = taxVal,
        deliveryCharge = delivVal,
        paidAmount = 0.0
    )
    val effectivePaid = if (payFullToggle) rawTotals.grandTotal else (paidText.toDoubleOrNull() ?: 0.0).coerceIn(0.0, rawTotals.grandTotal)
    val totals = BillingEngine.calculateTotals(
        items = cartItems.toList(),
        invoiceDiscountType = invDiscountType,
        invoiceDiscountValue = invDiscVal,
        taxPercent = taxVal,
        deliveryCharge = delivVal,
        paidAmount = effectivePaid
    )

    Column {
        TabRow(selectedTabIndex = activeTab) {
            Tab(
                selected = activeTab == 0,
                onClick = { activeTab = 0 },
                text = { Text("${strings.newInvoice} (${cartItems.size})") }
            )
            Tab(
                selected = activeTab == 1,
                onClick = { activeTab = 1 },
                text = { Text("Invoices (${invoices.size})") }
            )
        }

        // Compact invoice template bar & Customize shortcut
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(onClick = onOpenInvoiceCustomizer) {
                Text("Customize Invoice")
            }
            if (invoiceTemplates.isNotEmpty()) {
                invoiceTemplates.forEach { tpl ->
                    FilterChip(
                        selected = activeTemplate.id == tpl.id,
                        onClick = { selectedTemplateId = tpl.id },
                        label = { Text(if (tpl.isDefault) "${tpl.name} ★" else tpl.name) }
                    )
                }
            }
        }

        if (activeTab == 0) {
            if (!canCreate) {
                Column(modifier = Modifier.padding(16.dp)) {
                    EmptyCatalogCard(
                        title = "Billing Restricted",
                        subtitle = "Your role (${currentRole.displayName}) cannot create or complete invoices. Ask the Business Owner to update your permissions."
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header bar: Draft indicator + quick add/scan
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { showProductPicker = true },
                                modifier = Modifier.weight(1f).testTag("billing_add_product_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.AddShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add Product")
                            }
                            OutlinedButton(
                                onClick = { showScanner = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("billing_scan_btn")
                            ) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Scan")
                            }
                        }
                        editingDraft?.let { d ->
                            Spacer(Modifier.height(6.dp))
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = Amber600.copy(alpha = 0.14f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Editing Draft: ${d.invoiceNumber}", style = MaterialTheme.typography.labelMedium, color = Amber600, fontWeight = FontWeight.Bold)
                                    TextButton(onClick = { resetCart() }) { Text("New Blank") }
                                }
                            }
                        }
                    }

                    // Customer Selector
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Person, contentDescription = null, tint = Sky500, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Customer", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    }
                                    TextButton(onClick = { showCustomerPicker = true }) {
                                        Text(if (selectedCustomer == null) "Select Saved" else "Change")
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = customerNameInput,
                                        onValueChange = { customerNameInput = it; selectedCustomer = null },
                                        label = { Text("Name") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = customerPhoneInput,
                                        onValueChange = { customerPhoneInput = it },
                                        label = { Text("Phone") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                        modifier = Modifier.weight(0.9f)
                                    )
                                }
                            }
                        }
                    }

                    // Cart line items
                    if (cartItems.isEmpty()) {
                        item {
                            EmptyCatalogCard(
                                title = "Empty Invoice Cart",
                                subtitle = "Search inventory or scan a product barcode to add up to ${BillingEngine.MAX_LINE_ITEMS} items to one invoice."
                            )
                        }
                    } else {
                        items(cartItems.indices.toList(), key = { idx -> "${cartItems[idx].productId}_${cartItems[idx].variant}_$idx" }) { idx ->
                            val line = cartItems[idx]
                            val avail = productsById[line.productId]?.stock
                            val lowWarn = avail != null && avail < line.quantity
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, if (lowWarn) Crimson600 else MaterialTheme.colorScheme.outline)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "${idx + 1}. ${line.productName}" + (if (line.variant.isNotBlank()) " • ${line.variant}" else ""),
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                "${line.sku} • ${CurrencyFormatter.format(line.unitPrice, business.currency)} / ${line.unit}" +
                                                    (if (avail != null) " • Stock: $avail" else ""),
                                                fontFamily = JetBrainsMono,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (lowWarn) Crimson600 else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            CurrencyFormatter.format(line.lineTotal, business.currency),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Sky500
                                        )
                                    }
                                    if (line.lineDiscountAmount > 0.0) {
                                        Text(
                                            "Discount: -${CurrencyFormatter.format(line.lineDiscountAmount, business.currency)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Emerald600
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(onClick = {
                                                if (line.quantity > 1L) {
                                                    cartItems[idx] = BillingEngine.normalizeLineItem(line.copy(quantity = line.quantity - 1L))
                                                }
                                            }) {
                                                Icon(Icons.Default.Remove, contentDescription = "Decrease quantity", modifier = Modifier.size(18.dp))
                                            }
                                            Text("${line.quantity}", fontWeight = FontWeight.Bold, fontFamily = JetBrainsMono)
                                            IconButton(onClick = {
                                                val prod = productsById[line.productId]
                                                if (prod != null) {
                                                    val totalInCart = cartItems.filter { it.productId == prod.id }.sumOf { it.quantity }
                                                    if (totalInCart + 1L > prod.stock) {
                                                        onMessage("Stock limit reached: only ${prod.stock} ${prod.unit} of '${prod.name}' available.")
                                                        return@IconButton
                                                    }
                                                }
                                                cartItems[idx] = BillingEngine.normalizeLineItem(line.copy(quantity = line.quantity + 1L))
                                            }) {
                                                Icon(Icons.Default.Add, contentDescription = "Increase quantity", modifier = Modifier.size(18.dp))
                                            }
                                        }
                                        Row {
                                            IconButton(onClick = { editingLineIndex = idx }) {
                                                Icon(Icons.Default.Edit, contentDescription = "Edit line price or discount", modifier = Modifier.size(18.dp))
                                            }
                                            IconButton(onClick = { cartItems.removeAt(idx) }) {
                                                Icon(Icons.Default.DeleteOutline, contentDescription = "Remove line item", tint = Crimson600, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Adjustments & Payment Card
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Totals & Payment", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("Inv. Disc:", style = MaterialTheme.typography.labelMedium)
                                    InvoiceDiscountType.entries.forEach { t ->
                                        FilterChip(
                                            selected = invDiscountType == t,
                                            onClick = { invDiscountType = t },
                                            label = { Text(if (t == InvoiceDiscountType.FIXED) CurrencyFormatter.symbolFor(business.currency) else "%") }
                                        )
                                    }
                                    OutlinedTextField(
                                        value = invDiscountText,
                                        onValueChange = { invDiscountText = it },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = taxText,
                                        onValueChange = { taxText = it },
                                        label = { Text(strings.taxVat) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = deliveryText,
                                        onValueChange = { deliveryText = it },
                                        label = { Text("${strings.deliveryCharge} (${business.currency})") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Text("Payment Method", style = MaterialTheme.typography.labelMedium)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    PaymentMethod.entries.forEach { pm ->
                                        FilterChip(
                                            selected = paymentMethod == pm,
                                            onClick = { paymentMethod = pm },
                                            label = { Text(pm.displayName) }
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    FilterChip(
                                        selected = payFullToggle,
                                        onClick = { payFullToggle = true; paidText = "" },
                                        label = { Text("Full Paid") }
                                    )
                                    FilterChip(
                                        selected = !payFullToggle,
                                        onClick = { payFullToggle = false },
                                        label = { Text("Partial / Due") }
                                    )
                                    if (!payFullToggle) {
                                        OutlinedTextField(
                                            value = paidText,
                                            onValueChange = { paidText = it },
                                            label = { Text(strings.paidAmount) },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = notes,
                                    onValueChange = { notes = it },
                                    label = { Text("Invoice Note (optional)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                HorizontalDivider()
                                SummaryLine(strings.subtotalLabel, CurrencyFormatter.format(totals.subtotal, business.currency))
                                if (totals.invoiceDiscountAmount > 0.0) {
                                    SummaryLine("Invoice Discount", "-${CurrencyFormatter.format(totals.invoiceDiscountAmount, business.currency)}")
                                }
                                if (totals.taxAmount > 0.0) {
                                    SummaryLine("VAT / Tax ($taxVal%)", CurrencyFormatter.format(totals.taxAmount, business.currency))
                                }
                                if (totals.deliveryCharge > 0.0) {
                                    SummaryLine("Delivery", CurrencyFormatter.format(totals.deliveryCharge, business.currency))
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(strings.grandTotalLabel, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(CurrencyFormatter.format(totals.grandTotal, business.currency), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = Sky500)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${strings.paidAmount}: ${CurrencyFormatter.format(totals.paidAmount, business.currency)}", style = MaterialTheme.typography.bodySmall, color = Emerald600)
                                    Text("${strings.dueAmount}: ${CurrencyFormatter.format(totals.dueAmount, business.currency)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = if (totals.dueAmount > 0.0) Crimson600 else Emerald600)
                                }
                                Spacer(Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        enabled = cartItems.isNotEmpty() && !isSubmitting,
                                        onClick = {
                                            val invNum = editingDraft?.invoiceNumber?.takeIf { it.isNotBlank() }
                                                ?: BillingEngine.generateInvoiceNumber(existingNumbers)
                                            val inv = BillingEngine.buildInvoiceFromCart(
                                                existing = editingDraft,
                                                invoiceNumber = invNum,
                                                businessId = business.id,
                                                ownerId = business.ownerId,
                                                memberUids = business.memberUids,
                                                currency = business.currency,
                                                customerId = selectedCustomer?.id.orEmpty(),
                                                customerName = customerNameInput,
                                                customerPhone = customerPhoneInput,
                                                items = cartItems.toList(),
                                                invoiceDiscountType = invDiscountType,
                                                invoiceDiscountValue = invDiscVal,
                                                taxPercent = taxVal,
                                                deliveryCharge = delivVal,
                                                paidAmount = effectivePaid,
                                                paymentMethod = paymentMethod.name,
                                                notes = notes,
                                                createdBy = currentUserId,
                                                status = InvoiceStatus.DRAFT.name
                                            ).copy(invoiceTemplateId = activeTemplate.id)
                                            onSaveDraft(inv) {
                                                resetCart()
                                                activeTab = 1
                                            }
                                        },
                                        modifier = Modifier.weight(1f).height(50.dp).testTag("billing_save_draft_btn"),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(strings.saveDraft)
                                    }
                                    Button(
                                        enabled = cartItems.isNotEmpty() && !isSubmitting,
                                        onClick = {
                                            val stockErr = BillingEngine.validateStockAvailability(cartItems.toList(), productsById)
                                            if (stockErr != null) {
                                                onMessage(stockErr)
                                                return@Button
                                            }
                                            val invNum = editingDraft?.invoiceNumber?.takeIf { it.isNotBlank() }
                                                ?: BillingEngine.generateInvoiceNumber(existingNumbers)
                                            val inv = BillingEngine.buildInvoiceFromCart(
                                                existing = editingDraft,
                                                invoiceNumber = invNum,
                                                businessId = business.id,
                                                ownerId = business.ownerId,
                                                memberUids = business.memberUids,
                                                currency = business.currency,
                                                customerId = selectedCustomer?.id.orEmpty(),
                                                customerName = customerNameInput,
                                                customerPhone = customerPhoneInput,
                                                items = cartItems.toList(),
                                                invoiceDiscountType = invDiscountType,
                                                invoiceDiscountValue = invDiscVal,
                                                taxPercent = taxVal,
                                                deliveryCharge = delivVal,
                                                paidAmount = effectivePaid,
                                                paymentMethod = paymentMethod.name,
                                                notes = notes,
                                                createdBy = currentUserId,
                                                status = InvoiceStatus.COMPLETED.name
                                            ).copy(invoiceTemplateId = activeTemplate.id)
                                            onCompleteInvoice(inv) {
                                                resetCart()
                                                activeTab = 1
                                            }
                                        },
                                        modifier = Modifier.weight(1.2f).height(50.dp).testTag("billing_complete_sale_btn"),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        if (isSubmitting) {
                                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                        } else {
                                            Icon(Icons.Default.ShoppingCartCheckout, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(strings.completeSale)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(20.dp)) }
                }
            }
        } else {
            val filtered = remember(invoices, historySearch, historyFilter) {
                invoices.sortedByDescending { it.createdAt?.seconds ?: 0L }.filter { inv ->
                    val matchStatus = historyFilter == "ALL" || inv.status == historyFilter ||
                        (historyFilter == "DUE" && inv.status == "COMPLETED" && inv.dueAmount > 0.009)
                    val q = historySearch.trim().lowercase()
                    val matchQ = q.isEmpty() ||
                        inv.invoiceNumber.lowercase().contains(q) ||
                        inv.customerName.lowercase().contains(q) ||
                        inv.customerPhone.lowercase().contains(q)
                    matchStatus && matchQ
                }
            }
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = historySearch,
                        onValueChange = { historySearch = it },
                        placeholder = { Text("Search invoice #, customer, phone") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("ALL", "COMPLETED", "DRAFT", "DUE", "CANCELLED").forEach { f ->
                            FilterChip(selected = historyFilter == f, onClick = { historyFilter = f }, label = { Text(f) })
                        }
                    }
                }
                if (filtered.isEmpty()) {
                    item {
                        EmptyCatalogCard(
                            title = "No Invoices Yet",
                            subtitle = "Create a multi-product draft or completed sale from the New Invoice tab."
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { inv ->
                        val stColor = when (inv.status) {
                            "COMPLETED" -> Emerald600
                            "DRAFT" -> Amber600
                            else -> Crimson600
                        }
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(inv.invoiceNumber, fontFamily = JetBrainsMono, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text("${inv.customerName} • ${inv.createdAt?.toDate()?.let(dateFmt::format) ?: "Just now"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(CurrencyFormatter.format(inv.grandTotal, inv.currency), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Sky500)
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    StatusPill(inv.status, stColor)
                                    StatusPill("${inv.itemCount} items", Sky500)
                                    if (inv.status == "COMPLETED") {
                                        StatusPill(inv.paymentStatus, if (inv.dueAmount <= 0.009) Emerald600 else Amber600)
                                    }
                                    if (inv.dueAmount > 0.009 && inv.status == "COMPLETED") {
                                        Text("Due ${CurrencyFormatter.format(inv.dueAmount, inv.currency)}", style = MaterialTheme.typography.labelSmall, color = Crimson600, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    IconButton(onClick = { detailInvoice = inv }) {
                                        Icon(Icons.Default.Info, contentDescription = "View invoice", modifier = Modifier.size(20.dp))
                                    }
                                    if (inv.status == "DRAFT" && canCreate) {
                                        IconButton(onClick = { loadDraftIntoCart(inv) }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit draft", modifier = Modifier.size(20.dp))
                                        }
                                        IconButton(onClick = { onDeleteDraft(inv.id) }) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete draft", tint = Crimson600, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                    if (inv.status == "COMPLETED" && inv.dueAmount > 0.009 && canCreate) {
                                        IconButton(onClick = { paymentInvoice = inv }) {
                                            Icon(Icons.Default.Payments, contentDescription = "Record payment", tint = Emerald600, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                    IconButton(onClick = {
                                        val file = exportInvoiceFile(inv)
                                        PdfEngine.sharePdf(context, file)
                                    }) {
                                        Icon(Icons.Default.PictureAsPdf, contentDescription = "Download invoice PDF", modifier = Modifier.size(20.dp))
                                    }
                                    IconButton(onClick = {
                                        val file = exportInvoiceFile(inv)
                                        PdfEngine.printPdf(context, file, inv.invoiceNumber)
                                    }) {
                                        Icon(Icons.Default.Print, contentDescription = "Print invoice", modifier = Modifier.size(20.dp))
                                    }
                                    if (inv.status != "CANCELLED" && canCancel) {
                                        IconButton(onClick = { cancelTarget = inv }) {
                                            Icon(Icons.Default.Cancel, contentDescription = "Cancel invoice", tint = Crimson600, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showProductPicker) {
        ProductCartPickerDialog(
            products = products,
            currency = business.currency,
            onPick = { prod, variant -> addProductToCart(prod, variant) },
            onDismiss = { showProductPicker = false }
        )
    }

    if (showCustomerPicker) {
        CustomerPickerDialog(
            customers = customers,
            currency = business.currency,
            onPick = { cust ->
                selectedCustomer = cust
                customerNameInput = cust.name
                customerPhoneInput = cust.phone
                showCustomerPicker = false
            },
            onDismiss = { showCustomerPicker = false }
        )
    }

    if (showScanner) {
        BarcodeScannerDialog(
            title = "Scan Product to Cart",
            onCodeScanned = { code ->
                val match = products.firstOrNull {
                    it.barcode.equals(code, ignoreCase = true) ||
                        it.sku.equals(code, ignoreCase = true) ||
                        it.productCode.equals(code, ignoreCase = true)
                }
                if (match != null) {
                    addProductToCart(match)
                    onMessage("Added ${match.name} to invoice.")
                } else {
                    onMessage("No product matched code '$code'.")
                }
                showScanner = false
            },
            onDismiss = { showScanner = false }
        )
    }

    editingLineIndex?.let { idx ->
        cartItems.getOrNull(idx)?.let { line ->
            LineItemEditDialog(
                item = line,
                currency = business.currency,
                onDismiss = { editingLineIndex = null },
                onSave = { updated ->
                    cartItems[idx] = BillingEngine.normalizeLineItem(updated)
                    editingLineIndex = null
                }
            )
        }
    }

    detailInvoice?.let { inv ->
        InvoiceDetailDialog(
            invoice = inv,
            onDownloadPdf = {
                val file = exportInvoiceFile(inv)
                PdfEngine.sharePdf(context, file)
            },
            onPrint = {
                val file = exportInvoiceFile(inv)
                PdfEngine.printPdf(context, file, inv.invoiceNumber)
            },
            onDismiss = { detailInvoice = null }
        )
    }

    paymentInvoice?.let { inv ->
        RecordPaymentDialog(
            invoice = inv,
            onDismiss = { paymentInvoice = null },
            onConfirm = { amt, method ->
                onRecordPayment(inv.id, amt, method)
                paymentInvoice = null
            }
        )
    }

    cancelTarget?.let { inv ->
        CancelInvoiceDialog(
            invoice = inv,
            onDismiss = { cancelTarget = null },
            onConfirm = { reason ->
                onCancelInvoice(inv, reason)
                cancelTarget = null
            }
        )
    }
}

@Composable
private fun SummaryLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
    }
}
