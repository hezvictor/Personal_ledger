package com.hzvictory.zhenghe.ui.stats

import com.hzvictory.zhenghe.MainDispatcherRule
import com.hzvictory.zhenghe.data.repository.SettingsRepository
import com.hzvictory.zhenghe.data.repository.TransactionRepository
import com.hzvictory.zhenghe.domain.model.AppSettings
import com.hzvictory.zhenghe.domain.model.CategoryTotal
import com.hzvictory.zhenghe.domain.model.MonthlyTotal
import com.hzvictory.zhenghe.domain.model.TransactionItem
import com.hzvictory.zhenghe.domain.model.TransactionSummary
import com.hzvictory.zhenghe.domain.model.TransactionType
import com.hzvictory.zhenghe.utils.DateUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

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
        val viewModel = StatsViewModel(repository, FakeSettingsRepository())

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
    fun selectMonth_shouldRefreshMonthlyAnalysis() = runTest {
        val currentMonth = DateUtils.currentYearMonth()
        val previousMonth = DateUtils.previousYearMonth(currentMonth)
        val repository = FakeTransactionRepository(
            transactions = listOf(
                TransactionItem(1L, TransactionType.EXPENSE, 2_000L, 1L, "Food", DateUtils.startOfMonth(previousMonth) + 1_000L, "Lunch"),
                TransactionItem(2L, TransactionType.INCOME, 10_000L, 3L, "Salary", DateUtils.startOfMonth(currentMonth) + 1_000L, "Salary")
            ),
            monthlyTotals = listOf(
                MonthlyTotal(previousMonth, incomeInCent = 0L, expenseInCent = 2_000L),
                MonthlyTotal(currentMonth, incomeInCent = 10_000L, expenseInCent = 0L)
            )
        )
        val viewModel = StatsViewModel(repository, FakeSettingsRepository())

        backgroundScope.launch { viewModel.uiState.collect { } }
        advanceUntilIdle()

        viewModel.selectMonth(previousMonth)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(previousMonth, state.selectedMonth)
        assertEquals(0L, state.monthIncome)
        assertEquals(2_000L, state.monthExpense)
        assertEquals(-2_000L, state.balanceInCent)
        assertEquals("Food", state.topExpenseCategory)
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

    private class FakeSettingsRepository : SettingsRepository {
        override fun observeSettings(): Flow<AppSettings> = MutableStateFlow(AppSettings(currencySymbol = "$"))
        override suspend fun update(settings: AppSettings) = Unit
    }
}
