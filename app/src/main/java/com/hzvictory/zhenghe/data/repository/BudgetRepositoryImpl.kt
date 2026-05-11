package com.hzvictory.zhenghe.data.repository

import com.hzvictory.zhenghe.data.local.dao.BudgetDao
import com.hzvictory.zhenghe.data.local.entity.BudgetEntity
import com.hzvictory.zhenghe.domain.model.BudgetItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class BudgetRepositoryImpl(
    private val budgetDao: BudgetDao
) : BudgetRepository {
    override fun observeMonthBudgets(yearMonth: String): Flow<List<BudgetItem>> {
        return budgetDao.observeBudgetsForMonth(yearMonth).map { list ->
            list.map {
                BudgetItem(
                    categoryId = it.categoryId,
                    categoryName = if (it.categoryId == null) "总预算" else "",
                    amountInCent = it.amountInCent
                )
            }
        }
    }

    override suspend fun saveBudget(yearMonth: String, categoryId: Long?, amountInCent: Long) {
        val now = System.currentTimeMillis()
        val current = budgetDao.getBudget(yearMonth, categoryId)
        val entity = if (current == null) {
            BudgetEntity(
                yearMonth = yearMonth,
                categoryId = categoryId,
                amountInCent = amountInCent,
                createdAt = now,
                updatedAt = now
            )
        } else {
            current.copy(amountInCent = amountInCent, updatedAt = now)
        }
        if (current == null) {
            budgetDao.insert(entity)
        } else {
            budgetDao.update(entity)
        }
    }

    override suspend fun getBudgetAmount(yearMonth: String, categoryId: Long?): Long? {
        return budgetDao.getBudget(yearMonth, categoryId)?.amountInCent
    }
}
