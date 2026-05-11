package com.hzvictory.zhenghe.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.hzvictory.zhenghe.domain.model.CategoryType

@Entity(
    tableName = "categories",
    indices = [Index(value = ["nameNormalized"], unique = true)]
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val nameNormalized: String = name.trim().lowercase(),
    val type: CategoryType,
    val icon: String,
    val isDefault: Boolean,
    val isActive: Boolean,
    val sortOrder: Int
)
