package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.AnalyticsEngine
import com.example.core.CurrencyFormatter
import com.example.data.model.Business
import com.example.data.model.Invoice
import com.example.data.model.Product
import com.example.ui.components.EmptyCatalogCard
import com.example.ui.components.MetricKpiCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.Amber600
import com.example.ui.theme.Crimson600
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Sky500
import com.example.ui.theme.Sky600

@Composable
fun AnalyticsScreen(
    business: Business,
    invoices: List<Invoice>,
    products: List<Product>
) {
    val summary = remember(invoices, products) {
        AnalyticsEngine.compute(invoices, products)
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricKpiCard(
                        "Today Sales",
                        CurrencyFormatter.format(summary.dailySales, business.currency),
                        "Completed invoices",
                        Icons.Default.TrendingUp,
                        Sky500,
                        Modifier.weight(1f)
                    )
                    MetricKpiCard(
                        "Last 7 Days",
                        CurrencyFormatter.format(summary.weeklySales, business.currency),
                        "Rolling week",
                        Icons.Default.Analytics,
                        Sky600,
                        Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricKpiCard(
                        "This Month",
                        CurrencyFormatter.format(summary.monthlySales, business.currency),
                        "Calendar month",
                        Icons.Default.ReceiptLong,
                        Emerald600,
                        Modifier.weight(1f)
                    )
                    MetricKpiCard(
                        "Est. Gross Profit",
                        CurrencyFormatter.format(summary.estimatedGrossProfit, business.currency),
                        "Excl. VAT & delivery",
                        Icons.Default.TrendingUp,
                        Emerald600,
                        Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricKpiCard(
                        "Total Revenue",
                        CurrencyFormatter.format(summary.totalRevenue, business.currency),
                        "${summary.completedInvoices} completed",
                        Icons.Default.AccountBalanceWallet,
                        Sky500,
                        Modifier.weight(1f)
                    )
                    MetricKpiCard(
                        "Outstanding Due",
                        CurrencyFormatter.format(summary.outstandingPayments, business.currency),
                        "${summary.unpaidOrPartialInvoices} unpaid/partial",
                        Icons.Default.WarningAmber,
                        if (summary.outstandingPayments > 0.009) Crimson600 else Emerald600,
                        Modifier.weight(1f)
                    )
                }
            }
        }

        // 7-day Revenue Bar Chart
        item {
            val barColor = MaterialTheme.colorScheme.primary
            val trackColor = MaterialTheme.colorScheme.surfaceVariant
            val maxVal = (summary.dailyRevenueBuckets.maxOfOrNull { it.second } ?: 0.0).coerceAtLeast(1.0)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("7-Day Sales Trend", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Canvas(modifier = Modifier.fillMaxWidth().height(120.dp)) {
                        val count = summary.dailyRevenueBuckets.size.coerceAtLeast(1)
                        val gap = 14.dp.toPx()
                        val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(8f)
                        summary.dailyRevenueBuckets.forEachIndexed { i, (_, value) ->
                            val x = i * (barW + gap)
                            drawRoundRect(
                                color = trackColor,
                                topLeft = Offset(x, 0f),
                                size = Size(barW, size.height),
                                cornerRadius = CornerRadius(12f, 12f)
                            )
                            val frac = (value / maxVal).toFloat().coerceIn(0f, 1f)
                            val bh = (size.height * frac).coerceAtLeast(if (value > 0) 8f else 0f)
                            if (bh > 0f) {
                                drawRoundRect(
                                    color = barColor,
                                    topLeft = Offset(x, size.height - bh),
                                    size = Size(barW, bh),
                                    cornerRadius = CornerRadius(12f, 12f)
                                )
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        summary.dailyRevenueBuckets.forEach { (label, _) ->
                            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Invoice statistics
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Invoice Statistics", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        StatusPill("Completed: ${summary.completedInvoices}", Emerald600)
                        StatusPill("Draft: ${summary.draftInvoices}", Amber600)
                        StatusPill("Cancelled: ${summary.cancelledInvoices}", Crimson600)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Paid in Full: ${summary.paidInvoices}", style = MaterialTheme.typography.bodySmall)
                        Text("With Due: ${summary.unpaidOrPartialInvoices}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        // Best-selling products
        item {
            Text("Best-Selling Products", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        if (summary.bestSellers.isEmpty()) {
            item {
                EmptyCatalogCard("No Sales Data Yet", "Complete invoices in Billing to see live revenue, profit, and best-selling products.")
            }
        } else {
            itemsIndexed(summary.bestSellers, key = { idx, p -> "${p.productId}_${p.sku}_$idx" }) { idx, rank ->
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
                            Text("#${idx + 1} ${rank.productName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("SKU: ${rank.sku.ifBlank { "—" }} • ${rank.unitsSold} units sold", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(CurrencyFormatter.format(rank.revenue, business.currency), fontWeight = FontWeight.Bold, color = Emerald600)
                    }
                }
            }
        }

        if (summary.lowStockProducts.isNotEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                Text("Low-Stock Products (${summary.lowStockProducts.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            itemsIndexed(summary.lowStockProducts.take(10), key = { _, p -> p.id }) { _, prod ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, Crimson600.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(prod.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        StatusPill("${prod.stock} ${prod.unit}", if (prod.stock <= 0L) Crimson600 else Amber600)
                    }
                }
            }
        }
    }
}
