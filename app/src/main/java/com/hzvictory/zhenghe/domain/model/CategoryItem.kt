package com.hzvictory.zhenghe.domain.model

data class CategoryItem(
    val id: Long,
    val name: String,
    val type: CategoryType,
    val icon: String,
    val isDefault: Boolean,
    val isActive: Boolean,
    val sortOrder: Int
)
