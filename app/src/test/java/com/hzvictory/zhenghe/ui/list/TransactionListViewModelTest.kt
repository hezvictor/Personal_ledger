package com.hzvictory.zhenghe.ui.list

import com.hzvictory.zhenghe.MainDispatcherRule
import com.hzvictory.zhenghe.data.repository.SettingsRepository
import com.hzvictory.zhenghe.data.repository.TransactionRepository
import com.hzvictory.zhenghe.domain.model.AppSettings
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
class TransactionListViewModelTest {
    @get:Rule
    val dispatcherRule = MainDispatcherRule()

    @Test
    fun allRange_withSelectedMonth_shouldUseMonthWindowAndExposeDescription() = runTest {
        val repository = FakeTransactionRepository()
        val viewModel = TransactionListViewModel(repository, FakeSettingsRepository())
        backgroundScope.launch { viewModel.uiState.collect() }
        advanceUntilIdle()

        viewModel.setRange(DateRangeFilter.ALL)
        viewModel.updateMonthFilter("2026-04")
        advanceUntilIdle()

        assertEquals(DateUtils.startOfMonth("2026-04"), repository.lastStart)
        assertEquals(DateUtils.endOfMonth("2026-04"), repository.lastEnd)
        assertEquals("2026-04", viewModel.uiState.value.selectedMonth)
        assertTrue(viewModel.uiState.value.rangeDescription.contains("2026.4.1"))
    }

    private class FakeTransactionRepository : TransactionRepository {
        var lastStart: Long? = null
        var lastEnd: Long? = null

        override fun observeRecentTransactions(limit: Int): Flow<List<TransactionItem>> = flowOf(emptyList())

        override fun observeTransactions(
            startMillis: Long?,
            endMillis: Long?,
            keyword: String,
            categoryId: Long?,
            deletedOnly: Boolean
        ): Flow<List<TransactionItem>> {
            lastStart = startMillis
            lastEnd = endMillis
            return flowOf(listOf(TransactionItem(1, TransactionType.EXPENSE, 1000L, 1L, "Food", 0L, "Lunch")))
        }

        override fun observeAvailableMonths(deletedOnly: Boolean): Flow<List<String>> =
            flowOf(listOf("2026-05", "2026-04", "2026-03"))

        override fun observeSummary(startMillis: Long?, endMillis: Long?): Flow<TransactionSummary> = flowOf(TransactionSummary())
        override fun observeExpenseCategoryTotals(startMillis: Long?, endMillis: Long?): Flow<List<CategoryTotal>> = flowOf(emptyList())
        override fun observeMonthlyTotals(startMillis: Long, limit: Int): Flow<List<MonthlyTotal>> = flowOf(emptyList())
        override suspend fun getById(id: Long): TransactionItem? = null
        override suspend fun insertOrUpdate(item: TransactionItem) = Unit
        override suspend fun delete(id: Long) = Unit
        override suspend fun delete(ids: List<Long>) = Unit
        override suspend fun restore(ids: List<Long>) = Unit
        override suspend fun hardDelete(ids: List<Long>) = Unit
        override suspend fun updateCategory(ids: List<Long>, categoryId: Long) = Unit
        override suspend fun updateDate(ids: List<Long>, dateMillis: Long) = Unit
        override suspend fun exportRows(): List<TransactionItem> = emptyList()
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
