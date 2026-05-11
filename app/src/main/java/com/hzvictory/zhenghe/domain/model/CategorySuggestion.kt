package com.hzvictory.zhenghe.domain.model

data class CategorySuggestion(
    val categoryId: Long,
    val categoryName: String,
    val score: Int,
    val reason: String = ""
)
