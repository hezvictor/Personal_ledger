package com.hzvictory.zhenghe.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "budgets",
    indices = [Index(value = ["yearMonth", "categoryId"], unique = true)]
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val yearMonth: String,
    val categoryId: Long?,
    val amountInCent: Long,
    val createdAt: Long,
    val updatedAt: Long
)
