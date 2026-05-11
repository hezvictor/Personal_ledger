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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
            listOf(
                TransactionItem(1L, TransactionType.EXPENSE, 2_500L, 1L, "Food", DateUtils.startOfMonth(currentMonth) + 1_000L, "Lunch"),
                TransactionItem(2L, TransactionType.EXPENSE, 8_000L, 2L, "Transport", DateUtils.startOfMonth(currentMonth) + 2_000L, "Taxi"),
                TransactionItem(3L, TransactionType.INCOME, 30_000L, 3L, "Salary", DateUtils.startOfMonth(currentMonth) + 3_000L, "Salary")
            )
        )
        val viewModel = createViewModel(repository)

        backgroundScope.launch { viewModel.uiState.collect { } }
        advanceUntilIdle()

        viewModel.updateKeyword("Taxi")
        viewModel.updateCategoryFilter(2L)
        viewModel.updateTypeFilter(TransactionTypeFilter.EXPENSE)
        viewModel.updateMinAmount("50")
        viewModel.updateSortMode(DataSortMode.AMOUNT_DESC)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(listOf(2L), state.transactions.map { it.id })
        assertEquals(TransactionTypeFilter.EXPENSE, state.typeFilter)
        assertEquals("50", state.minAmountInput)
        assertFalse(state.trashMode)
    }

    @Test
    fun monthFilterAndDelete_shouldUpdateQueryWindowAndSoftDeleteRecord() = runTest {
        val currentMonth = DateUtils.currentYearMonth()
        val previousMonth = DateUtils.previousYearMonth(currentMonth)
        val repository = FakeTransactionRepository(
            listOf(
                TransactionItem(1L, TransactionType.EXPENSE, 2_000L, 1L, "Food", DateUtils.startOfMonth(previousMonth) + 1_000L, "Lunch"),
                TransactionItem(2L, TransactionType.EXPENSE, 3_000L, 1L, "Food", DateUtils.startOfMonth(currentMonth) + 1_000L, "Dinner")
            )
        )
        val viewModel = createViewModel(repository)

        backgroundScope.launch { viewModel.uiState.collect { } }
        advanceUntilIdle()

        viewModel.updateMonthFilter(previousMonth)
        advanceUntilIdle()

        assertEquals(DateUtils.startOfMonth(previousMonth), repository.lastStart)
        assertEquals(DateUtils.endOfMonth(previousMonth), repository.lastEnd)
        assertEquals(listOf(1L), viewModel.uiState.value.transactions.map { it.id })

        val message = CompletableDeferred<DataManagementEvent>()
        backgroundScope.launch { message.complete(viewModel.events.first()) }
        viewModel.deleteTransaction(1L)
        advanceUntilIdle()

        assertEquals(listOf(1L), repository.softDeletedIds)
        assertEquals("Record moved to recycle bin", (message.await() as DataManagementEvent.Message).value)
    }

    @Test
    fun selectionMode_shouldSelectAllAndBatchDelete() = runTest {
        val currentMonth = DateUtils.currentYearMonth()
        val repository = FakeTransactionRepository(
            listOf(
                TransactionItem(1L, TransactionType.EXPENSE, 2_000L, 1L, "Food", DateUtils.startOfMonth(currentMonth) + 1_000L, "Lunch"),
                TransactionItem(2L, TransactionType.EXPENSE, 3_000L, 1L, "Food", DateUtils.startOfMonth(currentMonth) + 2_000L, "Dinner")
            )
        )
        val viewModel = createViewModel(repository)

        backgroundScope.launch { viewModel.uiState.collect { } }
        advanceUntilIdle()

        viewModel.toggleSelectionMode()
        viewModel.selectAllVisible()
        advanceUntilIdle()
        assertEquals(setOf(1L, 2L), viewModel.uiState.value.selectedIds)

        val message = CompletableDeferred<DataManagementEvent>()
        backgroundScope.launch { message.complete(viewModel.events.first()) }
        viewModel.deleteSelected()
        advanceUntilIdle()

        assertEquals(setOf(1L, 2L), repository.softDeletedIds.toSet())
        assertEquals("Selected records moved to recycle bin", (message.await() as DataManagementEvent.Message).value)
        assertFalse(viewModel.uiState.value.selectionMode)
    }

    @Test
    fun trashMode_shouldLoadDeletedTransactionsAndSupportRestoreAndHardDelete() = runTest {
        val currentMonth = DateUtils.currentYearMonth()
        val repository = FakeTransactionRepository(
            listOf(
                TransactionItem(1L, TransactionType.EXPENSE, 2_000L, 1L, "Food", DateUtils.startOfMonth(currentMonth) + 1_000L, "Lunch"),
                TransactionItem(2L, TransactionType.EXPENSE, 3_000L, 1L, "Food", DateUtils.startOfMonth(currentMonth) + 2_000L, "Dinner", deletedAt = 99L)
            )
        )
        val viewModel = createViewModel(repository)

        backgroundScope.launch { viewModel.uiState.collect { } }
        advanceUntilIdle()

        viewModel.toggleTrashMode()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.trashMode)
        assertEquals(listOf(2L), viewModel.uiState.value.transactions.map { it.id })
        assertTrue(repository.lastDeletedOnly)

        viewModel.toggleSelectionMode()
        viewModel.selectAllVisible()
        advanceUntilIdle()

        val restoreMessage = CompletableDeferred<DataManagementEvent>()
        backgroundScope.launch { restoreMessage.complete(viewModel.events.first()) }
        viewModel.restoreSelected()
        advanceUntilIdle()

        assertEquals(listOf(2L), repository.restoredIds)
        assertEquals("Selected records restored", (restoreMessage.await() as DataManagementEvent.Message).value)
        assertTrue(viewModel.uiState.value.transactions.isEmpty())

        repository.setDeleted(1L, true)
        advanceUntilIdle()
        assertEquals(listOf(1L), viewModel.uiState.value.transactions.map { it.id })

        val deleteMessage = CompletableDeferred<DataManagementEvent>()
        backgroundScope.launch { deleteMessage.complete(viewModel.events.first()) }
        viewModel.deleteTransaction(1L)
        advanceUntilIdle()

        assertEquals(listOf(1L), repository.hardDeletedIds)
        assertEquals("Record permanently deleted", (deleteMessage.await() as DataManagementEvent.Message).value)
    }

    @Test
    fun batchUpdate_shouldUpdateCategoryAndDate() = runTest {
        val currentMonth = DateUtils.currentYearMonth()
        val originalDate = DateUtils.startOfMonth(currentMonth) + 1_000L
        val updatedDate = DateUtils.startOfMonth(currentMonth) + 86_400_000L
        val repository = FakeTransactionRepository(
            listOf(
                TransactionItem(1L, TransactionType.EXPENSE, 2_000L, 1L, "Food", originalDate, "Lunch"),
                TransactionItem(2L, TransactionType.EXPENSE, 3_000L, 1L, "Food", originalDate, "Dinner")
            )
        )
        val viewModel = createViewModel(repository)

        backgroundScope.launch { viewModel.uiState.collect { } }
        advanceUntilIdle()

        viewModel.toggleSelectionMode()
        viewModel.selectAllVisible()
        advanceUntilIdle()
        viewModel.updateSelectedCategory(2L)
        advanceUntilIdle()

        assertEquals(setOf(1L, 2L), repository.updatedCategoryIds.toSet())
        assertEquals(listOf(2L, 2L), viewModel.uiState.value.transactions.map { it.categoryId })

        viewModel.toggleSelectionMode()
        viewModel.selectAllVisible()
        advanceUntilIdle()
        viewModel.updateSelectedDate(updatedDate)
        advanceUntilIdle()

        assertEquals(setOf(1L, 2L), repository.updatedDateIds.toSet())
        assertEquals(listOf(updatedDate, updatedDate), viewModel.uiState.value.transactions.map { it.dateMillis })
    }

    private fun createViewModel(repository: FakeTransactionRepository): DataManagementViewModel {
        return DataManagementViewModel(
            transactionRepository = repository,
            categoryRepository = FakeCategoryRepository(defaultCategories()),
            settingsRepository = FakeSettingsRepository()
        )
    }

    private fun defaultCategories(): List<CategoryItem> = listOf(
        CategoryItem(1L, "Food", CategoryType.EXPENSE, "", true, true, 1),
        CategoryItem(2L, "Transport", CategoryType.EXPENSE, "", true, true, 2),
        CategoryItem(3L, "Salary", CategoryType.INCOME, "", true, true, 3)
    )

    private class FakeTransactionRepository(
        transactions: List<TransactionItem>
    ) : TransactionRepository {
        private val state = MutableStateFlow(transactions)

        var lastStart: Long? = null
        var lastEnd: Long? = null
        var lastDeletedOnly: Boolean = false

        val softDeletedIds = mutableListOf<Long>()
        val restoredIds = mutableListOf<Long>()
        val hardDeletedIds = mutableListOf<Long>()
        val updatedCategoryIds = mutableListOf<Long>()
        val updatedDateIds = mutableListOf<Long>()

        override fun observeRecentTransactions(limit: Int): Flow<List<TransactionItem>> {
            return state.map { items ->
                items.filter { it.deletedAt == null }.sortedByDescending { it.dateMillis }.take(limit)
            }
        }

        override fun observeTransactions(
            startMillis: Long?,
            endMillis: Long?,
            keyword: String,
            categoryId: Long?,
            deletedOnly: Boolean
        ): Flow<List<TransactionItem>> {
            lastStart = startMillis
            lastEnd = endMillis
            lastDeletedOnly = deletedOnly
            return state.map { items ->
                items.filter { item ->
                    val matchesDeleted = if (deletedOnly) item.deletedAt != null else item.deletedAt == null
                    val matchesStart = startMillis == null || item.dateMillis >= startMillis
                    val matchesEnd = endMillis == null || item.dateMillis <= endMillis
                    val matchesKeyword = keyword.isBlank() || item.note.contains(keyword)
                    val matchesCategory = categoryId == null || item.categoryId == categoryId
                    matchesDeleted && matchesStart && matchesEnd && matchesKeyword && matchesCategory
                }
            }
        }

        override fun observeAvailableMonths(deletedOnly: Boolean): Flow<List<String>> {
            return state.map { items ->
                items.asSequence()
                    .filter { if (deletedOnly) it.deletedAt != null else it.deletedAt == null }
                    .map { DateUtils.formatMonth(it.dateMillis) }
                    .distinct()
                    .sortedDescending()
                    .toList()
            }
        }

        override fun observeSummary(startMillis: Long?, endMillis: Long?): Flow<TransactionSummary> = MutableStateFlow(TransactionSummary())
        override fun observeExpenseCategoryTotals(startMillis: Long?, endMillis: Long?): Flow<List<CategoryTotal>> = MutableStateFlow(emptyList())
        override fun observeMonthlyTotals(startMillis: Long, limit: Int): Flow<List<MonthlyTotal>> = MutableStateFlow(emptyList())
        override suspend fun getById(id: Long): TransactionItem? = state.value.firstOrNull { it.id == id }
        override suspend fun insertOrUpdate(item: TransactionItem) = Unit
        override suspend fun delete(id: Long) {
            delete(listOf(id))
        }

        override suspend fun delete(ids: List<Long>) {
            softDeletedIds.addAll(ids)
            mutate(ids) { item -> item.copy(deletedAt = 1L) }
        }

        override suspend fun restore(ids: List<Long>) {
            restoredIds.addAll(ids)
            mutate(ids) { item -> item.copy(deletedAt = null) }
        }

        override suspend fun hardDelete(ids: List<Long>) {
            hardDeletedIds.addAll(ids)
            state.value = state.value.filterNot { it.id in ids }
        }

        override suspend fun updateCategory(ids: List<Long>, categoryId: Long) {
            updatedCategoryIds.clear()
            updatedCategoryIds.addAll(ids)
            val name = when (categoryId) {
                1L -> "Food"
                2L -> "Transport"
                3L -> "Salary"
                else -> "Unknown"
            }
            mutate(ids) { item -> item.copy(categoryId = categoryId, categoryName = name) }
        }

        override suspend fun updateDate(ids: List<Long>, dateMillis: Long) {
            updatedDateIds.clear()
            updatedDateIds.addAll(ids)
            mutate(ids) { item -> item.copy(dateMillis = dateMillis) }
        }

        override suspend fun exportRows(): List<TransactionItem> = state.value.filter { it.deletedAt == null }
        override suspend fun getTransactionHistoryByNote(normalizedNote: String): List<TransactionItem> = emptyList()
        override suspend fun migrateCategory(sourceCategoryId: Long, targetCategoryId: Long) = Unit
        override suspend fun getExpenseValuesByCategory(categoryId: Long, startMillis: Long, endMillis: Long): List<Long> = emptyList()
        override suspend fun getExpenseSum(startMillis: Long, endMillis: Long, categoryId: Long?): Long = 0L

        fun setDeleted(id: Long, deleted: Boolean) {
            mutate(listOf(id)) { item -> item.copy(deletedAt = if (deleted) 1L else null) }
        }

        private fun mutate(ids: List<Long>, transform: (TransactionItem) -> TransactionItem) {
            state.value = state.value.map { item ->
                if (item.id in ids) transform(item) else item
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

    private class FakeSettingsRepository : SettingsRepository {
        override fun observeSettings(): Flow<AppSettings> = MutableStateFlow(AppSettings(currencySymbol = "$"))
        override suspend fun update(settings: AppSettings) = Unit
    }
}
