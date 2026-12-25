package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        QuotationEntity::class,
        QuotationItemEntity::class,
        PriceListItemEntity::class,
        BusinessSettingsEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun quotationDao(): QuotationDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /**
         * Preserves ALL existing user quotations, line items, price list entries, and business profile
         * from v1 by migrating them cleanly under ownerUid = 'guest_local'.
         */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Rebuild quotations table with ownerUid, remoteId, syncPending, deletedLocally
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `quotations_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `ownerUid` TEXT NOT NULL,
                        `remoteId` TEXT NOT NULL,
                        `quoteNumber` TEXT NOT NULL,
                        `issueDateMillis` INTEGER NOT NULL,
                        `validUntilMillis` INTEGER NOT NULL,
                        `customerName` TEXT NOT NULL,
                        `customerPhone` TEXT NOT NULL,
                        `customerAddress` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `discountAmount` REAL NOT NULL,
                        `transportCost` REAL NOT NULL,
                        `notesAndTerms` TEXT NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        `syncPending` INTEGER NOT NULL,
                        `deletedLocally` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `quotations_new` (
                        id, ownerUid, remoteId, quoteNumber, issueDateMillis, validUntilMillis,
                        customerName, customerPhone, customerAddress, status, discountAmount,
                        transportCost, notesAndTerms, updatedAtMillis, syncPending, deletedLocally
                    )
                    SELECT
                        id, 'guest_local', 'q_legacy_' || id, quoteNumber, issueDateMillis, validUntilMillis,
                        customerName, customerPhone, customerAddress, status, discountAmount,
                        transportCost, notesAndTerms, updatedAtMillis, 1, 0
                    FROM `quotations`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `quotations`")
                db.execSQL("ALTER TABLE `quotations_new` RENAME TO `quotations`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_quotations_ownerUid` ON `quotations` (`ownerUid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_quotations_ownerUid_quoteNumber` ON `quotations` (`ownerUid`, `quoteNumber`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_quotations_remoteId` ON `quotations` (`remoteId`)")

                // 2. Rebuild price_list_items table with ownerUid, remoteId, updatedAtMillis, syncPending, deletedLocally
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `price_list_items_new` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `ownerUid` TEXT NOT NULL,
                        `remoteId` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `unit` TEXT NOT NULL,
                        `defaultPrice` REAL NOT NULL,
                        `isPreloaded` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        `syncPending` INTEGER NOT NULL,
                        `deletedLocally` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                val now = System.currentTimeMillis()
                db.execSQL(
                    """
                    INSERT INTO `price_list_items_new` (
                        id, ownerUid, remoteId, name, category, unit, defaultPrice,
                        isPreloaded, updatedAtMillis, syncPending, deletedLocally
                    )
                    SELECT
                        id, 'guest_local', 'p_legacy_' || id, name, category, unit, defaultPrice,
                        isPreloaded, $now, 1, 0
                    FROM `price_list_items`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `price_list_items`")
                db.execSQL("ALTER TABLE `price_list_items_new` RENAME TO `price_list_items`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_price_list_items_ownerUid` ON `price_list_items` (`ownerUid`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_price_list_items_remoteId` ON `price_list_items` (`remoteId`)")

                // 3. Rebuild business_settings table keyed by ownerUid
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `business_settings_new` (
                        `ownerUid` TEXT NOT NULL,
                        `businessName` TEXT NOT NULL,
                        `ownerName` TEXT NOT NULL,
                        `phone` TEXT NOT NULL,
                        `email` TEXT NOT NULL,
                        `address` TEXT NOT NULL,
                        `logoPath` TEXT,
                        `currency` TEXT NOT NULL,
                        `defaultValidityDays` INTEGER NOT NULL,
                        `defaultTerms` TEXT NOT NULL,
                        `nextQuoteSeq` INTEGER NOT NULL,
                        `profileCompleted` INTEGER NOT NULL,
                        `syncPending` INTEGER NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        `updatedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`ownerUid`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `business_settings_new` (
                        ownerUid, businessName, ownerName, phone, email, address, logoPath,
                        currency, defaultValidityDays, defaultTerms, nextQuoteSeq,
                        profileCompleted, syncPending, createdAtMillis, updatedAtMillis
                    )
                    SELECT
                        'guest_local',
                        CASE
                            WHEN businessName IN ('Zimbabwe Timber & Building', 'Woodpaker BuildQuote', 'Quotation Manager')
                            THEN ''
                            ELSE businessName
                        END,
                        '',
                        phone,
                        '',
                        address,
                        logoPath,
                        'USD',
                        defaultValidityDays,
                        defaultTerms,
                        nextQuoteSeq,
                        CASE
                            WHEN businessName IN ('Zimbabwe Timber & Building', 'Woodpaker BuildQuote', 'Quotation Manager', '')
                            THEN 0
                            ELSE 1
                        END,
                        1,
                        $now,
                        $now
                    FROM `business_settings`
                    WHERE id = 1
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `business_settings`")
                db.execSQL("ALTER TABLE `business_settings_new` RENAME TO `business_settings`")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `quotations` ADD COLUMN `floorPlanPhotoPath` TEXT")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "quotation_manager.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
