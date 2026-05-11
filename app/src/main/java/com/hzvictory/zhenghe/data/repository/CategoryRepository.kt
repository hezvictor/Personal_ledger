package com.hzvictory.zhenghe.data.repository

import com.hzvictory.zhenghe.domain.model.CategoryItem
import com.hzvictory.zhenghe.domain.model.CategoryType
import kotlinx.coroutines.flow.Flow

interface CategoryRepository {
    fun observeActiveCategories(): Flow<List<CategoryItem>>
    fun observeAllCategories(): Flow<List<CategoryItem>>
    suspend fun getByType(type: CategoryType): List<CategoryItem>
    suspend fun getById(id: Long): CategoryItem?
    suspend fun isNameAvailable(name: String, excludeId: Long = 0L): Boolean
    suspend fun save(category: CategoryItem): Long
    suspend fun countLinkedTransactions(categoryId: Long): Int
    suspend fun delete(id: Long)
    suspend fun deleteWithTransactions(categoryId: Long)
    suspend fun migrateTransactionsAndDelete(categoryId: Long, targetCategoryId: Long)
}
