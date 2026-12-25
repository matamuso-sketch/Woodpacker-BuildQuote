package com.example.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.FileProvider
import com.example.data.QuotationWithItems
import java.io.File

object ShareHelper {

    fun shareFile(
        context: Context,
        file: File,
        mimeType: String,
        quotation: QuotationWithItems,
        preferWhatsApp: Boolean,
        businessName: String = ""
    ): String {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val summary = buildShareCaption(quotation, businessName)
        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(
                Intent.EXTRA_SUBJECT,
                buildString {
                    if (businessName.isNotBlank()) append("$businessName - ")
                    append("Quotation ${quotation.quotation.quoteNumber}")
                }
            )
            putExtra(Intent.EXTRA_TEXT, summary)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        if (preferWhatsApp) {
            val waPackage = findInstalledWhatsAppPackage(context)
            if (waPackage != null) {
                val waIntent = Intent(baseIntent).apply { setPackage(waPackage) }
                try {
                    context.startActivity(waIntent)
                    return if (waPackage == "com.whatsapp.w4b") {
                        "Opening WhatsApp Business…"
                    } else {
                        "Opening WhatsApp…"
                    }
                } catch (_: ActivityNotFoundException) {
                    // Fallback to system chooser
                }
            }
        }

        val chooser = Intent.createChooser(baseIntent, "Share Quotation ${quotation.quotation.quoteNumber}")
        return try {
            context.startActivity(chooser)
            if (preferWhatsApp) "WhatsApp not found — opened share menu" else "Opened share menu"
        } catch (_: Exception) {
            "No app available to share this file"
        }
    }

    private fun findInstalledWhatsAppPackage(context: Context): String? {
        val pm = context.packageManager
        val candidates = listOf("com.whatsapp", "com.whatsapp.w4b")
        return candidates.firstOrNull { pkg ->
            try {
                pm.getPackageInfo(pkg, 0)
                true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            }
        }
    }

    private fun buildShareCaption(quotation: QuotationWithItems, businessName: String): String {
        val q = quotation.quotation
        val customer = q.customerName.ifBlank { "Customer" }
        val fromSuffix = if (businessName.isNotBlank()) " from $businessName" else ""
        return "Hello $customer, please find your quotation ${q.quoteNumber}$fromSuffix " +
            "for ${Formatters.money(quotation.grandTotal)} USD " +
            "(valid until ${Formatters.date(q.validUntilMillis)}). Thank you!"
    }
}
