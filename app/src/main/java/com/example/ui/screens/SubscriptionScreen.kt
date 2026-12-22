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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.CurrencyFormatter
import com.example.data.model.Business
import com.example.data.model.Subscription
import com.example.data.model.SubscriptionPlan
import com.example.data.model.UsageCounter
import com.example.data.repository.PaymentCheckoutRequest
import com.example.data.repository.PaymentCheckoutResult
import com.example.data.repository.PaymentGatewayRegistry
import com.example.data.repository.PaymentProvider
import com.example.ui.components.StatusPill
import com.example.ui.components.statusColor
import com.example.ui.theme.Sky500

@Composable
fun SubscriptionScreen(
    business: Business,
    subscription: Subscription?,
    plans: List<SubscriptionPlan>,
    usageCounter: UsageCounter?,
    productCount: Int,
    staffCount: Int,
    onMessage: (String) -> Unit
) {
    var billingCycle by remember { mutableStateOf("MONTHLY") }
    var selectedProvider by remember { mutableStateOf(PaymentProvider.SSLCOMMERZ) }

    val currentPlanCode = subscription?.planId ?: business.planId
    val currentPlan = plans.firstOrNull { it.planCode == currentPlanCode }
    val prodLimit = currentPlan?.productLimit ?: 50L
    val pdfLimit = currentPlan?.monthlyPdfLimit ?: 20L
    val barcodeLimit = currentPlan?.barcodeLimit ?: 200L
    val qrLimit = currentPlan?.qrLimit ?: 100L
    val staffLimit = currentPlan?.staffLimit ?: 1L

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("Current Plan: ${currentPlan?.name ?: currentPlanCode}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text("Billing Cycle: ${subscription?.billingCycle ?: "MONTHLY"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusPill(subscription?.status ?: "TRIAL", statusColor(subscription?.status ?: "TRIAL"))
                    }
                    UsageMeterRow("Products", productCount.toLong(), prodLimit)
                    UsageMeterRow("Monthly PDFs", usageCounter?.pdfExports ?: 0L, pdfLimit)
                    UsageMeterRow("Barcodes Generated", usageCounter?.barcodesGenerated ?: 0L, barcodeLimit)
                    UsageMeterRow("QR Codes Generated", usageCounter?.qrGenerated ?: 0L, qrLimit)
                    UsageMeterRow("Staff Accounts", staffCount.toLong(), staffLimit)
                    Text(
                        "Plan changes require server-verified payment webhooks or Super Admin assignment. Customer accounts cannot self-upgrade.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Payment Provider (Webhook-Ready)", style = MaterialTheme.typography.titleSmall)
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PaymentProvider.entries.forEach { p ->
                            FilterChip(selected = selectedProvider == p, onClick = { selectedProvider = p }, label = { Text(p.displayName) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = billingCycle == "MONTHLY", onClick = { billingCycle = "MONTHLY" }, label = { Text("Monthly") })
                        FilterChip(selected = billingCycle == "YEARLY", onClick = { billingCycle = "YEARLY" }, label = { Text("Yearly") })
                    }
                }
            }
        }

        if (plans.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text("No Plans Configured Yet", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Subscription pricing is never hardcoded. A Super Admin can configure Free, Pro, Business, and Enterprise plans in the Super Admin Console.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(plans.filter { it.visible }.sortedBy { it.monthlyPrice }, key = { it.planCode }) { plan ->
                val price = if (billingCycle == "YEARLY") plan.yearlyPrice else plan.monthlyPrice
                val isCurrent = plan.planCode == currentPlanCode
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(if (isCurrent) 2.dp else 1.dp, if (isCurrent) Sky500 else MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(plan.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(
                                "${CurrencyFormatter.format(price, plan.currency)} / ${if (billingCycle == "YEARLY") "yr" else "mo"}",
                                style = MaterialTheme.typography.titleMedium,
                                color = Sky500,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            "${plan.productLimit} products • ${plan.staffLimit} staff • ${plan.monthlyPdfLimit} PDFs/mo • ${plan.trialDays}d trial",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (plan.features.isNotEmpty()) {
                            Text(plan.features.joinToString(" • "), style = MaterialTheme.typography.bodySmall)
                        }
                        if (isCurrent) {
                            OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) { Text("Active Plan") }
                        } else {
                            Button(
                                onClick = {
                                    val result = PaymentGatewayRegistry.adapterFor(selectedProvider)
                                        .initiateCheckout(
                                            PaymentCheckoutRequest(
                                                businessId = business.id,
                                                targetPlanCode = plan.planCode,
                                                billingCycle = billingCycle,
                                                amount = price,
                                                currency = plan.currency,
                                                provider = selectedProvider
                                            )
                                        )
                                    if (result is PaymentCheckoutResult.RequiresServerWebhook) {
                                        onMessage(result.message)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Upgrade via ${selectedProvider.displayName}")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UsageMeterRow(label: String, used: Long, limit: Long) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text("$used / $limit", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
        LinearProgressIndicator(
            progress = { (used.toFloat() / limit.coerceAtLeast(1L)).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp))
        )
    }
}
