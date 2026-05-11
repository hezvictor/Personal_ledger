package com.hzvictory.zhenghe.data.repository

interface FeedbackRepository {
    suspend fun getFeedbackCounts(normalizedNote: String): Map<Long, Int>
    suspend fun recordFeedback(normalizedNote: String, predictedCategoryId: Long?, selectedCategoryId: Long)
}
