package com.hzvictory.zhenghe.app

import com.hzvictory.zhenghe.data.repository.BudgetRepository
import com.hzvictory.zhenghe.data.repository.TransactionRepository
import com.hzvictory.zhenghe.domain.model.BudgetAlert
import com.hzvictory.zhenghe.domain.model.BudgetAlertRequest
import com.hzvictory.zhenghe.domain.model.Sensitivity
import com.hzvictory.zhenghe.utils.DateUtils
import java.util.Calendar

class BudgetAlertService(
    private val transactionRepository: TransactionRepository,
    private val budgetRepository: BudgetRepository,
    private val engine: BudgetAlertEngine
) {
    suspend fun evaluateExpense(
        amountInCent: Long,
        categoryId: Long,
        categoryName: String,
        dateMillis: Long,
        sensitivity: Sensitivity,
        transactionIdToExclude: Long? = null
    ): List<BudgetAlert> {
        val dayStart = DateUtils.startOfDay(dateMillis)
        val dayEnd = DateUtils.endOfDay(dateMillis)
        val monthStart = DateUtils.startOfMonth(dateMillis)
        val monthKey = DateUtils.formatMonth(dateMillis)
        val recentStart = dateMillis - 30L * 24 * 60 * 60 * 1000
        val existingTransaction = transactionIdToExclude?.let { transactionRepository.getById(it) }
        val totalBudget = budgetRepository.getBudgetAmount(monthKey, null)
        val categoryBudget = budgetRepository.getBudgetAmount(monthKey, categoryId)
        val totalSpentBefore = transactionRepository
            .getExpenseSum(monthStart, dayEnd)
            .minusExistingExpense(existingTransaction, monthStart, dayEnd)
        val categorySpentBefore = transactionRepository
            .getExpenseSum(monthStart, dayEnd, categoryId)
            .minusExistingExpense(existingTransaction, monthStart, dayEnd, categoryId)
        val todaySpentBefore = transactionRepository
            .getExpenseSum(dayStart, dayEnd)
            .minusExistingExpense(existingTransaction, dayStart, dayEnd)
        val daysInMonth = Calendar.getInstance().apply {
            timeInMillis = dateMillis
        }.getActualMaximum(Calendar.DAY_OF_MONTH)
        val dayBudget = totalBudget?.takeIf { it > 0 }?.div(daysInMonth)
        val recentCategoryExpenseValues = transactionRepository
            .getExpenseValuesByCategory(categoryId, recentStart, dayEnd)
            .withoutExistingExpense(existingTransaction, recentStart, dayEnd, categoryId)

        return engine.evaluate(
            BudgetAlertRequest(
                amountInCent = amountInCent,
                categoryName = categoryName,
                sensitivity = sensitivity,
                recentCategoryExpenseValues = recentCategoryExpenseValues,
                todaySpentBeforeInCent = todaySpentBefore,
                dayBudgetInCent = dayBudget,
                categoryBudgetInCent = categoryBudget,
                categorySpentBeforeInCent = categorySpentBefore,
                totalBudgetInCent = totalBudget,
                totalSpentBeforeInCent = totalSpentBefore
            )
        )
    }
}

private fun Long.minusExistingExpense(
    existingTransaction: com.hzvictory.zhenghe.domain.model.TransactionItem?,
    startMillis: Long,
    endMillis: Long,
    categoryId: Long? = null
): Long {
    val deduction = existingTransaction
        ?.takeIf { it.type == com.hzvictory.zhenghe.domain.model.TransactionType.EXPENSE }
        ?.takeIf { it.dateMillis in startMillis..endMillis }
        ?.takeIf { categoryId == null || it.categoryId == categoryId }
        ?.amountInCent
        ?: 0L
    return (this - deduction).coerceAtLeast(0L)
}

private fun List<Long>.withoutExistingExpense(
    existingTransaction: com.hzvictory.zhenghe.domain.model.TransactionItem?,
    startMillis: Long,
    endMillis: Long,
    categoryId: Long
): List<Long> {
    val existingAmount = existingTransaction
        ?.takeIf { it.type == com.hzvictory.zhenghe.domain.model.TransactionType.EXPENSE }
        ?.takeIf { it.categoryId == categoryId }
        ?.takeIf { it.dateMillis in startMillis..endMillis }
        ?.amountInCent
        ?: return this

    val mutable = toMutableList()
    mutable.remove(existingAmount)
    return mutable
}
