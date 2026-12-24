package com.example.util

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Formatters {
    private val usdFormat: NumberFormat
        get() = NumberFormat.getCurrencyInstance(Locale.US).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }

    private val shortDateFormat: SimpleDateFormat
        get() = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

    private val compactDateFormat: SimpleDateFormat
        get() = SimpleDateFormat("dd MMM", Locale.getDefault())

    fun money(amount: Double): String = usdFormat.format(amount)

    fun date(millis: Long): String = shortDateFormat.format(Date(millis))

    fun dateCompact(millis: Long): String = compactDateFormat.format(Date(millis))

    fun quantity(qty: Double): String {
        return if (qty % 1.0 == 0.0) {
            qty.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", qty).trimEnd('0').trimEnd('.')
        }
    }

    fun safeFileName(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9_-]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .ifBlank { "Quotation" }
}
