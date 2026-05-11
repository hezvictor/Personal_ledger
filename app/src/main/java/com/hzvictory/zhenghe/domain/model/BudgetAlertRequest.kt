package com.hzvictory.zhenghe.domain.model

data class BudgetAlertRequest(
    val amountInCent: Long,
    val categoryName: String,
    val sensitivity: Sensitivity,
    val recentCategoryExpenseValues: List<Long>,
    val todaySpentBeforeInCent: Long,
    val dayBudgetInCent: Long?,
    val categoryBudgetInCent: Long?,
    val categorySpentBeforeInCent: Long,
    val totalBudgetInCent: Long?,
    val totalSpentBeforeInCent: Long
)
