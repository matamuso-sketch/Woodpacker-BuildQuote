package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed interface SyncState {
    data object Idle : SyncState
    data object Syncing : SyncState
    data class Synced(val timestampMillis: Long) : SyncState
    data class Error(val message: String) : SyncState
}

class FirestoreSyncManager(
    private val db: FirebaseFirestore,
    private val dao: QuotationDao,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context, dao: QuotationDao) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        dao = dao
    )

    private val syncMutex = Mutex()

    suspend fun syncUserData(ownerUid: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (ownerUid == GUEST_OWNER_UID || ownerUid.isBlank()) {
            return@withContext Result.success(Unit)
        }
        val currentUser = auth.currentUser
        if (currentUser == null || currentUser.uid != ownerUid) {
            return@withContext Result.failure(IllegalStateException("Not signed in for cloud sync"))
        }

        syncMutex.withLock {
            try {
                // 1. Push dirty local business profile
                pushBusinessProfile(ownerUid)

                // 2. Push dirty price list items & tombstones
                pushPriceList(ownerUid)

                // 3. Push dirty quotations & tombstones
                pushQuotations(ownerUid)

                // 4. Pull remote updates (never overwriting newer pending local edits)
                pullBusinessProfile(ownerUid)
                pullPriceList(ownerUid)
                pullQuotations(ownerUid)

                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, "users/$ownerUid")
                Result.failure(e)
            }
        }
    }

    private suspend fun pushBusinessProfile(uid: String) {
        val local = dao.getSettingsOnce(uid) ?: return
        if (!local.syncPending || !local.profileCompleted) return
        val path = "users/$uid/business/profile"
        val docRef = db.collection("users").document(uid).collection("business").document("profile")
        try {
            val snap = docRef.get().await()
            val common = mapOf<String, Any?>(
                "businessName" to local.businessName.trim().take(120).ifBlank { "My Business" },
                "ownerName" to local.ownerName.trim().take(100),
                "phone" to local.phone.trim().take(40),
                "email" to local.email.trim().take(120),
                "address" to local.address.trim().take(200),
                "currency" to local.currency.ifBlank { "USD" }.take(10),
                "defaultValidityDays" to local.defaultValidityDays.coerceIn(1, 365).toLong(),
                "defaultTerms" to local.defaultTerms.take(2000),
                "nextQuoteSeq" to local.nextQuoteSeq.coerceIn(1, 1_000_000).toLong(),
                "profileCompleted" to local.profileCompleted,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            if (!snap.exists()) {
                val createPayload = common.toMutableMap().apply {
                    put("userId", uid)
                    put("createdAt", FieldValue.serverTimestamp())
                }
                docRef.set(createPayload).await()
            } else {
                docRef.update(common as Map<String, Any>).await()
            }
            dao.markSettingsSynced(uid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            throw e
        }
    }

    private suspend fun pushPriceList(uid: String) {
        val pending = dao.getPendingPriceItems(uid)
        for (item in pending) {
            val docId = sanitizeRemoteId(item.remoteId)
            val path = "users/$uid/priceList/$docId"
            val docRef = db.collection("users").document(uid).collection("priceList").document(docId)
            try {
                if (item.deletedLocally) {
                    docRef.delete().await()
                    dao.hardDeletePriceItem(item.id, uid)
                } else {
                    val snap = docRef.get().await()
                    val common = mapOf<String, Any>(
                        "name" to item.name.trim().take(120).ifBlank { "Item" },
                        "category" to item.category.trim().take(60).ifBlank { "Other" },
                        "unit" to item.unit.trim().take(30).ifBlank { "each" },
                        "defaultPrice" to item.defaultPrice.coerceIn(0.0, 100_000_000.0),
                        "preloaded" to item.isPreloaded,
                        "localUpdatedAtMillis" to item.updatedAtMillis,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (!snap.exists()) {
                        val createPayload = common.toMutableMap().apply {
                            put("userId", uid)
                            put("createdAt", FieldValue.serverTimestamp())
                        }
                        docRef.set(createPayload).await()
                    } else {
                        docRef.update(common).await()
                    }
                    dao.markPriceItemSynced(item.id, uid)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, path)
                throw e
            }
        }
    }

    private suspend fun pushQuotations(uid: String) {
        val pending = dao.getPendingQuotations(uid)
        for (qwi in pending) {
            val q = qwi.quotation
            val docId = sanitizeRemoteId(q.remoteId)
            val path = "users/$uid/quotations/$docId"
            val docRef = db.collection("users").document(uid).collection("quotations").document(docId)
            try {
                if (q.deletedLocally) {
                    docRef.delete().await()
                    dao.hardDeleteQuotation(q.id, uid)
                } else {
                    val snap = docRef.get().await()
                    val itemsPayload = qwi.sortedItems.take(100).mapIndexed { idx, li ->
                        mapOf<String, Any>(
                            "description" to li.description.take(200),
                            "category" to li.category.take(60),
                            "quantity" to li.quantity.coerceAtLeast(0.0),
                            "unit" to li.unit.take(30),
                            "unitPrice" to li.unitPrice.coerceAtLeast(0.0),
                            "sortOrder" to idx.toLong()
                        )
                    }
                    val common = mapOf<String, Any>(
                        "quoteNumber" to q.quoteNumber.take(40).ifBlank { "Q-001" },
                        "issueDateMillis" to q.issueDateMillis.coerceAtLeast(0L),
                        "validUntilMillis" to q.validUntilMillis.coerceAtLeast(0L),
                        "customerName" to q.customerName.take(140),
                        "customerPhone" to q.customerPhone.take(40),
                        "customerAddress" to q.customerAddress.take(220),
                        "status" to QuotationStatus.fromStored(q.status).name,
                        "discountAmount" to q.discountAmount.coerceIn(0.0, 100_000_000.0),
                        "transportCost" to q.transportCost.coerceIn(0.0, 100_000_000.0),
                        "notesAndTerms" to q.notesAndTerms.take(2500),
                        "items" to itemsPayload,
                        "localUpdatedAtMillis" to q.updatedAtMillis,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (!snap.exists()) {
                        val createPayload = common.toMutableMap().apply {
                            put("userId", uid)
                            put("createdAt", FieldValue.serverTimestamp())
                        }
                        docRef.set(createPayload).await()
                    } else {
                        docRef.update(common).await()
                    }
                    dao.markQuotationSynced(q.id, uid)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, path)
                throw e
            }
        }
    }

    private suspend fun pullBusinessProfile(uid: String) {
        val path = "users/$uid/business/profile"
        try {
            val snap = db.collection("users").document(uid)
                .collection("business").document("profile")
                .get().await()
            if (!snap.exists()) return
            val remote = snap.toObject(
                FirestoreBusinessProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return
            val local = dao.getSettingsOnce(uid)
            if (local == null || !local.syncPending) {
                dao.upsertSettings(
                    BusinessSettingsEntity(
                        ownerUid = uid,
                        businessName = remote.businessName,
                        ownerName = remote.ownerName,
                        phone = remote.phone,
                        email = remote.email,
                        address = remote.address,
                        logoPath = local?.logoPath, // Local device logo copy preserved
                        currency = remote.currency.ifBlank { "USD" },
                        defaultValidityDays = remote.defaultValidityDays.toInt().coerceIn(1, 365),
                        defaultTerms = remote.defaultTerms.ifBlank { QuotationConstants.DEFAULT_TERMS },
                        nextQuoteSeq = maxOf(remote.nextQuoteSeq.toInt(), local?.nextQuoteSeq ?: 1),
                        profileCompleted = remote.profileCompleted || remote.businessName.isNotBlank(),
                        syncPending = false,
                        createdAtMillis = remote.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                        updatedAtMillis = remote.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            throw e
        }
    }

    private suspend fun pullPriceList(uid: String) {
        val path = "users/$uid/priceList"
        try {
            val snapshot = db.collection("users").document(uid)
                .collection("priceList")
                .get().await()
            for (doc in snapshot.documents) {
                val remote = doc.toObject(
                    FirestorePriceItem::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: continue
                val remoteId = doc.id
                val local = dao.getPriceItemByRemoteId(remoteId, uid)
                if (local == null) {
                    dao.insertPriceItem(
                        PriceListItemEntity(
                            ownerUid = uid,
                            remoteId = remoteId,
                            name = remote.name,
                            category = remote.category,
                            unit = remote.unit,
                            defaultPrice = remote.defaultPrice,
                            isPreloaded = remote.preloaded,
                            updatedAtMillis = remote.localUpdatedAtMillis,
                            syncPending = false,
                            deletedLocally = false
                        )
                    )
                } else if (!local.syncPending && remote.localUpdatedAtMillis > local.updatedAtMillis) {
                    dao.updatePriceItem(
                        local.copy(
                            name = remote.name,
                            category = remote.category,
                            unit = remote.unit,
                            defaultPrice = remote.defaultPrice,
                            isPreloaded = remote.preloaded,
                            updatedAtMillis = remote.localUpdatedAtMillis,
                            syncPending = false,
                            deletedLocally = false
                        )
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            throw e
        }
    }

    private suspend fun pullQuotations(uid: String) {
        val path = "users/$uid/quotations"
        try {
            val snapshot = db.collection("users").document(uid)
                .collection("quotations")
                .get().await()
            for (doc in snapshot.documents) {
                val remote = doc.toObject(
                    FirestoreQuotation::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: continue
                val remoteId = doc.id
                val local = dao.getQuotationByRemoteId(remoteId, uid)
                if (local == null || (!local.quotation.syncPending && remote.localUpdatedAtMillis > local.quotation.updatedAtMillis)) {
                    val entity = QuotationEntity(
                        id = local?.quotation?.id ?: 0L,
                        ownerUid = uid,
                        remoteId = remoteId,
                        quoteNumber = remote.quoteNumber,
                        issueDateMillis = remote.issueDateMillis,
                        validUntilMillis = remote.validUntilMillis,
                        customerName = remote.customerName,
                        customerPhone = remote.customerPhone,
                        customerAddress = remote.customerAddress,
                        status = QuotationStatus.fromStored(remote.status).name,
                        discountAmount = remote.discountAmount,
                        transportCost = remote.transportCost,
                        notesAndTerms = remote.notesAndTerms,
                        updatedAtMillis = remote.localUpdatedAtMillis,
                        syncPending = false,
                        deletedLocally = false
                    )
                    val items = remote.items.mapIndexed { idx, li ->
                        QuotationItemEntity(
                            description = li.description,
                            category = li.category,
                            quantity = li.quantity,
                            unit = li.unit,
                            unitPrice = li.unitPrice,
                            sortOrder = li.sortOrder.toInt().takeIf { it >= 0 } ?: idx
                        )
                    }
                    dao.saveQuotationWithItems(entity, items, incrementSequenceIfNew = false)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            throw e
        }
    }

    /**
     * Permanently deletes all Firestore documents owned by [ownerUid] across
     * business, quotations, and priceList subcollections.
     * Caller must verify online state and re-authenticate the user first.
     */
    suspend fun deleteAllUserData(ownerUid: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (ownerUid == GUEST_OWNER_UID || ownerUid.isBlank()) {
            return@withContext Result.success(Unit)
        }
        val currentUser = auth.currentUser
        if (currentUser == null || currentUser.uid != ownerUid) {
            return@withContext Result.failure(IllegalStateException("Not signed in as this account"))
        }

        syncMutex.withLock {
            try {
                val userDoc = db.collection("users").document(ownerUid)
                deleteSubcollection(userDoc.collection("business"), "users/$ownerUid/business")
                deleteSubcollection(userDoc.collection("quotations"), "users/$ownerUid/quotations")
                deleteSubcollection(userDoc.collection("priceList"), "users/$ownerUid/priceList")
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.DELETE, "users/$ownerUid")
                Result.failure(e)
            }
        }
    }

    private suspend fun deleteSubcollection(
        collection: com.google.firebase.firestore.CollectionReference,
        path: String
    ) {
        try {
            val snap = collection.get().await()
            if (snap.isEmpty) return
            val chunks = snap.documents.chunked(400)
            for (chunk in chunks) {
                val batch = db.batch()
                for (doc in chunk) {
                    batch.delete(doc.reference)
                }
                batch.commit().await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            throw e
        }
    }

    private fun sanitizeRemoteId(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        return cleaned.ifBlank { newRemoteId("doc") }
    }
}
