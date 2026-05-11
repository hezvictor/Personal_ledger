package com.hzvictory.zhenghe.data.repository

import com.hzvictory.zhenghe.domain.model.BudgetItem
import kotlinx.coroutines.flow.Flow

interface BudgetRepository {
    fun observeMonthBudgets(yearMonth: String): Flow<List<BudgetItem>>
    suspend fun saveBudget(yearMonth: String, categoryId: Long?, amountInCent: Long)
    suspend fun getBudgetAmount(yearMonth: String, categoryId: Long?): Long?
}
