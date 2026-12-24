package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface QuotationDao {

    @Transaction
    @Query("SELECT * FROM quotations ORDER BY updatedAtMillis DESC, id DESC")
    fun observeAllQuotations(): Flow<List<QuotationWithItems>>

    @Transaction
    @Query("SELECT * FROM quotations WHERE id = :id")
    fun observeQuotationById(id: Long): Flow<QuotationWithItems?>

    @Transaction
    @Query("SELECT * FROM quotations WHERE id = :id")
    suspend fun getQuotationById(id: Long): QuotationWithItems?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuotation(quotation: QuotationEntity): Long

    @Update
    suspend fun updateQuotation(quotation: QuotationEntity)

    @Query("UPDATE quotations SET status = :status, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM quotations WHERE id = :id")
    suspend fun deleteQuotationById(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<QuotationItemEntity>)

    @Query("DELETE FROM quotation_items WHERE quotationId = :quotationId")
    suspend fun deleteItemsForQuotation(quotationId: Long)

    @Query("SELECT EXISTS(SELECT 1 FROM quotations WHERE quoteNumber = :quoteNumber)")
    suspend fun quoteNumberExists(quoteNumber: String): Boolean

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
            val current = getSettingsOnce() ?: BusinessSettingsEntity()
            upsertSettings(current.copy(nextQuoteSeq = current.nextQuoteSeq + 1))
        }
        return savedId
    }

    // Price list
    @Query("SELECT * FROM price_list_items ORDER BY category ASC, name ASC")
    fun observePriceList(): Flow<List<PriceListItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPriceItem(item: PriceListItemEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPriceItems(items: List<PriceListItemEntity>)

    @Update
    suspend fun updatePriceItem(item: PriceListItemEntity)

    @Delete
    suspend fun deletePriceItem(item: PriceListItemEntity)

    @Query("SELECT COUNT(*) FROM price_list_items")
    suspend fun priceListCount(): Int

    @Query("SELECT EXISTS(SELECT 1 FROM price_list_items WHERE LOWER(name) = LOWER(:name))")
    suspend fun priceItemExistsByName(name: String): Boolean

    // Business settings
    @Query("SELECT * FROM business_settings WHERE id = 1")
    fun observeSettings(): Flow<BusinessSettingsEntity?>

    @Query("SELECT * FROM business_settings WHERE id = 1")
    suspend fun getSettingsOnce(): BusinessSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: BusinessSettingsEntity)
}
