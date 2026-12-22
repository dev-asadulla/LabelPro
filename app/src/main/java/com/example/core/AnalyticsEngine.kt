package com.example.core

import com.example.data.model.Invoice
import com.example.data.model.InvoiceStatus
import com.example.data.model.Product
import java.util.Calendar

data class ProductSalesRank(
    val productId: String,
    val productName: String,
    val sku: String,
    val unitsSold: Long,
    val revenue: Double
)

data class BusinessAnalyticsSummary(
    val dailySales: Double = 0.0,
    val weeklySales: Double = 0.0,
    val monthlySales: Double = 0.0,
    val totalRevenue: Double = 0.0,
    val estimatedGrossProfit: Double = 0.0,
    val outstandingPayments: Double = 0.0,
    val totalInvoices: Int = 0,
    val completedInvoices: Int = 0,
    val draftInvoices: Int = 0,
    val cancelledInvoices: Int = 0,
    val paidInvoices: Int = 0,
    val unpaidOrPartialInvoices: Int = 0,
    val totalInventoryValueCost: Double = 0.0,
    val totalInventoryValueRetail: Double = 0.0,
    val bestSellers: List<ProductSalesRank> = emptyList(),
    val lowStockProducts: List<Product> = emptyList(),
    val dailyRevenueBuckets: List<Pair<String, Double>> = emptyList()
)

object AnalyticsEngine {

    fun compute(
        invoices: List<Invoice>,
        products: List<Product>,
        nowMs: Long = System.currentTimeMillis()
    ): BusinessAnalyticsSummary {
        val productsById = products.associateBy { it.id }

        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startOfDay = cal.timeInMillis
        val startOfWeek = startOfDay - 6L * 86_400_000L
        val startOfMonth = Calendar.getInstance().apply {
            timeInMillis = startOfDay
            set(Calendar.DAY_OF_MONTH, 1)
        }.timeInMillis

        val activeSales = invoices.filter {
            InvoiceStatus.fromRaw(it.status) == InvoiceStatus.COMPLETED
        }
        val draftCount = invoices.count { InvoiceStatus.fromRaw(it.status) == InvoiceStatus.DRAFT }
        val cancelledCount = invoices.count { InvoiceStatus.fromRaw(it.status) == InvoiceStatus.CANCELLED }

        var daily = 0.0
        var weekly = 0.0
        var monthly = 0.0
        var totalRevenue = 0.0
        var grossProfit = 0.0
        var outstanding = 0.0
        var paidCount = 0
        var dueCount = 0

        val sellerAgg = linkedMapOf<String, ProductSalesRank>()
        val bucketTotals = DoubleArray(7)

        for (inv in activeSales) {
            val ts = inv.createdAt?.toDate()?.time ?: nowMs
            val amount = inv.grandTotal.coerceAtLeast(0.0)
            totalRevenue += amount
            outstanding += inv.dueAmount.coerceAtLeast(0.0)
            if (inv.dueAmount <= 0.009) paidCount++ else dueCount++

            if (ts >= startOfDay) daily += amount
            if (ts >= startOfWeek) weekly += amount
            if (ts >= startOfMonth) monthly += amount

            val daysAgo = ((startOfDay - ts) / 86_400_000L).toInt()
            if (daysAgo in -0..6) {
                val idx = (6 - daysAgo.coerceIn(0, 6))
                bucketTotals[idx] += amount
            }

            var invCost = 0.0
            for (line in inv.items) {
                val knownCost = line.costPrice.takeIf { it > 0.0 }
                    ?: productsById[line.productId]?.purchasePrice
                    ?: 0.0
                invCost += knownCost * line.quantity.coerceAtLeast(0L)

                val key = line.productId.ifBlank { line.sku.ifBlank { line.productName } }
                val prev = sellerAgg[key]
                sellerAgg[key] = ProductSalesRank(
                    productId = line.productId,
                    productName = line.productName,
                    sku = line.sku,
                    unitsSold = (prev?.unitsSold ?: 0L) + line.quantity.coerceAtLeast(0L),
                    revenue = BillingEngine.roundMoney((prev?.revenue ?: 0.0) + line.lineTotal)
                )
            }
            // Profit excludes delivery charge & VAT collected
            val netProductRevenue = (inv.subtotal - inv.invoiceDiscountAmount).coerceAtLeast(0.0)
            grossProfit += (netProductRevenue - invCost)
        }

        val dayLabels = ArrayList<Pair<String, Double>>(7)
        val labelCal = Calendar.getInstance()
        val fmt = java.text.SimpleDateFormat("EEE", java.util.Locale.US)
        for (i in 0 until 7) {
            labelCal.timeInMillis = startOfWeek + i * 86_400_000L
            dayLabels.add(fmt.format(labelCal.time) to BillingEngine.roundMoney(bucketTotals[i]))
        }

        return BusinessAnalyticsSummary(
            dailySales = BillingEngine.roundMoney(daily),
            weeklySales = BillingEngine.roundMoney(weekly),
            monthlySales = BillingEngine.roundMoney(monthly),
            totalRevenue = BillingEngine.roundMoney(totalRevenue),
            estimatedGrossProfit = BillingEngine.roundMoney(grossProfit),
            outstandingPayments = BillingEngine.roundMoney(outstanding),
            totalInvoices = invoices.size,
            completedInvoices = activeSales.size,
            draftInvoices = draftCount,
            cancelledInvoices = cancelledCount,
            paidInvoices = paidCount,
            unpaidOrPartialInvoices = dueCount,
            totalInventoryValueCost = BillingEngine.roundMoney(products.sumOf { it.purchasePrice * it.stock.coerceAtLeast(0L) }),
            totalInventoryValueRetail = BillingEngine.roundMoney(products.sumOf { it.discountedPrice * it.stock.coerceAtLeast(0L) }),
            bestSellers = sellerAgg.values.sortedByDescending { it.revenue }.take(10),
            lowStockProducts = products.filter { it.lowStock }.sortedBy { it.stock },
            dailyRevenueBuckets = dayLabels
        )
    }
}
