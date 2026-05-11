package com.hzvictory.zhenghe.ui.category

import com.hzvictory.zhenghe.MainDispatcherRule
import com.hzvictory.zhenghe.data.repository.CategoryRepository
import com.hzvictory.zhenghe.domain.model.CategoryItem
import com.hzvictory.zhenghe.domain.model.CategoryType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CategoryManageViewModelTest {
    @get:Rule
    val dispatcherRule = MainDispatcherRule()

    @Test
    fun saveCategory_whenNameBlank_shouldEmitValidationMessage() = runTest {
        val viewModel = CategoryManageViewModel(FakeCategoryRepository(defaultCategories()))
        val event = backgroundScope.async { viewModel.events.first() }

        viewModel.saveCategory(0L, "   ", CategoryType.EXPENSE, "category", 1)
        advanceUntilIdle()

        assertTrue((event.await() as CategoryManageEvent.Message).value.isNotBlank())
    }

    @Test
    fun saveCategory_whenDuplicate_shouldEmitDuplicateMessage() = runTest {
        val repository = FakeCategoryRepository(defaultCategories(), availableNames = mapOf("餐饮" to false))
        val viewModel = CategoryManageViewModel(repository)
        val event = backgroundScope.async { viewModel.events.first() }

        viewModel.saveCategory(0L, "餐饮", CategoryType.EXPENSE, "category", 1)
        advanceUntilIdle()

        assertTrue((event.await() as CategoryManageEvent.Message).value.isNotBlank())
    }

    @Test
    fun requestDelete_whenUnused_shouldEmitUnusedConfirmation() = runTest {
        val viewModel = CategoryManageViewModel(FakeCategoryRepository(defaultCategories()))
        val event = backgroundScope.async { viewModel.events.first() }

        viewModel.requestDelete(defaultCategories().first())
        advanceUntilIdle()

        assertTrue(event.await() is CategoryManageEvent.ConfirmDeleteUnused)
    }

    @Test
    fun requestDelete_whenUsed_shouldProvideMigrationTargets() = runTest {
        val repository = FakeCategoryRepository(defaultCategories(), usageCounts = mapOf(1L to 2))
        val viewModel = CategoryManageViewModel(repository)
        backgroundScope.async { viewModel.uiItems.first { it.isNotEmpty() } }.await()
        val event = backgroundScope.async { viewModel.events.first() }

        viewModel.requestDelete(defaultCategories().first())
        advanceUntilIdle()

        val value = event.await() as CategoryManageEvent.ConfirmDeleteInUse
        assertEquals(2, value.usageCount)
        assertEquals(listOf(2L), value.migrationTargets.map { it.id })
    }

    @Test
    fun migrateAndDelete_shouldCallRepositoryAndEmitSuccessMessage() = runTest {
        val repository = FakeCategoryRepository(defaultCategories(), usageCounts = mapOf(1L to 2))
        val viewModel = CategoryManageViewModel(repository)
        val event = backgroundScope.async { viewModel.events.first() }

        viewModel.migrateAndDelete(defaultCategories().first(), 2L)
        advanceUntilIdle()

        assertEquals(1L to 2L, repository.lastMigration)
        assertTrue((event.await() as CategoryManageEvent.Message).value.isNotBlank())
    }

    private fun defaultCategories(): List<CategoryItem> = listOf(
        CategoryItem(1L, "餐饮", CategoryType.EXPENSE, "", false, true, 1),
        CategoryItem(2L, "其他支出", CategoryType.EXPENSE, "", false, true, 2),
        CategoryItem(3L, "工资", CategoryType.INCOME, "", false, true, 1)
    )

    private class FakeCategoryRepository(
        categories: List<CategoryItem>,
        private val usageCounts: Map<Long, Int> = emptyMap(),
        private val availableNames: Map<String, Boolean> = emptyMap()
    ) : CategoryRepository {
        private val state = MutableStateFlow(categories)

        var lastDeletedId: Long? = null
        var lastDeleteWithTransactionsId: Long? = null
        var lastMigration: Pair<Long, Long>? = null

        override fun observeActiveCategories(): Flow<List<CategoryItem>> = state
        override fun observeAllCategories(): Flow<List<CategoryItem>> = state

        override suspend fun getByType(type: CategoryType): List<CategoryItem> = state.value.filter { it.type == type }

        override suspend fun getById(id: Long): CategoryItem? = state.value.firstOrNull { it.id == id }

        override suspend fun isNameAvailable(name: String, excludeId: Long): Boolean {
            return availableNames[name.trim()] ?: true
        }

        override suspend fun save(category: CategoryItem): Long {
            if (!(availableNames[category.name] ?: true) && category.id == 0L) {
                throw kotlin.IllegalArgumentException("duplicate_category_name")
            }
            return category.id.takeIf { it != 0L } ?: 99L
        }

        override suspend fun countLinkedTransactions(categoryId: Long): Int = usageCounts[categoryId] ?: 0

        override suspend fun delete(id: Long) {
            lastDeletedId = id
        }

        override suspend fun deleteWithTransactions(categoryId: Long) {
            lastDeleteWithTransactionsId = categoryId
        }

        override suspend fun migrateTransactionsAndDelete(categoryId: Long, targetCategoryId: Long) {
            lastMigration = categoryId to targetCategoryId
        }
    }
}
