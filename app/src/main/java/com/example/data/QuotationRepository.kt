package com.example.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class QuotationRepository(
    private val context: Context,
    private val dao: QuotationDao,
    val syncManager: FirestoreSyncManager
) {
    fun observeQuotations(ownerUid: String): Flow<List<QuotationWithItems>> =
        dao.observeQuotationsForOwner(ownerUid)

    fun observePriceList(ownerUid: String): Flow<List<PriceListItemEntity>> =
        dao.observePriceListForOwner(ownerUid)

    fun observeSettings(ownerUid: String): Flow<BusinessSettingsEntity> =
        dao.observeSettingsForOwner(ownerUid).map {
            it ?: BusinessSettingsEntity(ownerUid = ownerUid)
        }

    fun observePendingSyncCount(ownerUid: String): Flow<Int> = combine(
        dao.observePendingQuoteCount(ownerUid),
        dao.observePendingPriceCount(ownerUid),
        dao.observePendingSettingsCount(ownerUid)
    ) { q, p, s -> q + p + s }

    suspend fun ensureSeededForOwner(ownerUid: String) {
        val existingSettings = dao.getSettingsOnce(ownerUid)
        if (existingSettings == null) {
            dao.upsertSettings(
                BusinessSettingsEntity(
                    ownerUid = ownerUid,
                    profileCompleted = false,
                    syncPending = false
                )
            )
        }
        if (dao.priceListCount(ownerUid) == 0) {
            val seeds = QuotationConstants.preloadedPriceList().map { item ->
                item.copy(
                    id = 0L,
                    ownerUid = ownerUid,
                    remoteId = newRemoteId("p"),
                    updatedAtMillis = System.currentTimeMillis(),
                    syncPending = ownerUid != GUEST_OWNER_UID,
                    deletedLocally = false
                )
            }
            dao.insertPriceItems(seeds)
        } else if (!dao.priceItemExistsByName(ownerUid, "Custom carpentry design")) {
            dao.insertPriceItem(
                PriceListItemEntity(
                    ownerUid = ownerUid,
                    remoteId = newRemoteId("p"),
                    name = "Custom carpentry design",
                    category = "Carpentry",
                    unit = "each",
                    defaultPrice = 85.0,
                    isPreloaded = true,
                    updatedAtMillis = System.currentTimeMillis(),
                    syncPending = ownerUid != GUEST_OWNER_UID,
                    deletedLocally = false
                )
            )
        }
    }

    /**
     * Imports any offline guest data (quotations, price list edits, business profile)
     * into the authenticated Google user's isolated account so zero offline work is lost.
     */
    suspend fun importGuestDataIntoAccount(targetUid: String): Int {
        if (targetUid == GUEST_OWNER_UID || targetUid.isBlank()) return 0
        var importedCount = 0

        val guestSettings = dao.getSettingsOnce(GUEST_OWNER_UID)
        val userSettings = dao.getSettingsOnce(targetUid)
        if (guestSettings != null && guestSettings.profileCompleted &&
            (userSettings == null || !userSettings.profileCompleted)
        ) {
            dao.upsertSettings(
                guestSettings.copy(
                    ownerUid = targetUid,
                    syncPending = true,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
            importedCount++
        }

        // Import guest quotations under fresh remote IDs owned by targetUid
        val guestQuotes = dao.getAllActiveQuotationsOnce(GUEST_OWNER_UID)
        for (qwi in guestQuotes) {
            val copiedEntity = qwi.quotation.copy(
                id = 0L,
                ownerUid = targetUid,
                remoteId = newRemoteId("q"),
                syncPending = true,
                deletedLocally = false,
                updatedAtMillis = System.currentTimeMillis()
            )
            dao.saveQuotationWithItems(copiedEntity, qwi.sortedItems, incrementSequenceIfNew = false)
            importedCount++
        }

        // Import custom / edited guest price items that don't collide by name
        val guestPrices = dao.getAllActivePriceItemsOnce(GUEST_OWNER_UID)
        for (p in guestPrices) {
            if (!p.isPreloaded && !dao.priceItemExistsByName(targetUid, p.name)) {
                dao.insertPriceItem(
                    p.copy(
                        id = 0L,
                        ownerUid = targetUid,
                        remoteId = newRemoteId("p"),
                        syncPending = true,
                        deletedLocally = false,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                )
                importedCount++
            }
        }

        if (guestQuotes.isNotEmpty() || (guestSettings?.profileCompleted == true)) {
            dao.clearQuotationsForOwner(GUEST_OWNER_UID)
            dao.clearPriceItemsForOwner(GUEST_OWNER_UID)
            dao.clearSettingsForOwner(GUEST_OWNER_UID)
        }

        return importedCount
    }

    suspend fun getQuotationById(ownerUid: String, id: Long): QuotationWithItems? =
        dao.getQuotationById(id, ownerUid)

    suspend fun getSettingsOnce(ownerUid: String): BusinessSettingsEntity =
        dao.getSettingsOnce(ownerUid) ?: BusinessSettingsEntity(ownerUid = ownerUid).also {
            dao.upsertSettings(it)
        }

    suspend fun generateNextQuoteNumber(ownerUid: String): String {
        val current = getSettingsOnce(ownerUid)
        var seq = current.nextQuoteSeq.coerceAtLeast(1)
        var candidate = formatQuoteNumber(seq)
        while (dao.quoteNumberExists(ownerUid, candidate)) {
            seq++
            candidate = formatQuoteNumber(seq)
        }
        return candidate
    }

    suspend fun saveQuotation(
        ownerUid: String,
        quotation: QuotationEntity,
        items: List<QuotationItemEntity>
    ): Long {
        val now = System.currentTimeMillis()
        val isNew = quotation.id == 0L
        var finalQuote = quotation.copy(
            ownerUid = ownerUid,
            remoteId = quotation.remoteId.ifBlank { newRemoteId("q") },
            updatedAtMillis = now,
            syncPending = ownerUid != GUEST_OWNER_UID,
            deletedLocally = false
        )
        if (isNew && dao.quoteNumberExists(ownerUid, finalQuote.quoteNumber)) {
            finalQuote = finalQuote.copy(quoteNumber = generateNextQuoteNumber(ownerUid))
        }
        return dao.saveQuotationWithItems(
            quotation = finalQuote,
            items = items,
            incrementSequenceIfNew = isNew
        )
    }

    suspend fun updateStatus(ownerUid: String, id: Long, status: QuotationStatus) {
        dao.updateStatus(id, ownerUid, status.name)
    }

    suspend fun deleteQuotation(ownerUid: String, id: Long) {
        if (ownerUid == GUEST_OWNER_UID) {
            dao.hardDeleteQuotation(id, ownerUid)
        } else {
            dao.markQuotationDeleted(id, ownerUid)
        }
    }

    suspend fun duplicateQuotation(ownerUid: String, source: QuotationWithItems): Long {
        val settings = getSettingsOnce(ownerUid)
        val now = System.currentTimeMillis()
        val validityMillis = now + settings.defaultValidityDays.coerceAtLeast(1) * 86_400_000L
        val nextNum = generateNextQuoteNumber(ownerUid)
        val copyEntity = source.quotation.copy(
            id = 0L,
            ownerUid = ownerUid,
            remoteId = newRemoteId("q"),
            quoteNumber = nextNum,
            issueDateMillis = now,
            validUntilMillis = validityMillis,
            status = QuotationStatus.DRAFT.name,
            updatedAtMillis = now,
            syncPending = ownerUid != GUEST_OWNER_UID,
            deletedLocally = false
        )
        return dao.saveQuotationWithItems(
            quotation = copyEntity,
            items = source.sortedItems,
            incrementSequenceIfNew = true
        )
    }

    // Price list CRUD
    suspend fun savePriceItem(ownerUid: String, item: PriceListItemEntity): Long {
        val now = System.currentTimeMillis()
        val clean = item.copy(
            ownerUid = ownerUid,
            remoteId = item.remoteId.ifBlank { newRemoteId("p") },
            updatedAtMillis = now,
            syncPending = ownerUid != GUEST_OWNER_UID,
            deletedLocally = false
        )
        return if (clean.id == 0L) {
            dao.insertPriceItem(clean)
        } else {
            dao.updatePriceItem(clean)
            clean.id
        }
    }

    suspend fun deletePriceItem(ownerUid: String, item: PriceListItemEntity) {
        if (ownerUid == GUEST_OWNER_UID) {
            dao.hardDeletePriceItem(item.id, ownerUid)
        } else {
            dao.markPriceItemDeleted(item.id, ownerUid)
        }
    }

    // Business settings
    suspend fun saveSettings(ownerUid: String, settings: BusinessSettingsEntity) {
        val existing = getSettingsOnce(ownerUid)
        dao.upsertSettings(
            settings.copy(
                ownerUid = ownerUid,
                nextQuoteSeq = maxOf(settings.nextQuoteSeq, existing.nextQuoteSeq),
                currency = settings.currency.ifBlank { "USD" },
                syncPending = ownerUid != GUEST_OWNER_UID,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun persistLogoFromUri(ownerUid: String, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val safeUid = ownerUid.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            val dir = File(context.filesDir, "business_assets/$safeUid").apply { mkdirs() }
            val file = File(dir, "business_logo_${System.currentTimeMillis()}.png")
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

    suspend fun persistFloorPlanPhoto(ownerUid: String, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val safeUid = ownerUid.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            val dir = File(context.filesDir, "floor_plans/$safeUid").apply { mkdirs() }
            val file = File(dir, "floor_plan_${System.currentTimeMillis()}.jpg")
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

    /**
     * Permanently removes all local Room records (business profile, quotations,
     * quotation items via CASCADE, price list) and saved logo/floor plan image files
     * belonging strictly to [ownerUid]. Leaves Google Play Billing records intact.
     */
    suspend fun deleteAllLocalDataForOwner(ownerUid: String) = withContext(Dispatchers.IO) {
        dao.clearQuotationsForOwner(ownerUid)
        dao.clearPriceItemsForOwner(ownerUid)
        dao.clearSettingsForOwner(ownerUid)
        val safeUid = ownerUid.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        try {
            File(context.filesDir, "business_assets/$safeUid").deleteRecursively()
        } catch (_: Exception) {
        }
        try {
            File(context.filesDir, "floor_plans/$safeUid").deleteRecursively()
        } catch (_: Exception) {
        }
    }

    companion object {
        fun formatQuoteNumber(seq: Int): String = "Q-%03d".format(seq)
    }
}
