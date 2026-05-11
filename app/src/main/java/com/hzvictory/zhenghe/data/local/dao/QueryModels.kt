package com.hzvictory.zhenghe.data.local.dao

import com.hzvictory.zhenghe.domain.model.TransactionType

data class TransactionRow(
    val id: Long,
    val type: TransactionType,
    val amountInCent: Long,
    val categoryId: Long,
    val categoryName: String,
    val dateMillis: Long,
    val note: String,
    val deletedAt: Long?,
    val merchantName: String,
    val paymentMethod: String,
    val sourceText: String,
    val aiGenerated: Boolean
)

data class SummaryRow(
    val incomeInCent: Long?,
    val expenseInCent: Long?
)

data class CategoryTotalRow(
    val categoryId: Long,
    val categoryName: String,
    val totalInCent: Long
)

data class MonthlyTotalRow(
    val period: String,
    val incomeInCent: Long,
    val expenseInCent: Long
)

data class FeedbackCountRow(
    val selectedCategoryId: Long,
    val count: Int
)
