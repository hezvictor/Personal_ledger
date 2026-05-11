package com.hzvictory.zhenghe.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.hzvictory.zhenghe.data.local.entity.CategoryEntity
import com.hzvictory.zhenghe.domain.model.CategoryType
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(category: CategoryEntity): Long

    @Update
    suspend fun update(category: CategoryEntity)

    @Query("SELECT * FROM categories WHERE isActive = 1 ORDER BY type ASC, sortOrder ASC, id ASC")
    fun observeActiveCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY type ASC, sortOrder ASC, id ASC")
    fun observeAllCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE type = :type AND isActive = 1 ORDER BY sortOrder ASC, id ASC")
    suspend fun getActiveCategoriesByType(type: CategoryType): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CategoryEntity?

    @Query(
        """
        SELECT EXISTS(
            SELECT 1
            FROM categories
            WHERE nameNormalized = :nameNormalized
              AND id != :excludeId
            LIMIT 1
        )
        """
    )
    suspend fun existsByNameNormalized(nameNormalized: String, excludeId: Long): Boolean

    @Query("SELECT COUNT(*) FROM transactions WHERE categoryId = :categoryId AND deletedAt IS NULL")
    suspend fun countLinkedTransactions(categoryId: Long): Int

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM categories ORDER BY type ASC, sortOrder ASC, id ASC")
    suspend fun getAll(): List<CategoryEntity>
}
