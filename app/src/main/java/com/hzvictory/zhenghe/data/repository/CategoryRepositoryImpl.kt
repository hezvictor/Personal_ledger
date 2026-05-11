package com.hzvictory.zhenghe.data.repository

import androidx.room.withTransaction
import com.hzvictory.zhenghe.data.local.db.AppDatabase
import com.hzvictory.zhenghe.data.local.entity.CategoryEntity
import com.hzvictory.zhenghe.domain.model.CategoryItem
import com.hzvictory.zhenghe.domain.model.CategoryType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class CategoryRepositoryImpl(
    private val database: AppDatabase
) : CategoryRepository {
    private val categoryDao = database.categoryDao()
    private val transactionDao = database.transactionDao()

    override fun observeActiveCategories(): Flow<List<CategoryItem>> {
        return categoryDao.observeActiveCategories().map { list -> list.map { it.toItem() } }
    }

    override fun observeAllCategories(): Flow<List<CategoryItem>> {
        return categoryDao.observeAllCategories().map { list -> list.map { it.toItem() } }
    }

    override suspend fun getByType(type: CategoryType): List<CategoryItem> {
        return categoryDao.getActiveCategoriesByType(type).map { it.toItem() }
    }

    override suspend fun getById(id: Long): CategoryItem? {
        return categoryDao.getById(id)?.toItem()
    }

    override suspend fun isNameAvailable(name: String, excludeId: Long): Boolean {
        val normalizedName = normalizeCategoryName(name)
        if (normalizedName.isBlank()) return false
        return !categoryDao.existsByNameNormalized(normalizedName, excludeId)
    }

    override suspend fun save(category: CategoryItem): Long {
        val normalizedName = normalizeCategoryName(category.name)
        require(normalizedName.isNotBlank()) { "Category name cannot be blank" }
        if (categoryDao.existsByNameNormalized(normalizedName, category.id)) {
            throw IllegalArgumentException(DUPLICATE_CATEGORY_NAME)
        }

        val entity = CategoryEntity(
            id = category.id,
            name = category.name.trim(),
            nameNormalized = normalizedName,
            type = category.type,
            icon = category.icon,
            isDefault = category.isDefault,
            isActive = category.isActive,
            sortOrder = category.sortOrder
        )
        return if (category.id == 0L) {
            categoryDao.insert(entity)
        } else {
            categoryDao.update(entity)
            category.id
        }
    }

    override suspend fun countLinkedTransactions(categoryId: Long): Int {
        return categoryDao.countLinkedTransactions(categoryId)
    }

    override suspend fun delete(id: Long) {
        categoryDao.deleteById(id)
    }

    override suspend fun deleteWithTransactions(categoryId: Long) {
        database.withTransaction {
            transactionDao.deleteByCategory(categoryId)
            categoryDao.deleteById(categoryId)
        }
    }

    override suspend fun migrateTransactionsAndDelete(categoryId: Long, targetCategoryId: Long) {
        database.withTransaction {
            transactionDao.migrateCategory(categoryId, targetCategoryId)
            categoryDao.deleteById(categoryId)
        }
    }

    private fun CategoryEntity.toItem(): CategoryItem {
        return CategoryItem(
            id = id,
            name = name,
            type = type,
            icon = icon,
            isDefault = isDefault,
            isActive = isActive,
            sortOrder = sortOrder
        )
    }

    companion object {
        const val DUPLICATE_CATEGORY_NAME = "duplicate_category_name"

        fun normalizeCategoryName(name: String): String {
            return name.trim().lowercase().replace(Regex("\\s+"), " ")
        }
    }
}
