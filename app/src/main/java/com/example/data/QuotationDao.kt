package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface QuotationDao {

    // --- Quotations (strictly scoped by ownerUid) ---
    @Transaction
    @Query("SELECT * FROM quotations WHERE ownerUid = :ownerUid AND deletedLocally = 0 ORDER BY updatedAtMillis DESC, id DESC")
    fun observeQuotationsForOwner(ownerUid: String): Flow<List<QuotationWithItems>>

    @Transaction
    @Query("SELECT * FROM quotations WHERE id = :id AND ownerUid = :ownerUid AND deletedLocally = 0")
    suspend fun getQuotationById(id: Long, ownerUid: String): QuotationWithItems?

    @Transaction
    @Query("SELECT * FROM quotations WHERE remoteId = :remoteId AND ownerUid = :ownerUid LIMIT 1")
    suspend fun getQuotationByRemoteId(remoteId: String, ownerUid: String): QuotationWithItems?

    @Transaction
    @Query("SELECT * FROM quotations WHERE ownerUid = :ownerUid AND syncPending = 1")
    suspend fun getPendingQuotations(ownerUid: String): List<QuotationWithItems>

    @Transaction
    @Query("SELECT * FROM quotations WHERE ownerUid = :ownerUid AND deletedLocally = 0")
    suspend fun getAllActiveQuotationsOnce(ownerUid: String): List<QuotationWithItems>

    @Query("SELECT COUNT(*) FROM quotations WHERE ownerUid = :ownerUid AND syncPending = 1")
    fun observePendingQuoteCount(ownerUid: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuotation(quotation: QuotationEntity): Long

    @Update
    suspend fun updateQuotation(quotation: QuotationEntity)

    @Query("UPDATE quotations SET status = :status, updatedAtMillis = :updatedAt, syncPending = 1 WHERE id = :id AND ownerUid = :ownerUid")
    suspend fun updateStatus(id: Long, ownerUid: String, status: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE quotations SET deletedLocally = 1, syncPending = 1, updatedAtMillis = :updatedAt WHERE id = :id AND ownerUid = :ownerUid")
    suspend fun markQuotationDeleted(id: Long, ownerUid: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM quotations WHERE id = :id AND ownerUid = :ownerUid")
    suspend fun hardDeleteQuotation(id: Long, ownerUid: String)

    @Query("UPDATE quotations SET syncPending = 0 WHERE id = :id AND ownerUid = :ownerUid")
    suspend fun markQuotationSynced(id: Long, ownerUid: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<QuotationItemEntity>)

    @Query("DELETE FROM quotation_items WHERE quotationId = :quotationId")
    suspend fun deleteItemsForQuotation(quotationId: Long)

    @Query("SELECT EXISTS(SELECT 1 FROM quotations WHERE ownerUid = :ownerUid AND quoteNumber = :quoteNumber AND deletedLocally = 0)")
    suspend fun quoteNumberExists(ownerUid: String, quoteNumber: String): Boolean

    @Transaction
    suspend fun saveQuotationWithItems(
        quotation: QuotationEntity,
        items: List<QuotationItemEntity>,
        incrementSequenceIfNew: Boolean
    ): Long {
        val isNew = quotation.id == 0L
        val savedId = if (isNew) {
            insertQuotation(quotation)
        } else {
            updateQuotation(quotation)
            deleteItemsForQuotation(quotation.id)
            quotation.id
        }
        val normalizedItems = items.mapIndexed { idx, item ->
            item.copy(id = 0, quotationId = savedId, sortOrder = idx)
        }
        if (normalizedItems.isNotEmpty()) {
            insertItems(normalizedItems)
        }
        if (isNew && incrementSequenceIfNew) {
            val current = getSettingsOnce(quotation.ownerUid)
                ?: BusinessSettingsEntity(ownerUid = quotation.ownerUid)
            upsertSettings(
                current.copy(
                    nextQuoteSeq = current.nextQuoteSeq + 1,
                    updatedAtMillis = System.currentTimeMillis(),
                    syncPending = quotation.ownerUid != GUEST_OWNER_UID
                )
            )
        }
        return savedId
    }

    // --- Price List (strictly scoped by ownerUid) ---
    @Query("SELECT * FROM price_list_items WHERE ownerUid = :ownerUid AND deletedLocally = 0 ORDER BY category ASC, name ASC")
    fun observePriceListForOwner(ownerUid: String): Flow<List<PriceListItemEntity>>

    @Query("SELECT * FROM price_list_items WHERE ownerUid = :ownerUid AND deletedLocally = 0")
    suspend fun getAllActivePriceItemsOnce(ownerUid: String): List<PriceListItemEntity>

    @Query("SELECT * FROM price_list_items WHERE ownerUid = :ownerUid AND syncPending = 1")
    suspend fun getPendingPriceItems(ownerUid: String): List<PriceListItemEntity>

    @Query("SELECT * FROM price_list_items WHERE remoteId = :remoteId AND ownerUid = :ownerUid LIMIT 1")
    suspend fun getPriceItemByRemoteId(remoteId: String, ownerUid: String): PriceListItemEntity?

    @Query("SELECT COUNT(*) FROM price_list_items WHERE ownerUid = :ownerUid AND syncPending = 1")
    fun observePendingPriceCount(ownerUid: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPriceItem(item: PriceListItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPriceItems(items: List<PriceListItemEntity>)

    @Update
    suspend fun updatePriceItem(item: PriceListItemEntity)

    @Query("UPDATE price_list_items SET deletedLocally = 1, syncPending = 1, updatedAtMillis = :updatedAt WHERE id = :id AND ownerUid = :ownerUid")
    suspend fun markPriceItemDeleted(id: Long, ownerUid: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM price_list_items WHERE id = :id AND ownerUid = :ownerUid")
    suspend fun hardDeletePriceItem(id: Long, ownerUid: String)

    @Query("UPDATE price_list_items SET syncPending = 0 WHERE id = :id AND ownerUid = :ownerUid")
    suspend fun markPriceItemSynced(id: Long, ownerUid: String)

    @Query("SELECT COUNT(*) FROM price_list_items WHERE ownerUid = :ownerUid AND deletedLocally = 0")
    suspend fun priceListCount(ownerUid: String): Int

    @Query("SELECT EXISTS(SELECT 1 FROM price_list_items WHERE ownerUid = :ownerUid AND LOWER(name) = LOWER(:name) AND deletedLocally = 0)")
    suspend fun priceItemExistsByName(ownerUid: String, name: String): Boolean

    // --- Business Settings (per ownerUid) ---
    @Query("SELECT * FROM business_settings WHERE ownerUid = :ownerUid")
    fun observeSettingsForOwner(ownerUid: String): Flow<BusinessSettingsEntity?>

    @Query("SELECT * FROM business_settings WHERE ownerUid = :ownerUid")
    suspend fun getSettingsOnce(ownerUid: String): BusinessSettingsEntity?

    @Query("SELECT COUNT(*) FROM business_settings WHERE ownerUid = :ownerUid AND syncPending = 1")
    fun observePendingSettingsCount(ownerUid: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: BusinessSettingsEntity)

    @Query("UPDATE business_settings SET syncPending = 0 WHERE ownerUid = :ownerUid")
    suspend fun markSettingsSynced(ownerUid: String)

    // --- Guest Cleanup after Import ---
    @Query("DELETE FROM quotations WHERE ownerUid = :ownerUid")
    suspend fun clearQuotationsForOwner(ownerUid: String)

    @Query("DELETE FROM price_list_items WHERE ownerUid = :ownerUid")
    suspend fun clearPriceItemsForOwner(ownerUid: String)

    @Query("DELETE FROM business_settings WHERE ownerUid = :ownerUid")
    suspend fun clearSettingsForOwner(ownerUid: String)
}
