package com.hzvictory.zhenghe.app

import android.app.Application
import com.hzvictory.zhenghe.data.local.db.AppDatabase

class FinanceApplication : Application() {
    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        resetAppContainer()
    }

    fun resetAppContainer() {
        AppDatabase.closeInstance()
        appContainer = AppContainer(this)
    }
}
