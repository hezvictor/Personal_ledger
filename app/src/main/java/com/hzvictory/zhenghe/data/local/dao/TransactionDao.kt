package com.hzvictory.zhenghe.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.hzvictory.zhenghe.data.local.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(transaction: TransactionEntity): Long

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Delete
    suspend fun delete(transaction: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TransactionEntity?

    @Query(
        """
        SELECT t.id, t.type, t.amountInCent, t.categoryId, COALESCE(c.name, '未分类') AS categoryName,
               t.dateMillis, t.note
        FROM transactions t
        LEFT JOIN categories c ON t.categoryId = c.id
        WHERE (:startMillis IS NULL OR t.dateMillis >= :startMillis)
          AND (:endMillis IS NULL OR t.dateMillis <= :endMillis)
          AND (:keyword = '' OR t.note LIKE '%' || :keyword || '%')
          AND (:categoryId IS NULL OR t.categoryId = :categoryId)
        ORDER BY t.dateMillis DESC, t.id DESC
        """
    )
    fun observeTransactions(
        startMillis: Long?,
        endMillis: Long?,
        keyword: String,
        categoryId: Long?
    ): Flow<List<TransactionRow>>

    @Query(
        """
        SELECT t.id, t.type, t.amountInCent, t.categoryId, COALESCE(c.name, '未分类') AS categoryName,
               t.dateMillis, t.note
        FROM transactions t
        LEFT JOIN categories c ON t.categoryId = c.id
        ORDER BY t.dateMillis DESC, t.id DESC
        LIMIT :limit
        """
    )
    fun observeRecentTransactions(limit: Int): Flow<List<TransactionRow>>

    @Query(
        """
        SELECT strftime('%Y-%m', dateMillis / 1000, 'unixepoch', 'localtime') AS period
        FROM transactions
        GROUP BY period
        ORDER BY period DESC
        """
    )
    fun observeAvailableMonths(): Flow<List<String>>

    @Query(
        """
        SELECT
            SUM(CASE WHEN type = 'INCOME' THEN amountInCent ELSE 0 END) AS incomeInCent,
            SUM(CASE WHEN type = 'EXPENSE' THEN amountInCent ELSE 0 END) AS expenseInCent
        FROM transactions
        WHERE (:startMillis IS NULL OR dateMillis >= :startMillis)
          AND (:endMillis IS NULL OR dateMillis <= :endMillis)
        """
    )
    fun observeSummary(startMillis: Long?, endMillis: Long?): Flow<SummaryRow>

    @Query(
        """
        SELECT t.categoryId AS categoryId, COALESCE(c.name, '未分类') AS categoryName, SUM(t.amountInCent) AS totalInCent
        FROM transactions t
        LEFT JOIN categories c ON t.categoryId = c.id
        WHERE t.type = 'EXPENSE'
          AND (:startMillis IS NULL OR t.dateMillis >= :startMillis)
          AND (:endMillis IS NULL OR t.dateMillis <= :endMillis)
        GROUP BY t.categoryId
        ORDER BY totalInCent DESC
        """
    )
    fun observeExpenseCategoryTotals(startMillis: Long?, endMillis: Long?): Flow<List<CategoryTotalRow>>

    @Query(
        """
        SELECT strftime('%Y-%m', dateMillis / 1000, 'unixepoch', 'localtime') AS period,
               SUM(CASE WHEN type = 'INCOME' THEN amountInCent ELSE 0 END) AS incomeInCent,
               SUM(CASE WHEN type = 'EXPENSE' THEN amountInCent ELSE 0 END) AS expenseInCent
        FROM transactions
        WHERE dateMillis >= :startMillis
        GROUP BY period
        ORDER BY period DESC
        LIMIT :limit
        """
    )
    fun observeMonthlyTotals(startMillis: Long, limit: Int): Flow<List<MonthlyTotalRow>>

    @Query(
        """
        SELECT * FROM transactions
        WHERE LOWER(TRIM(note)) = :normalizedNote
        ORDER BY updatedAt DESC
        LIMIT 20
        """
    )
    suspend fun getTransactionsForNote(normalizedNote: String): List<TransactionEntity>

    @Query("UPDATE transactions SET categoryId = :targetCategoryId WHERE categoryId = :sourceCategoryId")
    suspend fun migrateCategory(sourceCategoryId: Long, targetCategoryId: Long)

    @Query("DELETE FROM transactions WHERE categoryId = :categoryId")
    suspend fun deleteByCategory(categoryId: Long)

    @Query(
        """
        SELECT t.id, t.type, t.amountInCent, t.categoryId, COALESCE(c.name, '未分类') AS categoryName,
               t.dateMillis, t.note
        FROM transactions t
        LEFT JOIN categories c ON t.categoryId = c.id
        ORDER BY t.dateMillis DESC, t.id DESC
        """
    )
    suspend fun getAllExportRows(): List<TransactionRow>

    @Query(
        """
        SELECT amountInCent
        FROM transactions
        WHERE type = 'EXPENSE'
          AND categoryId = :categoryId
          AND dateMillis >= :startMillis
          AND dateMillis <= :endMillis
        ORDER BY dateMillis DESC
        """
    )
    suspend fun getExpenseValuesByCategory(categoryId: Long, startMillis: Long, endMillis: Long): List<Long>

    @Query(
        """
        SELECT COALESCE(SUM(amountInCent), 0)
        FROM transactions
        WHERE type = 'EXPENSE'
          AND dateMillis >= :startMillis
          AND dateMillis <= :endMillis
          AND (:categoryId IS NULL OR categoryId = :categoryId)
        """
    )
    suspend fun getExpenseSum(startMillis: Long, endMillis: Long, categoryId: Long?): Long
}
