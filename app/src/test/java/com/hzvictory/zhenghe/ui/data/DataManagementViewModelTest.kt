package com.hzvictory.zhenghe.ui.data

import com.hzvictory.zhenghe.MainDispatcherRule
import com.hzvictory.zhenghe.data.repository.CategoryRepository
import com.hzvictory.zhenghe.data.repository.SettingsRepository
import com.hzvictory.zhenghe.data.repository.TransactionRepository
import com.hzvictory.zhenghe.domain.model.AppSettings
import com.hzvictory.zhenghe.domain.model.CategoryItem
import com.hzvictory.zhenghe.domain.model.CategoryTotal
import com.hzvictory.zhenghe.domain.model.CategoryType
import com.hzvictory.zhenghe.domain.model.MonthlyTotal
import com.hzvictory.zhenghe.domain.model.TransactionItem
import com.hzvictory.zhenghe.domain.model.TransactionSummary
import com.hzvictory.zhenghe.domain.model.TransactionType
import com.hzvictory.zhenghe.utils.DateUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DataManagementViewModelTest {
    @get:Rule
    val dispatcherRule = MainDispatcherRule()

    @Test
    fun filters_shouldApplyTypeCategoryAmountKeywordAndSort() = runTest {
        val currentMonth = DateUtils.currentYearMonth()
        val repository = FakeTransactionRepository(
            transactions = listOf(
                TransactionItem(1L, TransactionType.EXPENSE, 2_500L, 1L, "餐饮", DateUtils.startOfMonth(currentMonth) + 1_000L, "午饭"),
                TransactionItem(2L, TransactionType.EXPENSE, 8_000L, 2L, "交通", DateUtils.startOfMonth(currentMonth) + 2_000L, "打车"),
                TransactionItem(3L, TransactionType.INCOME, 30_000L, 3L, "工资", DateUtils.startOfMonth(currentMonth) + 3_000L, "工资")
            )
        )
        val viewModel = DataManagementViewModel(
            transactionRepository = repository,
            categoryRepository = FakeCategoryRepository(defaultCategories()),
            settingsRepository = FakeSettingsRepository()
        )

        backgroundScope.launch { viewModel.uiState.collect { } }
        advanceUntilIdle()

        viewModel.updateKeyword("打")
        viewModel.updateCategoryFilter(2L)
        viewModel.updateTypeFilter(TransactionTypeFilter.EXPENSE)
        viewModel.updateMinAmount("50")
        viewModel.updateSortMode(DataSortMode.AMOUNT_DESC)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(listOf(2L), state.transactions.map { it.id })
        assertEquals(TransactionTypeFilter.EXPENSE, state.typeFilter)
        assertEquals("50", state.minAmountInput)
    }

    @Test
    fun monthFilterAndDelete_shouldUpdateQueryWindowAndDeleteRecord() = runTest {
        val currentMonth = DateUtils.currentYearMonth()
        val previousMonth = DateUtils.previousYearMonth(currentMonth)
        val repository = FakeTransactionRepository(
            transactions = listOf(
                TransactionItem(1L, TransactionType.EXPENSE, 2_000L, 1L, "餐饮", DateUtils.startOfMonth(previousMonth) + 1_000L, "午饭"),
                TransactionItem(2L, TransactionType.EXPENSE, 3_000L, 1L, "餐饮", DateUtils.startOfMonth(currentMonth) + 1_000L, "晚饭")
            )
        )
        val viewModel = DataManagementViewModel(
            transactionRepository = repository,
            categoryRepository = FakeCategoryRepository(defaultCategories()),
            settingsRepository = FakeSettingsRepository()
        )

        backgroundScope.launch { viewModel.uiState.collect { } }
        advanceUntilIdle()

        viewModel.updateMonthFilter(previousMonth)
        advanceUntilIdle()

        assertEquals(DateUtils.startOfMonth(previousMonth), repository.lastStart)
        assertEquals(DateUtils.endOfMonth(previousMonth), repository.lastEnd)
        assertEquals(listOf(1L), viewModel.uiState.value.transactions.map { it.id })

        val message = backgroundScope.async { viewModel.events.first() }
        viewModel.deleteTransaction(1L)
        advanceUntilIdle()

        assertEquals(listOf(1L), repository.deletedIds)
        assertEquals("记录已删除", (message.await() as DataManagementEvent.Message).value)
    }

    private fun defaultCategories(): List<CategoryItem> = listOf(
        CategoryItem(1L, "餐饮", CategoryType.EXPENSE, "", true, true, 1),
        CategoryItem(2L, "交通", CategoryType.EXPENSE, "", true, true, 2),
        CategoryItem(3L, "工资", CategoryType.INCOME, "", true, true, 3)
    )

    private class FakeTransactionRepository(
        private val transactions: List<TransactionItem>
    ) : TransactionRepository {
        var lastStart: Long? = null
        var lastEnd: Long? = null
        val deletedIds = mutableListOf<Long>()

        override fun observeRecentTransactions(limit: Int): Flow<List<TransactionItem>> = flowOf(transactions.take(limit))

        override fun observeTransactions(
            startMillis: Long?,
            endMillis: Long?,
            keyword: String,
            categoryId: Long?
        ): Flow<List<TransactionItem>> {
            lastStart = startMillis
            lastEnd = endMillis
            return flowOf(
                transactions.filter { item ->
                    val matchesStart = startMillis == null || item.dateMillis >= startMillis
                    val matchesEnd = endMillis == null || item.dateMillis <= endMillis
                    val matchesKeyword = keyword.isBlank() || item.note.contains(keyword)
                    val matchesCategory = categoryId == null || item.categoryId == categoryId
                    matchesStart && matchesEnd && matchesKeyword && matchesCategory
                }
            )
        }

        override fun observeAvailableMonths(): Flow<List<String>> = flowOf(
            transactions.map { DateUtils.formatMonth(it.dateMillis) }.distinct().sortedDescending()
        )

        override fun observeSummary(startMillis: Long?, endMillis: Long?): Flow<TransactionSummary> = flowOf(TransactionSummary())
        override fun observeExpenseCategoryTotals(startMillis: Long?, endMillis: Long?): Flow<List<CategoryTotal>> = flowOf(emptyList())
        override fun observeMonthlyTotals(startMillis: Long, limit: Int): Flow<List<MonthlyTotal>> = flowOf(emptyList())
        override suspend fun getById(id: Long): TransactionItem? = transactions.firstOrNull { it.id == id }
        override suspend fun insertOrUpdate(item: TransactionItem) = Unit
        override suspend fun delete(id: Long) { deletedIds += id }
        override suspend fun delete(ids: List<Long>) { deletedIds.addAll(ids) }
        override suspend fun exportRows(): List<TransactionItem> = transactions
        override suspend fun getTransactionHistoryByNote(normalizedNote: String): List<TransactionItem> = emptyList()
        override suspend fun migrateCategory(sourceCategoryId: Long, targetCategoryId: Long) = Unit
        override suspend fun getExpenseValuesByCategory(categoryId: Long, startMillis: Long, endMillis: Long): List<Long> = emptyList()
        override suspend fun getExpenseSum(startMillis: Long, endMillis: Long, categoryId: Long?): Long = 0L
    }

    private class FakeCategoryRepository(
        private val categories: List<CategoryItem>
    ) : CategoryRepository {
        override fun observeActiveCategories(): Flow<List<CategoryItem>> = MutableStateFlow(categories)
        override suspend fun getByType(type: CategoryType): List<CategoryItem> = categories.filter { it.type == type }
        override suspend fun getById(id: Long): CategoryItem? = categories.firstOrNull { it.id == id }
        override suspend fun isNameAvailable(name: String, excludeId: Long): Boolean = true
        override suspend fun save(category: CategoryItem): Long = category.id
        override suspend fun countLinkedTransactions(categoryId: Long): Int = 0
        override suspend fun delete(id: Long) = Unit
        override suspend fun deleteWithTransactions(categoryId: Long) = Unit
        override suspend fun migrateTransactionsAndDelete(categoryId: Long, targetCategoryId: Long) = Unit
    }

    private class FakeSettingsRepository : SettingsRepository {
        override fun observeSettings(): Flow<AppSettings> = MutableStateFlow(AppSettings(currencySymbol = "¥"))
        override suspend fun update(settings: AppSettings) = Unit
    }
}
