package com.hzvictory.zhenghe.domain.model

data class BudgetAlert(
    val type: BudgetAlertType,
    val message: String
)

enum class BudgetAlertType {
    SINGLE_EXPENSE_ABNORMAL,
    DAY_TOTAL_ABNORMAL,
    CATEGORY_BUDGET_WARNING,
    CATEGORY_BUDGET_EXCEEDED,
    TOTAL_BUDGET_EXCEEDED
}
