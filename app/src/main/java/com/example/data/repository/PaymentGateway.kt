package com.example.data.repository

/**
 * Modular payment provider abstraction prepared for server-verified webhooks.
 * Paid subscriptions are NEVER activated purely from client UI callbacks.
 */
enum class PaymentProvider(val displayName: String, val regionNote: String) {
    SSLCOMMERZ("SSLCommerz", "Cards, MFS & Internet Banking (BD)"),
    BKASH("bKash", "Mobile Financial Service (BD)"),
    NAGAD("Nagad", "Mobile Financial Service (BD)"),
    STRIPE("Stripe", "International Cards & Billing")
}

data class PaymentCheckoutRequest(
    val businessId: String,
    val targetPlanCode: String,
    val billingCycle: String,
    val amount: Double,
    val currency: String,
    val provider: PaymentProvider
)

sealed interface PaymentCheckoutResult {
    data class RequiresServerWebhook(
        val provider: PaymentProvider,
        val message: String
    ) : PaymentCheckoutResult
}

interface PaymentGatewayAdapter {
    val provider: PaymentProvider
    fun initiateCheckout(request: PaymentCheckoutRequest): PaymentCheckoutResult
}

class UnconfiguredGatewayAdapter(
    override val provider: PaymentProvider
) : PaymentGatewayAdapter {
    override fun initiateCheckout(request: PaymentCheckoutRequest): PaymentCheckoutResult =
        PaymentCheckoutResult.RequiresServerWebhook(
            provider = provider,
            message = "${provider.displayName} live merchant webhook is not configured yet. Request recorded — a Super Admin can assign ${request.targetPlanCode} for testing or production activation after payment verification."
        )
}

object PaymentGatewayRegistry {
    fun adapterFor(provider: PaymentProvider): PaymentGatewayAdapter =
        UnconfiguredGatewayAdapter(provider)
}
