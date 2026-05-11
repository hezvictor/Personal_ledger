package com.hzvictory.zhenghe.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "feedback_samples",
    indices = [Index(value = ["noteNormalized", "selectedCategoryId"], unique = true)]
)
data class FeedbackSampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val noteNormalized: String,
    val predictedCategoryId: Long?,
    val selectedCategoryId: Long,
    val count: Int,
    val lastUsed: Long
)
