package com.hzvictory.zhenghe.domain.model

data class TransactionItem(
    val id: Long,
    val type: TransactionType,
    val amountInCent: Long,
    val categoryId: Long,
    val categoryName: String,
    val dateMillis: Long,
    val note: String,
    val deletedAt: Long? = null,
    val merchantName: String = "",
    val paymentMethod: String = "",
    val sourceText: String = "",
    val aiGenerated: Boolean = false
)
