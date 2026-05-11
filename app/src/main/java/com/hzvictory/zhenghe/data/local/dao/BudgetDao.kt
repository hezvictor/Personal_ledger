package com.hzvictory.zhenghe.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.hzvictory.zhenghe.data.local.entity.BudgetEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BudgetDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(budget: BudgetEntity): Long

    @Update
    suspend fun update(budget: BudgetEntity)

    @Query("SELECT * FROM budgets WHERE yearMonth = :yearMonth ORDER BY categoryId IS NULL DESC, categoryId ASC")
    fun observeBudgetsForMonth(yearMonth: String): Flow<List<BudgetEntity>>

    @Query(
        """
        SELECT * FROM budgets
        WHERE yearMonth = :yearMonth
          AND ((:categoryId IS NULL AND categoryId IS NULL) OR categoryId = :categoryId)
        LIMIT 1
        """
    )
    suspend fun getBudget(yearMonth: String, categoryId: Long?): BudgetEntity?
}
