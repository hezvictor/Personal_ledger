package com.hzvictory.zhenghe.domain.model

data class BudgetProgress(
    val totalBudgetInCent: Long = 0L,
    val usedInCent: Long = 0L
) {
    val remainingInCent: Long
        get() = totalBudgetInCent - usedInCent

    val ratio: Float
        get() = if (totalBudgetInCent <= 0L) 0f else usedInCent.toFloat() / totalBudgetInCent.toFloat()
}
