package com.example

import android.app.Application
import com.example.billing.BillingManager
import com.example.data.AppDatabase
import com.example.data.FirestoreSyncManager
import com.example.data.QuotationRepository
import com.example.util.AdManager
import com.example.util.NetworkMonitor

class QuotationApp : Application() {
    lateinit var repository: QuotationRepository
        private set

    lateinit var networkMonitor: NetworkMonitor
        private set

    lateinit var adManager: AdManager
        private set

    lateinit var billingManager: BillingManager
        private set

    override fun onCreate() {
        super.onCreate()
        val database = AppDatabase.getInstance(this)
        val dao = database.quotationDao()
        val syncManager = FirestoreSyncManager(this, dao)
        repository = QuotationRepository(this, dao, syncManager)
        networkMonitor = NetworkMonitor(this)
        adManager = AdManager(this)
        adManager.initialize()
        billingManager = BillingManager(this)
        billingManager.startAndVerify()
    }
}
