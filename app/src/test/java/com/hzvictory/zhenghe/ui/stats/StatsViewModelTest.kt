package com.hzvictory.zhenghe.ui.stats

import com.hzvictory.zhenghe.MainDispatcherRule
import com.hzvictory.zhenghe.ai.model.AiLedgerRawResult
import com.hzvictory.zhenghe.ai.model.AiResultState
import com.hzvictory.zhenghe.ai.model.MonthlyInsightPayload
import com.hzvictory.zhenghe.ai.repository.AiRepository
import com.hzvictory.zhenghe.ai.usecase.BuildMonthlyInsightUseCase
import com.hzvictory.zhenghe.data.repository.BudgetRepository
import com.hzvictory.zhenghe.data.repository.MonthlyInsightCacheRepository
import com.hzvictory.zhenghe.data.repository.SettingsRepository
import com.hzvictory.zhenghe.data.repository.TransactionRepository
import com.hzvictory.zhenghe.domain.model.AppSettings
import com.hzvictory.zhenghe.domain.model.BudgetItem
import com.hzvictory.zhenghe.domain.model.CategoryItem
import com.hzvictory.zhenghe.domain.model.CategoryTotal
import com.hzvictory.zhenghe.domain.model.MonthlyInsight
import com.hzvictory.zhenghe.domain.model.MonthlyTotal
import com.hzvictory.zhenghe.domain.model.TransactionItem
import com.hzvictory.zhenghe.domain.model.TransactionSummary
import com.hzvictory.zhenghe.domain.model.TransactionType
import com.hzvictory.zhenghe.utils.DateUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModelTest {
    @get:Rule
    val dispatcherRule = MainDispatcherRule()

    @Test
    fun defaultMonth_shouldUseCurrentMonthAndComputeOverview() = runTest {
        val currentMonth = DateUtils.currentYearMonth()
        val previousMonth = DateUtils.previousYearMonth(currentMonth)
        val currentStart = DateUtils.startOfMonth(currentMonth)
        val previousStart = DateUtils.startOfMonth(previousMonth)
        val repository = FakeTransactionRepository(
            transactions = listOf(
                TransactionItem(1L, TransactionType.EXPENSE, 2_000L, 1L, "Food", currentStart + 1_000L, "Lunch"),
                TransactionItem(2L, TransactionType.EXPENSE, 3_000L, 2L, "Transport", currentStart + 24L * 60 * 60 * 1000 + 2_000L, "Taxi"),
                TransactionItem(3L, TransactionType.INCOME, 8_000L, 3L, "Salary", currentStart + 24L * 60 * 60 * 1000 + 3_000L, "Salary"),
                TransactionItem(4L, TransactionType.EXPENSE, 1_500L, 1L, "Food", previousStart + 1_000L, "Breakfast")
            ),
            monthlyTotals = listOf(
                MonthlyTotal(previousMonth, incomeInCent = 0L, expenseInCent = 1_500L),
                MonthlyTotal(currentMonth, incomeInCent = 8_000L, expenseInCent = 5_000L)
            )
        )
        val viewModel = StatsViewModel(
            transactionRepository = repository,
            budgetRepository = FakeBudgetRepository(),
            settingsRepository = FakeSettingsRepository(),
            monthlyInsightCacheRepository = FakeMonthlyInsightCacheRepository(),
            buildMonthlyInsightUseCase = BuildMonthlyInsightUseCase(FakeAiRepository())
        )

        backgroundScope.launch { viewModel.uiState.collect { } }
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(currentMonth, state.selectedMonth)
        assertEquals(8_000L, state.monthIncome)
        assertEquals(5_000L, state.monthExpense)
        assertEquals(3_000L, state.balanceInCent)
        assertEquals(3, state.transactionCount)
        assertEquals("Transport", state.topExpenseCategory)
        assertEquals(2, state.dailyTrends.size)
        assertTrue(state.availableMonths.contains(currentMonth))
    }

    @Test
    fun generateMonthlyInsight_shouldUseAiAndCacheResult() = runTest {
        val currentMonth = DateUtils.currentYearMonth()
        val repository = FakeTransactionRepository(
            transactions = listOf(
                TransactionItem(1L, TransactionType.EXPENSE, 2_000L, 1L, "Food", DateUtils.startOfMonth(currentMonth) + 1_000L, "Lunch")
            ),
            monthlyTotals = listOf(MonthlyTotal(currentMonth, incomeInCent = 0L, expenseInCent = 2_000L))
        )
        val cacheRepository = FakeMonthlyInsightCacheRepository()
        val viewModel = StatsViewModel(
            transactionRepository = repository,
            budgetRepository = FakeBudgetRepository(listOf(BudgetItem(1L, "Food", 3_000L))),
            settingsRepository = FakeSettingsRepository(),
            monthlyInsightCacheRepository = cacheRepository,
            buildMonthlyInsightUseCase = BuildMonthlyInsightUseCase(FakeAiRepository())
        )

        backgroundScope.launch { viewModel.uiState.collect { } }
        advanceUntilIdle()
        viewModel.generateMonthlyInsight()
        advanceUntilIdle()

        val insightState = viewModel.uiState.value.monthlyInsightState
        assertTrue(insightState is AiResultState.Success)
        assertEquals(currentMonth, cacheRepository.lastSaved?.yearMonth)
    }

    @Test
    fun generateMonthlyInsight_whenRefreshFailsWithCachedValue_shouldReturnPartial() = runTest {
        val currentMonth = DateUtils.currentYearMonth()
        val cachedInsight = MonthlyInsight(
            yearMonth = currentMonth,
            summary = "cached",
            highlights = listOf("h1"),
            risks = listOf("r1"),
            actions = listOf("a1"),
            generatedAt = 1L
        )
        val repository = FakeTransactionRepository(
            transactions = listOf(
                TransactionItem(1L, TransactionType.EXPENSE, 2_000L, 1L, "Food", DateUtils.startOfMonth(currentMonth) + 1_000L, "Lunch")
            ),
            monthlyTotals = listOf(MonthlyTotal(currentMonth, incomeInCent = 0L, expenseInCent = 2_000L))
        )
        val viewModel = StatsViewModel(
            transactionRepository = repository,
            budgetRepository = FakeBudgetRepository(),
            settingsRepository = FakeSettingsRepository(),
            monthlyInsightCacheRepository = FakeMonthlyInsightCacheRepository(cached = cachedInsight),
            buildMonthlyInsightUseCase = BuildMonthlyInsightUseCase(FakeAiRepository(buildInsightError = "服务超时"))
        )

        backgroundScope.launch { viewModel.uiState.collect { } }
        advanceUntilIdle()
        viewModel.generateMonthlyInsight()
        advanceUntilIdle()

        val insightState = viewModel.uiState.value.monthlyInsightState
        assertTrue(insightState is AiResultState.Partial)
        insightState as AiResultState.Partial
        assertEquals("cached", insightState.value.summary)
        assertEquals("服务超时", insightState.message)
    }

    @Test
    fun generateMonthlyInsight_whenCacheSaveFails_shouldKeepCurrentInsightVisible() = runTest {
        val currentMonth = DateUtils.currentYearMonth()
        val repository = FakeTransactionRepository(
            transactions = listOf(
                TransactionItem(1L, TransactionType.EXPENSE, 2_000L, 1L, "Food", DateUtils.startOfMonth(currentMonth) + 1_000L, "Lunch")
            ),
            monthlyTotals = listOf(MonthlyTotal(currentMonth, incomeInCent = 0L, expenseInCent = 2_000L))
        )
        val viewModel = StatsViewModel(
            transactionRepository = repository,
            budgetRepository = FakeBudgetRepository(),
            settingsRepository = FakeSettingsRepository(),
            monthlyInsightCacheRepository = FakeMonthlyInsightCacheRepository(saveError = "db write failed"),
            buildMonthlyInsightUseCase = BuildMonthlyInsightUseCase(FakeAiRepository())
        )

        backgroundScope.launch { viewModel.uiState.collect { } }
        advanceUntilIdle()
        viewModel.generateMonthlyInsight()
        advanceUntilIdle()

        val insightState = viewModel.uiState.value.monthlyInsightState
        assertTrue(insightState is AiResultState.Partial)
        insightState as AiResultState.Partial
        assertEquals("Summary", insightState.value.summary)
        assertEquals("本次结果未能写入本地缓存。", insightState.message)
    }

    @Test
    fun init_whenCacheLoadFails_shouldNotCrashStatsScreen() = runTest {
        val viewModel = StatsViewModel(
            transactionRepository = FakeTransactionRepository(emptyList(), emptyList()),
            budgetRepository = FakeBudgetRepository(),
            settingsRepository = FakeSettingsRepository(),
            monthlyInsightCacheRepository = FakeMonthlyInsightCacheRepository(loadError = "db read failed"),
            buildMonthlyInsightUseCase = BuildMonthlyInsightUseCase(FakeAiRepository())
        )

        backgroundScope.launch { viewModel.uiState.collect { } }
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.monthlyInsightState is AiResultState.Idle)
    }

    @Test
    fun init_whenCachedInsightExists_shouldOnlyExposeSummaryPreview() = runTest {
        val currentMonth = DateUtils.currentYearMonth()
        val cachedInsight = MonthlyInsight(
            yearMonth = currentMonth,
            summary = "cached",
            highlights = listOf("highlight"),
            risks = listOf("risk"),
            actions = listOf("action"),
            generatedAt = 1L
        )
        val viewModel = StatsViewModel(
            transactionRepository = FakeTransactionRepository(emptyList(), emptyList()),
            budgetRepository = FakeBudgetRepository(),
            settingsRepository = FakeSettingsRepository(),
            monthlyInsightCacheRepository = FakeMonthlyInsightCacheRepository(cached = cachedInsight),
            buildMonthlyInsightUseCase = BuildMonthlyInsightUseCase(FakeAiRepository())
        )

        backgroundScope.launch { viewModel.uiState.collect { } }
        advanceUntilIdle()

        val insightState = viewModel.uiState.value.monthlyInsightState
        assertTrue(insightState is AiResultState.Success)
        insightState as AiResultState.Success
        assertEquals("cached", insightState.value.summary)
        assertTrue(insightState.value.highlights.isEmpty())
        assertTrue(insightState.value.risks.isEmpty())
        assertTrue(insightState.value.actions.isEmpty())
    }

    @Test
    fun selectMonth_whenPreviousCacheLoadFinishesLate_shouldKeepLatestMonthInsight() = runTest {
        val currentMonth = DateUtils.currentYearMonth()
        val nextMonth = DateUtils.previousYearMonth(currentMonth)
        val repository = FakeTransactionRepository(
            transactions = emptyList(),
            monthlyTotals = emptyList()
        )
        val cacheRepository = FakeMonthlyInsightCacheRepository(
            cachedByMonth = mapOf(
                currentMonth to MonthlyInsight(currentMonth, "current", emptyList(), emptyList(), emptyList(), 1L),
                nextMonth to MonthlyInsight(nextMonth, "next", emptyList(), emptyList(), emptyList(), 2L)
            ),
            delaysByMonth = mapOf(currentMonth to 100L, nextMonth to 0L)
        )
        val viewModel = StatsViewModel(
            transactionRepository = repository,
            budgetRepository = FakeBudgetRepository(),
            settingsRepository = FakeSettingsRepository(),
            monthlyInsightCacheRepository = cacheRepository,
            buildMonthlyInsightUseCase = BuildMonthlyInsightUseCase(FakeAiRepository())
        )

        backgroundScope.launch { viewModel.uiState.collect { } }
        viewModel.selectMonth(nextMonth)
        advanceUntilIdle()
        advanceTimeBy(200)
        advanceUntilIdle()

        val insightState = viewModel.uiState.value.monthlyInsightState
        assertTrue(insightState is AiResultState.Success)
        insightState as AiResultState.Success
        assertEquals(nextMonth, insightState.value.yearMonth)
        assertEquals("next", insightState.value.summary)
    }

    private class FakeTransactionRepository(
        private val transactions: List<TransactionItem>,
        private val monthlyTotals: List<MonthlyTotal>
    ) : TransactionRepository {
        override fun observeRecentTransactions(limit: Int): Flow<List<TransactionItem>> = flowOf(transactions.take(limit))

        override fun observeTransactions(
            startMillis: Long?,
            endMillis: Long?,
            keyword: String,
            categoryId: Long?,
            deletedOnly: Boolean
        ): Flow<List<TransactionItem>> {
            return flowOf(
                transactions.filter { item ->
                    val matchesStart = startMillis == null || item.dateMillis >= startMillis
                    val matchesEnd = endMillis == null || item.dateMillis <= endMillis
                    val matchesKeyword = keyword.isBlank() || item.note.contains(keyword)
                    val matchesCategory = categoryId == null || item.categoryId == categoryId
                    val matchesDeleted = if (deletedOnly) item.deletedAt != null else item.deletedAt == null
                    matchesStart && matchesEnd && matchesKeyword && matchesCategory && matchesDeleted
                }
            )
        }

        override fun observeAvailableMonths(deletedOnly: Boolean): Flow<List<String>> = flowOf(
            transactions
                .filter { if (deletedOnly) it.deletedAt != null else it.deletedAt == null }
                .map { DateUtils.formatMonth(it.dateMillis) }
                .distinct()
                .sortedDescending()
        )

        override fun observeSummary(startMillis: Long?, endMillis: Long?): Flow<TransactionSummary> = flowOf(TransactionSummary())
        override fun observeExpenseCategoryTotals(startMillis: Long?, endMillis: Long?): Flow<List<CategoryTotal>> = flowOf(emptyList())
        override fun observeMonthlyTotals(startMillis: Long, limit: Int): Flow<List<MonthlyTotal>> = flowOf(monthlyTotals)
        override suspend fun getById(id: Long): TransactionItem? = transactions.firstOrNull { it.id == id }
        override suspend fun insertOrUpdate(item: TransactionItem) = Unit
        override suspend fun delete(id: Long) = Unit
        override suspend fun delete(ids: List<Long>) = Unit
        override suspend fun restore(ids: List<Long>) = Unit
        override suspend fun hardDelete(ids: List<Long>) = Unit
        override suspend fun updateCategory(ids: List<Long>, categoryId: Long) = Unit
        override suspend fun updateDate(ids: List<Long>, dateMillis: Long) = Unit
        override suspend fun exportRows(): List<TransactionItem> = transactions
        override suspend fun getTransactionHistoryByNote(normalizedNote: String): List<TransactionItem> = emptyList()
        override suspend fun migrateCategory(sourceCategoryId: Long, targetCategoryId: Long) = Unit
        override suspend fun getExpenseValuesByCategory(categoryId: Long, startMillis: Long, endMillis: Long): List<Long> = emptyList()
        override suspend fun getExpenseSum(startMillis: Long, endMillis: Long, categoryId: Long?): Long = 0L
    }

    private class FakeBudgetRepository(
        private val budgets: List<BudgetItem> = emptyList()
    ) : BudgetRepository {
        override fun observeMonthBudgets(yearMonth: String): Flow<List<BudgetItem>> = flowOf(budgets)
        override suspend fun saveBudget(yearMonth: String, categoryId: Long?, amountInCent: Long) = Unit
        override suspend fun getBudgetAmount(yearMonth: String, categoryId: Long?): Long? = null
    }

    private class FakeSettingsRepository : SettingsRepository {
        override fun observeSettings(): Flow<AppSettings> = MutableStateFlow(AppSettings(currencySymbol = "¥"))
        override suspend fun update(settings: AppSettings) = Unit
    }

    private class FakeMonthlyInsightCacheRepository(
        private val cached: MonthlyInsight? = null,
        private val cachedByMonth: Map<String, MonthlyInsight> = emptyMap(),
        private val delaysByMonth: Map<String, Long> = emptyMap(),
        private val loadError: String? = null,
        private val saveError: String? = null
    ) : MonthlyInsightCacheRepository {
        var lastSaved: MonthlyInsight? = null
        override suspend fun getLatest(yearMonth: String): MonthlyInsight? {
            if (loadError != null) {
                error(loadError)
            }
            delaysByMonth[yearMonth]?.let { delay(it) }
            return cachedByMonth[yearMonth] ?: cached?.takeIf { it.yearMonth == yearMonth }
        }

        override suspend fun save(insight: MonthlyInsight) {
            if (saveError != null) {
                error(saveError)
            }
            lastSaved = insight
        }
    }

    private class FakeAiRepository(
        private val buildInsightError: String? = null
    ) : AiRepository {
        override suspend fun transcribeAudio(audioFile: File): String = ""
        override suspend fun parseLedgerText(text: String, categories: List<CategoryItem>, now: Long): AiLedgerRawResult {
            return AiLedgerRawResult("", "{}")
        }

        override suspend fun parseLedgerAudio(audioFile: File, categories: List<CategoryItem>, now: Long): AiLedgerRawResult {
            return AiLedgerRawResult("", "{}")
        }

        override suspend fun buildMonthlyInsight(payload: MonthlyInsightPayload): MonthlyInsight {
            if (buildInsightError != null) {
                error(buildInsightError)
            }
            return MonthlyInsight(
                yearMonth = payload.yearMonth,
                summary = "Summary",
                highlights = listOf("Highlight"),
                risks = listOf("Risk"),
                actions = listOf("Action"),
                generatedAt = System.currentTimeMillis()
            )
        }
    }
}
