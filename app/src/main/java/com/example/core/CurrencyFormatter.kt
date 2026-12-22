package com.example.core

import java.text.DecimalFormat

object CurrencyFormatter {
    fun symbolFor(code: String): String = when (code.uppercase()) {
        "BDT" -> "৳"
        "USD" -> "$"
        "EUR" -> "€"
        "GBP" -> "£"
        "INR" -> "₹"
        else -> "৳"
    }

    fun format(amount: Double, currencyCode: String = "BDT"): String {
        val sym = symbolFor(currencyCode)
        val df = DecimalFormat("#,##0.##")
        return "$sym${df.format(amount)}"
    }

    val supportedCurrencies = listOf("BDT", "USD", "EUR", "GBP", "INR")
}
