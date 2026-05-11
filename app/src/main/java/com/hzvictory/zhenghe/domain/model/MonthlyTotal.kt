package com.hzvictory.zhenghe.domain.model

data class MonthlyTotal(
    val period: String,
    val incomeInCent: Long,
    val expenseInCent: Long
)
