package com.hzvictory.zhenghe.utils

import com.hzvictory.zhenghe.data.repository.CategoryRepository
import com.hzvictory.zhenghe.data.repository.FeedbackRepository
import com.hzvictory.zhenghe.domain.model.CategoryItem
import com.hzvictory.zhenghe.domain.model.CategoryType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class CategoryRecommenderTest {
    @Test
    fun recommend_shouldPreferKeywordAndFeedbackMatchedCategory() = runBlocking {
        val categories = listOf(
            CategoryItem(1, "餐饮", CategoryType.EXPENSE, "", true, true, 1),
            CategoryItem(2, "交通", CategoryType.EXPENSE, "", true, true, 2),
            CategoryItem(3, "其他支出", CategoryType.EXPENSE, "", true, true, 3)
        )
        val recommender = CategoryRecommender(
            categoryRepository = FakeCategoryRepository(categories),
            feedbackRepository = FakeFeedbackRepository(mapOf("打车回家" to mapOf(2L to 2)))
        )

        val result = recommender.recommend("打车回家", CategoryType.EXPENSE)

        assertEquals(2L, result.first().categoryId)
        assertEquals("交通", result.first().categoryName)
    }

    private class FakeCategoryRepository(
        private val categories: List<CategoryItem>
    ) : CategoryRepository {
        override fun observeActiveCategories(): Flow<List<CategoryItem>> = flowOf(categories)
        override fun observeAllCategories(): Flow<List<CategoryItem>> = flowOf(categories)
        override suspend fun getByType(type: CategoryType): List<CategoryItem> = categories.filter { it.type == type }
        override suspend fun getById(id: Long): CategoryItem? = categories.firstOrNull { it.id == id }
        override suspend fun isNameAvailable(name: String, excludeId: Long): Boolean = true
        override suspend fun save(category: CategoryItem): Long = category.id
        override suspend fun countLinkedTransactions(categoryId: Long): Int = 0
        override suspend fun delete(id: Long) = Unit
        override suspend fun deleteWithTransactions(categoryId: Long) = Unit
        override suspend fun migrateTransactionsAndDelete(categoryId: Long, targetCategoryId: Long) = Unit
    }

    private class FakeFeedbackRepository(
        private val counts: Map<String, Map<Long, Int>>
    ) : FeedbackRepository {
        override suspend fun getFeedbackCounts(normalizedNote: String): Map<Long, Int> = counts[normalizedNote].orEmpty()
        override suspend fun recordFeedback(normalizedNote: String, predictedCategoryId: Long?, selectedCategoryId: Long) = Unit
    }
}
