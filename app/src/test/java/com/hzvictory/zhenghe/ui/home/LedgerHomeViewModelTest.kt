package com.hzvictory.zhenghe.ui.home

import com.hzvictory.zhenghe.MainDispatcherRule
import com.hzvictory.zhenghe.data.repository.BudgetRepository
import com.hzvictory.zhenghe.data.repository.SettingsRepository
import com.hzvictory.zhenghe.data.repository.TransactionRepository
import com.hzvictory.zhenghe.domain.model.AppSettings
import com.hzvictory.zhenghe.domain.model.BudgetItem
import com.hzvictory.zhenghe.domain.model.CategoryTotal
import com.hzvictory.zhenghe.domain.model.MonthlyTotal
import com.hzvictory.zhenghe.domain.model.TransactionItem
import com.hzvictory.zhenghe.domain.model.TransactionSummary
import com.hzvictory.zhenghe.domain.model.TransactionType
import com.hzvictory.zhenghe.ui.common.DateRangeFilter
import com.hzvictory.zhenghe.utils.DateUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LedgerHomeViewModelTest {
    @get:Rule
    val dispatcherRule = MainDispatcherRule()

    @Test
    fun uiState_shouldComposeSummaryBudgetTransactionsAndRangeDescription() = runTest {
        val viewModel = LedgerHomeViewModel(
            transactionRepository = FakeTransactionRepository(),
            budgetRepository = FakeBudgetRepository(),
            settingsRepository = FakeSettingsRepository()
        )

        backgroundScope.launch { viewModel.uiState.collect { } }
        advanceUntilIdle()
        val state = viewModel.uiState.value

        assertEquals("¥", state.currencySymbol)
        assertEquals(12_000L, state.monthExpense)
        assertEquals(8_000L, state.monthIncome)
        assertEquals(50_000L, state.budgetProgress.totalBudgetInCent)
        assertEquals(12_000L, state.budgetProgress.usedInCent)
        assertEquals(2, state.transactions.size)
        assertTrue(state.rangeDescription.isNotBlank())

        viewModel.updateRange(DateRangeFilter.ALL)
        advanceUntilIdle()

        assertEquals(DateRangeFilter.ALL, viewModel.uiState.value.rangeFilter)
        assertEquals("显示全部数据", viewModel.uiState.value.rangeDescription)
    }

    private class FakeTransactionRepository : TransactionRepository {
        private val transactions = listOf(
            TransactionItem(1, TransactionType.EXPENSE, 2_000L, 1L, "餐饮", 100L, "午饭"),
            TransactionItem(2, TransactionType.INCOME, 8_000L, 2L, "工资", 200L, "工资")
        )

        override fun observeRecentTransactions(limit: Int): Flow<List<TransactionItem>> = flowOf(transactions.take(limit))
        override fun observeTransactions(
            startMillis: Long?,
            endMillis: Long?,
            keyword: String,
            categoryId: Long?,
            deletedOnly: Boolean
        ): Flow<List<TransactionItem>> = flowOf(transactions)
        override fun observeAvailableMonths(deletedOnly: Boolean): Flow<List<String>> = flowOf(listOf("2026-05", "2026-04"))
        override fun observeSummary(startMillis: Long?, endMillis: Long?): Flow<TransactionSummary> {
            return if (startMillis == DateUtils.startOfToday()) {
                flowOf(TransactionSummary(incomeInCent = 0L, expenseInCent = 2_000L))
            } else {
                flowOf(TransactionSummary(incomeInCent = 8_000L, expenseInCent = 12_000L))
            }
        }

        override fun observeExpenseCategoryTotals(startMillis: Long?, endMillis: Long?): Flow<List<CategoryTotal>> = flowOf(emptyList())
        override fun observeMonthlyTotals(startMillis: Long, limit: Int): Flow<List<MonthlyTotal>> = flowOf(emptyList())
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
        override suspend fun getExpenseValuesByCategory(categoryId: Long, startMillis: Long, endMillis: Long): List<Long> = listOf(1_000L, 2_000L, 3_000L)
        override suspend fun getExpenseSum(startMillis: Long, endMillis: Long, categoryId: Long?): Long = if (categoryId == null) 12_000L else 3_000L
    }

    private class FakeBudgetRepository : BudgetRepository {
        override fun observeMonthBudgets(yearMonth: String): Flow<List<BudgetItem>> {
            return flowOf(listOf(BudgetItem(categoryId = null, categoryName = "总预算", amountInCent = 50_000L)))
        }

        override suspend fun saveBudget(yearMonth: String, categoryId: Long?, amountInCent: Long) = Unit
        override suspend fun getBudgetAmount(yearMonth: String, categoryId: Long?): Long? = if (categoryId == null) 50_000L else null
    }

    private class FakeSettingsRepository : SettingsRepository {
        override fun observeSettings(): Flow<AppSettings> = MutableStateFlow(AppSettings(currencySymbol = "¥"))
        override suspend fun update(settings: AppSettings) = Unit
    }
}
