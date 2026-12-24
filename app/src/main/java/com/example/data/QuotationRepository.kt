package com.example.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class QuotationRepository(
    private val context: Context,
    private val dao: QuotationDao
) {
    val allQuotations: Flow<List<QuotationWithItems>> = dao.observeAllQuotations()

    val priceList: Flow<List<PriceListItemEntity>> = dao.observePriceList()

    val settings: Flow<BusinessSettingsEntity> = dao.observeSettings().map {
        it ?: BusinessSettingsEntity()
    }

    suspend fun ensureSeeded() {
        val existingSettings = dao.getSettingsOnce()
        if (existingSettings == null) {
            dao.upsertSettings(BusinessSettingsEntity())
        } else if (existingSettings.businessName == "Zimbabwe Timber & Building") {
            dao.upsertSettings(existingSettings.copy(businessName = "Woodpaker BuildQuote"))
        }
        if (dao.priceListCount() == 0) {
            dao.insertPriceItems(QuotationConstants.preloadedPriceList())
        } else if (!dao.priceItemExistsByName("Custom carpentry design")) {
            dao.insertPriceItem(
                PriceListItemEntity(
                    name = "Custom carpentry design",
                    category = "Carpentry",
                    unit = "each",
                    defaultPrice = 85.0,
                    isPreloaded = true
                )
            )
        }
    }

    suspend fun getQuotationById(id: Long): QuotationWithItems? = dao.getQuotationById(id)

    suspend fun getSettingsOnce(): BusinessSettingsEntity =
        dao.getSettingsOnce() ?: BusinessSettingsEntity().also { dao.upsertSettings(it) }

    suspend fun generateNextQuoteNumber(): String {
        val current = getSettingsOnce()
        var seq = current.nextQuoteSeq.coerceAtLeast(1)
        var candidate = formatQuoteNumber(seq)
        while (dao.quoteNumberExists(candidate)) {
            seq++
            candidate = formatQuoteNumber(seq)
        }
        return candidate
    }

    suspend fun saveQuotation(
        quotation: QuotationEntity,
        items: List<QuotationItemEntity>
    ): Long {
        val now = System.currentTimeMillis()
        val isNew = quotation.id == 0L
        var finalQuote = quotation.copy(updatedAtMillis = now)
        if (isNew && dao.quoteNumberExists(finalQuote.quoteNumber)) {
            finalQuote = finalQuote.copy(quoteNumber = generateNextQuoteNumber())
        }
        return dao.saveQuotationWithItems(
            quotation = finalQuote,
            items = items,
            incrementSequenceIfNew = isNew
        )
    }

    suspend fun updateStatus(id: Long, status: QuotationStatus) {
        dao.updateStatus(id, status.name)
    }

    suspend fun deleteQuotation(id: Long) {
        dao.deleteQuotationById(id)
    }

    suspend fun duplicateQuotation(source: QuotationWithItems): Long {
        val settings = getSettingsOnce()
        val now = System.currentTimeMillis()
        val validityMillis = now + settings.defaultValidityDays.coerceAtLeast(1) * 86_400_000L
        val nextNum = generateNextQuoteNumber()
        val copyEntity = source.quotation.copy(
            id = 0L,
            quoteNumber = nextNum,
            issueDateMillis = now,
            validUntilMillis = validityMillis,
            status = QuotationStatus.DRAFT.name,
            updatedAtMillis = now
        )
        return dao.saveQuotationWithItems(
            quotation = copyEntity,
            items = source.sortedItems,
            incrementSequenceIfNew = true
        )
    }

    // Price list CRUD
    suspend fun savePriceItem(item: PriceListItemEntity): Long {
        return if (item.id == 0L) {
            dao.insertPriceItem(item)
        } else {
            dao.updatePriceItem(item)
            item.id
        }
    }

    suspend fun deletePriceItem(item: PriceListItemEntity) {
        dao.deletePriceItem(item)
    }

    suspend fun resetPreloadedPrices() {
        dao.insertPriceItems(QuotationConstants.preloadedPriceList())
    }

    // Business settings
    suspend fun saveSettings(settings: BusinessSettingsEntity) {
        val existing = getSettingsOnce()
        dao.upsertSettings(
            settings.copy(
                id = 1,
                nextQuoteSeq = existing.nextQuoteSeq
            )
        )
    }

    suspend fun persistLogoFromUri(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.filesDir, "business_assets").apply { mkdirs() }
            val file = File(dir, "business_logo_${System.currentTimeMillis()}.png")
            // Clean previous logo files
            dir.listFiles()?.forEach { old -> if (old.name.startsWith("business_logo_")) old.delete() }
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(file).use { output ->
                    input.copyTo(output)
                }
            }
            if (file.exists() && file.length() > 0) file.absolutePath else null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun removeLogoFile(path: String?) = withContext(Dispatchers.IO) {
        if (!path.isNullOrBlank()) {
            try {
                File(path).takeIf { it.exists() }?.delete()
            } catch (_: Exception) {
            }
        }
    }

    companion object {
        fun formatQuoteNumber(seq: Int): String = "Q-%03d".format(seq)
    }
}
