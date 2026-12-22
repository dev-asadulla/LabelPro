package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.AppStrings
import com.example.core.CurrencyFormatter
import com.example.data.model.BillingRecord
import com.example.data.model.Business
import com.example.data.model.Invoice
import com.example.data.model.InvoiceStatus
import com.example.data.model.Product
import com.example.data.model.Subscription
import com.example.data.model.SubscriptionPlan
import com.example.data.model.UsageCounter
import com.example.ui.components.BusinessLogoAvatar
import com.example.ui.components.MetricKpiCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.state.AppDestination
import com.example.ui.theme.Amber600
import com.example.ui.theme.Crimson600
import com.example.ui.theme.Emerald600
import com.example.ui.theme.PureWhite
import com.example.ui.theme.Sky400
import com.example.ui.theme.Sky500
import com.example.ui.theme.Sky600

@Composable
fun DashboardScreen(
    business: Business,
    products: List<Product>,
    billingRecords: List<BillingRecord>,
    invoices: List<Invoice> = emptyList(),
    usageCounter: UsageCounter?,
    subscription: Subscription?,
    activePlan: SubscriptionPlan?,
    isPlatformAdmin: Boolean,
    strings: AppStrings,
    onNavigate: (AppDestination) -> Unit
) {
    val totalStock = products.sumOf { it.stock }
    val lowStockProducts = products.filter { it.lowStock }
    val labelsGenerated = usageCounter?.labelsGenerated ?: billingRecords.sumOf { it.quantity }
    val pdfLimit = activePlan?.monthlyPdfLimit ?: 20L
    val pdfUsed = usageCounter?.pdfExports ?: 0L
    val productLimit = activePlan?.productLimit ?: 50L
    val completedInvoices = invoices.filter { InvoiceStatus.fromRaw(it.status) == InvoiceStatus.COMPLETED }
    val totalSales = completedInvoices.sumOf { it.grandTotal }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)
    ) {
        // Commercial Hero Workspace Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(Sky600, Sky500)))
                    .padding(18.dp)
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BusinessLogoAvatar(business.logoDataUrl, business.name, size = 48.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = business.name,
                                style = MaterialTheme.typography.headlineSmall,
                                color = PureWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${business.city}, ${business.country} • ${business.currency}",
                                style = MaterialTheme.typography.bodySmall,
                                color = PureWhite.copy(alpha = 0.78f)
                            )
                        }
                        StatusPill(
                            label = if (business.privateOwnerWorkspace) strings.privateWorkspaceBadge else (subscription?.planId ?: business.planId),
                            color = Emerald600
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Monthly PDF Exports", style = MaterialTheme.typography.labelSmall, color = PureWhite.copy(alpha = 0.75f))
                            Text("$pdfUsed / $pdfLimit", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Catalog Capacity", style = MaterialTheme.typography.labelSmall, color = PureWhite.copy(alpha = 0.75f))
                            Text("${products.size} / $productLimit", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { (pdfUsed.toFloat() / pdfLimit.coerceAtLeast(1L)).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                        color = Color(0xFF60A5FA),
                        trackColor = PureWhite.copy(alpha = 0.2f)
                    )
                }
            }
        }

        // Super Admin Quick Portal Banner (only visible to verified platform admin)
        if (isPlatformAdmin) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(AppDestination.SUPER_ADMIN) },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(1.dp, Sky500.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = Sky500)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Super Admin Console", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("Manage tenant workspaces, plans, subscriptions & audit logs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusPill("ADMIN", Sky500)
                    }
                }
            }
        }

        // 2x2 KPI Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricKpiCard(
                        title = strings.totalProducts,
                        value = products.size.toString(),
                        subtitle = "${lowStockProducts.size} low stock",
                        icon = Icons.Default.Inventory2,
                        accent = Sky500,
                        modifier = Modifier.weight(1f)
                    )
                    MetricKpiCard(
                        title = strings.labelsGenerated,
                        value = labelsGenerated.toString(),
                        subtitle = "This period",
                        icon = Icons.Default.Style,
                        accent = Emerald600,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricKpiCard(
                        title = if (completedInvoices.isNotEmpty()) strings.navBilling else strings.billingRecords,
                        value = if (completedInvoices.isNotEmpty()) completedInvoices.size.toString() else billingRecords.size.toString(),
                        subtitle = CurrencyFormatter.format(
                            if (completedInvoices.isNotEmpty()) totalSales else billingRecords.sumOf { it.totalAmount },
                            business.currency
                        ),
                        icon = Icons.Default.ReceiptLong,
                        accent = Color(0xFF7C3AED),
                        modifier = Modifier.weight(1f)
                    )
                    MetricKpiCard(
                        title = strings.currentStock,
                        value = totalStock.toString(),
                        subtitle = "Units on hand",
                        icon = Icons.Default.WarningAmber,
                        accent = if (lowStockProducts.isNotEmpty()) Amber600 else Emerald600,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Quick Actions Strip
        item {
            SectionHeader(title = strings.quickActions)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickActionPill(strings.newInvoice, Icons.Default.PointOfSale, Sky600) {
                    onNavigate(AppDestination.BILLING)
                }
                QuickActionPill(strings.addProduct, Icons.Default.Add, Sky500) {
                    onNavigate(AppDestination.PRODUCTS)
                }
                QuickActionPill(strings.navCustomers, Icons.Default.People, Emerald600) {
                    onNavigate(AppDestination.CUSTOMERS)
                }
                QuickActionPill(strings.navAnalytics, Icons.Default.Analytics, Color(0xFF7C3AED)) {
                    onNavigate(AppDestination.ANALYTICS)
                }
                QuickActionPill(strings.navLabelStudio, Icons.Default.PictureAsPdf, Sky600) {
                    onNavigate(AppDestination.LABEL_STUDIO)
                }
                QuickActionPill(strings.navBarcodeQr, Icons.Default.QrCode2, Emerald600) {
                    onNavigate(AppDestination.BARCODE_QR)
                }
                QuickActionPill(strings.navInventory, Icons.Default.Inventory2, Amber600) {
                    onNavigate(AppDestination.INVENTORY)
                }
            }
        }

        // Low Stock Alert Panel
        if (lowStockProducts.isNotEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, Crimson600.copy(alpha = 0.25f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.WarningAmber, contentDescription = null, tint = Crimson600)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "${strings.lowStockAlerts} (${lowStockProducts.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = Crimson600,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        lowStockProducts.take(3).forEach { prod ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(prod.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text("${prod.stock} ${prod.unit}", style = MaterialTheme.typography.labelMedium, color = Crimson600, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Recent Activity
        item {
            SectionHeader(
                title = strings.recentActivity,
                subtitle = "Latest label batches & billing snapshots"
            )
        }

        if (billingRecords.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("No label batches generated yet", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Add a product and export your first label PDF in Label Studio.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = { onNavigate(AppDestination.PRODUCTS) },
                            modifier = Modifier.testTag("dashboard_add_product_cta")
                        ) {
                            Text(strings.addProduct)
                        }
                    }
                }
            }
        } else {
            items(billingRecords.sortedByDescending { it.createdAt?.seconds ?: 0L }.take(5), key = { it.id }) { rec ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(Sky500.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Sky500, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rec.productName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${rec.quantity} labels • ${rec.widthMm}×${rec.heightMm} mm • ${rec.templateName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            CurrencyFormatter.format(rec.totalAmount, rec.currency),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun QuickActionPill(
    label: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}
