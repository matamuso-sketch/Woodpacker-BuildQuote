package com.example

import android.app.Application
import com.example.data.AppDatabase
import com.example.data.QuotationRepository

class QuotationApp : Application() {
    lateinit var repository: QuotationRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val database = AppDatabase.getInstance(this)
        repository = QuotationRepository(this, database.quotationDao())
    }
}
