package com.hzvictory.zhenghe.app

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.hzvictory.zhenghe.data.local.db.AppDatabase

class FinanceApplication : Application() {
    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("zh-CN"))
        resetAppContainer()
    }

    fun resetAppContainer() {
        AppDatabase.closeInstance()
        appContainer = AppContainer(this)
    }
}
