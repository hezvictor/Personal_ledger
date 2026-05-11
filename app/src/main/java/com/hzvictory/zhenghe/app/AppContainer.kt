package com.hzvictory.zhenghe.app

import android.content.Context
import com.hzvictory.zhenghe.ai.repository.AiRepository
import com.hzvictory.zhenghe.ai.repository.DashScopeAiRepository
import com.hzvictory.zhenghe.ai.usecase.BuildMonthlyInsightUseCase
import com.hzvictory.zhenghe.ai.usecase.ParseLedgerAudioUseCase
import com.hzvictory.zhenghe.ai.usecase.ParseLedgerTextUseCase
import com.hzvictory.zhenghe.data.backup.DatabaseBackupManager
import com.hzvictory.zhenghe.data.export.CsvExporter
import com.hzvictory.zhenghe.data.local.db.AppDatabase
import com.hzvictory.zhenghe.data.preferences.SettingsDataStore
import com.hzvictory.zhenghe.data.repository.BudgetRepository
import com.hzvictory.zhenghe.data.repository.BudgetRepositoryImpl
import com.hzvictory.zhenghe.data.repository.CategoryRepository
import com.hzvictory.zhenghe.data.repository.CategoryRepositoryImpl
import com.hzvictory.zhenghe.data.repository.FeedbackRepository
import com.hzvictory.zhenghe.data.repository.FeedbackRepositoryImpl
import com.hzvictory.zhenghe.data.repository.MonthlyInsightCacheRepository
import com.hzvictory.zhenghe.data.repository.MonthlyInsightCacheRepositoryImpl
import com.hzvictory.zhenghe.data.repository.SettingsRepository
import com.hzvictory.zhenghe.data.repository.SettingsRepositoryImpl
import com.hzvictory.zhenghe.data.repository.TransactionRepository
import com.hzvictory.zhenghe.data.repository.TransactionRepositoryImpl
import com.hzvictory.zhenghe.utils.CategoryRecommender

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val database = AppDatabase.getInstance(appContext)
    private val settingsDataStore = SettingsDataStore(appContext)

    val transactionRepository: TransactionRepository by lazy {
        TransactionRepositoryImpl(database.transactionDao())
    }

    val categoryRepository: CategoryRepository by lazy {
        CategoryRepositoryImpl(database)
    }

    val budgetRepository: BudgetRepository by lazy {
        BudgetRepositoryImpl(database.budgetDao())
    }

    val feedbackRepository: FeedbackRepository by lazy {
        FeedbackRepositoryImpl(database.feedbackDao())
    }

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepositoryImpl(settingsDataStore)
    }

    val monthlyInsightCacheRepository: MonthlyInsightCacheRepository by lazy {
        MonthlyInsightCacheRepositoryImpl(database.aiMonthlyInsightDao())
    }

    val categoryRecommender: CategoryRecommender by lazy {
        CategoryRecommender(categoryRepository, feedbackRepository)
    }

    val aiRepository: AiRepository by lazy {
        DashScopeAiRepository()
    }

    val parseLedgerTextUseCase: ParseLedgerTextUseCase by lazy {
        ParseLedgerTextUseCase(aiRepository, categoryRepository, categoryRecommender)
    }

    val parseLedgerAudioUseCase: ParseLedgerAudioUseCase by lazy {
        ParseLedgerAudioUseCase(aiRepository, categoryRepository, categoryRecommender)
    }

    val buildMonthlyInsightUseCase: BuildMonthlyInsightUseCase by lazy {
        BuildMonthlyInsightUseCase(aiRepository)
    }

    val csvExporter: CsvExporter by lazy {
        CsvExporter()
    }

    val transactionExportService: TransactionExportService by lazy {
        TransactionExportService(transactionRepository, csvExporter)
    }

    val databaseBackupManager: DatabaseBackupManager by lazy {
        DatabaseBackupManager(
            databaseDir = appContext.getDatabasePath(AppDatabase.DB_NAME).parentFile ?: appContext.filesDir,
            databaseName = AppDatabase.DB_NAME,
            closeDatabase = { AppDatabase.closeInstance() }
        )
    }

    val budgetAlertEngine: BudgetAlertEngine by lazy {
        BudgetAlertEngine()
    }

    val budgetAlertService: BudgetAlertService by lazy {
        BudgetAlertService(transactionRepository, budgetRepository, budgetAlertEngine)
    }
}
