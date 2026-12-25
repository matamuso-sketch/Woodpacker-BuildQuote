package com.example.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import java.util.UUID

const val GUEST_OWNER_UID = "guest_local"

fun newRemoteId(prefix: String): String =
    "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(20)}"

@Entity(
    tableName = "quotations",
    indices = [
        Index(value = ["ownerUid"]),
        Index(value = ["ownerUid", "quoteNumber"]),
        Index(value = ["remoteId"], unique = true)
    ]
)
data class QuotationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ownerUid: String = GUEST_OWNER_UID,
    val remoteId: String = newRemoteId("q"),
    val quoteNumber: String,
    val issueDateMillis: Long,
    val validUntilMillis: Long,
    val customerName: String,
    val customerPhone: String,
    val customerAddress: String,
    val status: String = QuotationStatus.DRAFT.name,
    val discountAmount: Double = 0.0,
    val transportCost: Double = 0.0,
    val notesAndTerms: String = "",
    val floorPlanPhotoPath: String? = null,
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val syncPending: Boolean = true,
    val deletedLocally: Boolean = false
)

@Entity(
    tableName = "quotation_items",
    foreignKeys = [
        ForeignKey(
            entity = QuotationEntity::class,
            parentColumns = ["id"],
            childColumns = ["quotationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["quotationId"])]
)
data class QuotationItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val quotationId: Long = 0,
    val description: String,
    val category: String,
    val quantity: Double,
    val unit: String,
    val unitPrice: Double,
    val sortOrder: Int = 0
) {
    val lineTotal: Double
        get() = (quantity * unitPrice).coerceAtLeast(0.0)
}

data class QuotationWithItems(
    @Embedded val quotation: QuotationEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "quotationId"
    )
    val items: List<QuotationItemEntity>
) {
    val sortedItems: List<QuotationItemEntity>
        get() = items.sortedBy { it.sortOrder }

    val subtotal: Double
        get() = items.sumOf { it.lineTotal }

    val grandTotal: Double
        get() = (subtotal - quotation.discountAmount + quotation.transportCost).coerceAtLeast(0.0)

    val statusEnum: QuotationStatus
        get() = QuotationStatus.fromStored(quotation.status)
}

@Entity(
    tableName = "price_list_items",
    indices = [
        Index(value = ["ownerUid"]),
        Index(value = ["remoteId"], unique = true)
    ]
)
data class PriceListItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ownerUid: String = GUEST_OWNER_UID,
    val remoteId: String = newRemoteId("p"),
    val name: String,
    val category: String,
    val unit: String,
    val defaultPrice: Double,
    val isPreloaded: Boolean = false,
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val syncPending: Boolean = true,
    val deletedLocally: Boolean = false
)

@Entity(tableName = "business_settings")
data class BusinessSettingsEntity(
    @PrimaryKey val ownerUid: String = GUEST_OWNER_UID,
    val businessName: String = "",
    val ownerName: String = "",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val logoPath: String? = null,
    val currency: String = "USD",
    val defaultValidityDays: Int = 14,
    val defaultTerms: String = QuotationConstants.DEFAULT_TERMS,
    val nextQuoteSeq: Int = 1,
    val profileCompleted: Boolean = false,
    val syncPending: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)
