package com.hzvictory.zhenghe.ui.edit

import com.hzvictory.zhenghe.MainDispatcherRule
import com.hzvictory.zhenghe.ai.model.AiLedgerRawResult
import com.hzvictory.zhenghe.ai.model.MonthlyInsightPayload
import com.hzvictory.zhenghe.ai.repository.AiRepository
import com.hzvictory.zhenghe.ai.usecase.ParseLedgerAudioUseCase
import com.hzvictory.zhenghe.ai.usecase.ParseLedgerTextUseCase
import com.hzvictory.zhenghe.app.BudgetAlertEngine
import com.hzvictory.zhenghe.app.BudgetAlertService
import com.hzvictory.zhenghe.data.repository.BudgetRepository
import com.hzvictory.zhenghe.data.repository.CategoryRepository
import com.hzvictory.zhenghe.data.repository.FeedbackRepository
import com.hzvictory.zhenghe.data.repository.SettingsRepository
import com.hzvictory.zhenghe.data.repository.TransactionRepository
import com.hzvictory.zhenghe.domain.model.AppSettings
import com.hzvictory.zhenghe.domain.model.BudgetItem
import com.hzvictory.zhenghe.domain.model.CategoryItem
import com.hzvictory.zhenghe.domain.model.CategoryTotal
import com.hzvictory.zhenghe.domain.model.CategoryType
import com.hzvictory.zhenghe.domain.model.MonthlyInsight
import com.hzvictory.zhenghe.domain.model.MonthlyTotal
import com.hzvictory.zhenghe.domain.model.Sensitivity
import com.hzvictory.zhenghe.domain.model.TransactionItem
import com.hzvictory.zhenghe.domain.model.TransactionSummary
import com.hzvictory.zhenghe.domain.model.TransactionType
import com.hzvictory.zhenghe.utils.CategoryRecommender
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class AddEditTransactionViewModelTest {
    @get:Rule
    val dispatcherRule = MainDispatcherRule()

    @Test
    fun updateNoteAndDate_shouldNotClearAmountInput() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.updateAmountInput("88.50")
        viewModel.updateNote("午饭")
        viewModel.selectDate(1_700_000_000_000L)
        advanceUntilIdle()

        assertEquals("88.50", viewModel.uiState.value.amountInput)
        assertNotNull(viewModel.uiState.value.selectedCategoryId)
    }

    @Test
    fun firstNoteInput_shouldProvideRecommendationCandidates() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.updateNote("午饭")
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.recommendationCandidates.isNotEmpty())
        assertTrue(viewModel.uiState.value.recommendationMessage.orEmpty().isNotBlank())
    }

    @Test
    fun selectRecommendedCategory_shouldShowCategoryNameInMessage() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.updateNote("午饭")
        advanceUntilIdle()

        val recommendedCategoryId = viewModel.uiState.value.recommendationCandidates.first().categoryId
        viewModel.selectCategory(recommendedCategoryId)

        assertEquals("已选择推荐分类：餐饮", viewModel.uiState.value.recommendationMessage)
    }

    @Test
    fun parseLedgerText_shouldFillFieldsFromAiDraft() = runTest {
        val aiRepository = FakeAiRepository(
            ledgerRawResult = AiLedgerRawResult(
                transcript = "今天午饭 25 微信",
                rawJson = """
                    {
                      "amount": 25.0,
                      "type": "expense",
                      "category_name": "餐饮",
                      "merchant_name": "食堂",
                      "payment_method": "微信",
                      "occurred_at": "2026-05-12",
                      "note": "今天午饭 25 微信",
                      "confidence": 92,
                      "warnings": []
                    }
                """.trimIndent()
            )
        )
        val viewModel = createViewModel(aiRepository = aiRepository)
        advanceUntilIdle()

        viewModel.parseLedgerText("今天午饭 25 微信")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("25", state.amountInput)
        assertEquals("食堂", state.merchantName)
        assertEquals("微信", state.paymentMethod)
        assertEquals(AddEditAiStatus.DRAFT_READY, state.aiStatus)
        assertTrue(state.aiGenerated)
    }

    @Test
    fun parseLedgerText_withWholeNumberAmount_shouldKeepWholeDisplay() = runTest {
        val aiRepository = FakeAiRepository(
            ledgerRawResult = AiLedgerRawResult(
                transcript = "午餐20元，微信支付",
                rawJson = """
                    {
                      "amount": 20.0,
                      "type": "expense",
                      "category_name": "餐饮",
                      "merchant_name": "",
                      "payment_method": "微信",
                      "occurred_at": "2026-05-12",
                      "note": "午餐20元，微信支付",
                      "confidence": 90,
                      "warnings": []
                    }
                """.trimIndent()
            )
        )
        val viewModel = createViewModel(aiRepository = aiRepository)
        advanceUntilIdle()

        viewModel.parseLedgerText("午餐20元，微信支付")
        advanceUntilIdle()

        assertEquals("20", viewModel.uiState.value.amountInput)
    }

    @Test
    fun parseLedgerAudio_whenAiFails_shouldEmitErrorAndDeleteTempFile() = runTest {
        val tempFile = File.createTempFile("ai-audio-", ".m4a")
        val viewModel = createViewModel(aiRepository = FakeAiRepository(audioFailureMessage = "语音服务异常"))
        advanceUntilIdle()

        val event = CompletableDeferred<AddEditTransactionEvent>()
        backgroundScope.launch { event.complete(viewModel.events.first()) }

        viewModel.parseLedgerAudio(tempFile)
        advanceUntilIdle()

        assertEquals(AddEditAiStatus.ERROR, viewModel.uiState.value.aiStatus)
        assertEquals("语音服务异常", viewModel.uiState.value.aiStatusMessage)
        assertTrue(event.await() is AddEditTransactionEvent.Message)
        assertTrue(!tempFile.exists())
    }

    @Test
    fun save_shouldPersistTransactionAndEmitSavedEvent() = runTest {
        val transactionRepository = FakeTransactionRepository()
        val feedbackRepository = FakeFeedbackRepository()
        val categoryRepository = FakeCategoryRepository(defaultCategories())
        val settingsRepository = FakeSettingsRepository()
        val budgetRepository = FakeBudgetRepository()
        val viewModel = AddEditTransactionViewModel(
            transactionId = 0L,
            transactionRepository = transactionRepository,
            categoryRepository = categoryRepository,
            feedbackRepository = feedbackRepository,
            settingsRepository = settingsRepository,
            budgetAlertService = BudgetAlertService(transactionRepository, budgetRepository, BudgetAlertEngine()),
            recommender = CategoryRecommender(categoryRepository, feedbackRepository),
            parseLedgerTextUseCase = ParseLedgerTextUseCase(FakeAiRepository(), categoryRepository, CategoryRecommender(categoryRepository, feedbackRepository)),
            parseLedgerAudioUseCase = ParseLedgerAudioUseCase(FakeAiRepository(), categoryRepository, CategoryRecommender(categoryRepository, feedbackRepository))
        )

        advanceUntilIdle()
        viewModel.updateAmountInput("23.50")
        viewModel.updateNote("午饭")
        advanceUntilIdle()

        val event = CompletableDeferred<AddEditTransactionEvent>()
        backgroundScope.launch { event.complete(viewModel.events.first()) }

        viewModel.save()
        advanceUntilIdle()

        assertEquals(23_50L, transactionRepository.saved.single().amountInCent)
        assertEquals("午饭", transactionRepository.saved.single().note)
        assertEquals(1L, feedbackRepository.lastSelectedCategoryId)
        assertTrue((event.await() as AddEditTransactionEvent.Saved).alerts.isEmpty())
    }

    @Test
    fun save_whenBudgetWarningExists_shouldRequireConfirmationThenPersist() = runTest {
        val transactionRepository = FakeTransactionRepository(
            expenseValues = listOf(1_000L, 1_100L, 1_200L),
            totalExpenseSum = 4_000L,
            categoryExpenseSum = 3_000L,
            todayExpenseSum = 4_000L
        )
        val feedbackRepository = FakeFeedbackRepository()
        val categoryRepository = FakeCategoryRepository(defaultCategories())
        val viewModel = AddEditTransactionViewModel(
            transactionId = 0L,
            transactionRepository = transactionRepository,
            categoryRepository = categoryRepository,
            feedbackRepository = feedbackRepository,
            settingsRepository = FakeSettingsRepository(),
            budgetAlertService = BudgetAlertService(
                transactionRepository,
                FakeBudgetRepository(totalBudget = 10_000L, categoryBudget = 5_000L),
                BudgetAlertEngine()
            ),
            recommender = CategoryRecommender(categoryRepository, feedbackRepository),
            parseLedgerTextUseCase = ParseLedgerTextUseCase(FakeAiRepository(), categoryRepository, CategoryRecommender(categoryRepository, feedbackRepository)),
            parseLedgerAudioUseCase = ParseLedgerAudioUseCase(FakeAiRepository(), categoryRepository, CategoryRecommender(categoryRepository, feedbackRepository))
        )

        advanceUntilIdle()
        viewModel.updateAmountInput("40.00")
        viewModel.updateNote("午饭")
        advanceUntilIdle()

        val event = CompletableDeferred<AddEditTransactionEvent>()
        backgroundScope.launch { event.complete(viewModel.events.first()) }

        viewModel.save()
        advanceUntilIdle()

        val confirmEvent = event.await() as AddEditTransactionEvent.ConfirmSave
        assertEquals(0, transactionRepository.saved.size)
        assertTrue(confirmEvent.alerts.isNotEmpty())

        val savedEvent = CompletableDeferred<AddEditTransactionEvent>()
        backgroundScope.launch { savedEvent.complete(viewModel.events.first { it is AddEditTransactionEvent.Saved }) }
        viewModel.confirmSaveAfterAlerts()
        advanceUntilIdle()

        assertEquals(1, transactionRepository.saved.size)
        assertTrue((savedEvent.await() as AddEditTransactionEvent.Saved).alerts.isNotEmpty())
    }

    @Test
    fun save_withInvalidAmount_shouldExposeValidationErrorInUiState() = runTest {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.updateAmountInput("0")

        viewModel.save()
        advanceUntilIdle()

        assertEquals("金额必须大于 0", viewModel.uiState.value.amountError)
    }

    @Test
    fun delete_shouldRemoveExistingTransactionAndEmitDeletedEvent() = runTest {
        val transactionRepository = FakeTransactionRepository(
            existing = TransactionItem(9L, TransactionType.EXPENSE, 5_000L, 1L, "餐饮", 1_700_000_000_000L, "午饭")
        )
        val categoryRepository = FakeCategoryRepository(defaultCategories())
        val feedbackRepository = FakeFeedbackRepository()
        val viewModel = AddEditTransactionViewModel(
            transactionId = 9L,
            transactionRepository = transactionRepository,
            categoryRepository = categoryRepository,
            feedbackRepository = feedbackRepository,
            settingsRepository = FakeSettingsRepository(),
            budgetAlertService = BudgetAlertService(transactionRepository, FakeBudgetRepository(), BudgetAlertEngine()),
            recommender = CategoryRecommender(categoryRepository, feedbackRepository),
            parseLedgerTextUseCase = ParseLedgerTextUseCase(FakeAiRepository(), categoryRepository, CategoryRecommender(categoryRepository, feedbackRepository)),
            parseLedgerAudioUseCase = ParseLedgerAudioUseCase(FakeAiRepository(), categoryRepository, CategoryRecommender(categoryRepository, feedbackRepository))
        )
        advanceUntilIdle()

        val event = CompletableDeferred<AddEditTransactionEvent>()
        backgroundScope.launch { event.complete(viewModel.events.first()) }

        viewModel.delete()
        advanceUntilIdle()

        assertEquals(listOf(9L), transactionRepository.deleted)
        assertTrue(event.await() is AddEditTransactionEvent.Deleted)
    }

    private fun createViewModel(aiRepository: FakeAiRepository = FakeAiRepository()): AddEditTransactionViewModel {
        val feedbackRepository = FakeFeedbackRepository()
        val categoryRepository = FakeCategoryRepository(defaultCategories())
        val recommender = CategoryRecommender(categoryRepository, feedbackRepository)
        return AddEditTransactionViewModel(
            transactionId = 0L,
            transactionRepository = FakeTransactionRepository(),
            categoryRepository = categoryRepository,
            feedbackRepository = feedbackRepository,
            settingsRepository = FakeSettingsRepository(),
            budgetAlertService = BudgetAlertService(FakeTransactionRepository(), FakeBudgetRepository(), BudgetAlertEngine()),
            recommender = recommender,
            parseLedgerTextUseCase = ParseLedgerTextUseCase(aiRepository, categoryRepository, recommender),
            parseLedgerAudioUseCase = ParseLedgerAudioUseCase(aiRepository, categoryRepository, recommender)
        )
    }

    private fun defaultCategories(): List<CategoryItem> = listOf(
        CategoryItem(1, "餐饮", CategoryType.EXPENSE, "", true, true, 1),
        CategoryItem(2, "交通", CategoryType.EXPENSE, "", true, true, 2),
        CategoryItem(3, "其他支出", CategoryType.EXPENSE, "", true, true, 3),
        CategoryItem(4, "工资", CategoryType.INCOME, "", true, true, 1)
    )

    private class FakeTransactionRepository(
        private val expenseValues: List<Long> = emptyList(),
        private val totalExpenseSum: Long = 0L,
        private val categoryExpenseSum: Long = 0L,
        private val todayExpenseSum: Long = 0L,
        private val existing: TransactionItem? = null
    ) : TransactionRepository {
        val saved = mutableListOf<TransactionItem>()
        val deleted = mutableListOf<Long>()

        override fun observeRecentTransactions(limit: Int): Flow<List<TransactionItem>> = flowOf(emptyList())
        override fun observeTransactions(
            startMillis: Long?,
            endMillis: Long?,
            keyword: String,
            categoryId: Long?,
            deletedOnly: Boolean
        ): Flow<List<TransactionItem>> = flowOf(emptyList())
        override fun observeAvailableMonths(deletedOnly: Boolean): Flow<List<String>> = flowOf(emptyList())
        override fun observeSummary(startMillis: Long?, endMillis: Long?): Flow<TransactionSummary> = flowOf(TransactionSummary())
        override fun observeExpenseCategoryTotals(startMillis: Long?, endMillis: Long?): Flow<List<CategoryTotal>> = flowOf(emptyList())
        override fun observeMonthlyTotals(startMillis: Long, limit: Int): Flow<List<MonthlyTotal>> = flowOf(emptyList())
        override suspend fun getById(id: Long): TransactionItem? = existing?.takeIf { it.id == id }
        override suspend fun insertOrUpdate(item: TransactionItem) { saved.add(item) }
        override suspend fun delete(id: Long) { deleted += id }
        override suspend fun delete(ids: List<Long>) = Unit
        override suspend fun restore(ids: List<Long>) = Unit
        override suspend fun hardDelete(ids: List<Long>) = Unit
        override suspend fun updateCategory(ids: List<Long>, categoryId: Long) = Unit
        override suspend fun updateDate(ids: List<Long>, dateMillis: Long) = Unit
        override suspend fun exportRows(): List<TransactionItem> = emptyList()
        override suspend fun getTransactionHistoryByNote(normalizedNote: String): List<TransactionItem> = emptyList()
        override suspend fun migrateCategory(sourceCategoryId: Long, targetCategoryId: Long) = Unit
        override suspend fun getExpenseValuesByCategory(categoryId: Long, startMillis: Long, endMillis: Long): List<Long> = expenseValues
        override suspend fun getExpenseSum(startMillis: Long, endMillis: Long, categoryId: Long?): Long {
            return when {
                categoryId != null -> categoryExpenseSum
                endMillis - startMillis <= 24L * 60 * 60 * 1000 -> todayExpenseSum
                else -> totalExpenseSum
            }
        }
    }

    private class FakeCategoryRepository(
        private val categories: List<CategoryItem>
    ) : CategoryRepository {
        override fun observeActiveCategories(): Flow<List<CategoryItem>> = MutableStateFlow(categories)
        override fun observeAllCategories(): Flow<List<CategoryItem>> = MutableStateFlow(categories)
        override suspend fun getByType(type: CategoryType): List<CategoryItem> = categories.filter { it.type == type }
        override suspend fun getById(id: Long): CategoryItem? = categories.firstOrNull { it.id == id }
        override suspend fun isNameAvailable(name: String, excludeId: Long): Boolean = true
        override suspend fun save(category: CategoryItem): Long = category.id
        override suspend fun countLinkedTransactions(categoryId: Long): Int = 0
        override suspend fun delete(id: Long) = Unit
        override suspend fun deleteWithTransactions(categoryId: Long) = Unit
        override suspend fun migrateTransactionsAndDelete(categoryId: Long, targetCategoryId: Long) = Unit
    }

    private class FakeFeedbackRepository : FeedbackRepository {
        var lastNormalizedNote: String? = null
        var lastSelectedCategoryId: Long? = null

        override suspend fun getFeedbackCounts(normalizedNote: String): Map<Long, Int> = emptyMap()

        override suspend fun recordFeedback(normalizedNote: String, predictedCategoryId: Long?, selectedCategoryId: Long) {
            lastNormalizedNote = normalizedNote
            lastSelectedCategoryId = selectedCategoryId
        }
    }

    private class FakeSettingsRepository(
        settings: AppSettings = AppSettings(currencySymbol = "¥", sensitivity = Sensitivity.NORMAL)
    ) : SettingsRepository {
        private val state = MutableStateFlow(settings)
        override fun observeSettings(): Flow<AppSettings> = state
        override suspend fun update(settings: AppSettings) { state.value = settings }
    }

    private class FakeBudgetRepository(
        private val totalBudget: Long? = null,
        private val categoryBudget: Long? = null
    ) : BudgetRepository {
        override fun observeMonthBudgets(yearMonth: String): Flow<List<BudgetItem>> = flowOf(emptyList())
        override suspend fun saveBudget(yearMonth: String, categoryId: Long?, amountInCent: Long) = Unit
        override suspend fun getBudgetAmount(yearMonth: String, categoryId: Long?): Long? {
            return if (categoryId == null) totalBudget else categoryBudget
        }
    }

    private open class FakeAiRepository(
        private val ledgerRawResult: AiLedgerRawResult = AiLedgerRawResult(
            transcript = "午饭 12",
            rawJson = """{"amount":12.0,"type":"expense","category_name":"餐饮","merchant_name":null,"payment_method":null,"occurred_at":"2026-05-12","note":"午饭 12","confidence":90,"warnings":[]}"""
        ),
        private val audioFailureMessage: String? = null
    ) : AiRepository {
        override suspend fun transcribeAudio(audioFile: File): String = ledgerRawResult.transcript
        override suspend fun parseLedgerText(text: String, categories: List<CategoryItem>, now: Long): AiLedgerRawResult = ledgerRawResult
        override suspend fun parseLedgerAudio(audioFile: File, categories: List<CategoryItem>, now: Long): AiLedgerRawResult {
            if (audioFailureMessage != null) {
                error(audioFailureMessage)
            }
            return ledgerRawResult
        }

        override suspend fun buildMonthlyInsight(payload: MonthlyInsightPayload): MonthlyInsight {
            return MonthlyInsight(payload.yearMonth, "summary", emptyList(), emptyList(), emptyList(), System.currentTimeMillis())
        }
    }
}
