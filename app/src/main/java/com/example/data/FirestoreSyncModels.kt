package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class FirestoreBusinessProfile(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val businessName: String = "",
    val ownerName: String = "",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val currency: String = "USD",
    val defaultValidityDays: Long = 14L,
    val defaultTerms: String = QuotationConstants.DEFAULT_TERMS,
    val nextQuoteSeq: Long = 1L,
    val profileCompleted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreLineItem(
    val description: String = "",
    val category: String = "",
    val quantity: Double = 0.0,
    val unit: String = "",
    val unitPrice: Double = 0.0,
    val sortOrder: Long = 0L
)

@Keep
@IgnoreExtraProperties
data class FirestoreQuotation(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val quoteNumber: String = "",
    val issueDateMillis: Long = 0L,
    val validUntilMillis: Long = 0L,
    val customerName: String = "",
    val customerPhone: String = "",
    val customerAddress: String = "",
    val status: String = QuotationStatus.DRAFT.name,
    val discountAmount: Double = 0.0,
    val transportCost: Double = 0.0,
    val notesAndTerms: String = "",
    val items: List<FirestoreLineItem> = emptyList(),
    val localUpdatedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestorePriceItem(
    @DocumentId val docId: String = "",
    val userId: String = "",
    val name: String = "",
    val category: String = "",
    val unit: String = "",
    val defaultPrice: Double = 0.0,
    val preloaded: Boolean = false,
    val localUpdatedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
