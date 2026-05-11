package com.hzvictory.zhenghe.data.repository

import com.hzvictory.zhenghe.data.local.dao.FeedbackDao
import com.hzvictory.zhenghe.data.local.entity.FeedbackSampleEntity

class FeedbackRepositoryImpl(
    private val feedbackDao: FeedbackDao
) : FeedbackRepository {
    override suspend fun getFeedbackCounts(normalizedNote: String): Map<Long, Int> {
        return feedbackDao.getFeedbackForNote(normalizedNote).associate { it.selectedCategoryId to it.count }
    }

    override suspend fun recordFeedback(normalizedNote: String, predictedCategoryId: Long?, selectedCategoryId: Long) {
        if (normalizedNote.isBlank()) return
        val now = System.currentTimeMillis()
        val existing = feedbackDao.getFeedback(normalizedNote, selectedCategoryId)
        val entity = if (existing == null) {
            FeedbackSampleEntity(
                noteNormalized = normalizedNote,
                predictedCategoryId = predictedCategoryId,
                selectedCategoryId = selectedCategoryId,
                count = 1,
                lastUsed = now
            )
        } else {
            existing.copy(
                predictedCategoryId = predictedCategoryId,
                count = existing.count + 1,
                lastUsed = now
            )
        }
        if (existing == null) {
            feedbackDao.insert(entity)
        } else {
            feedbackDao.update(entity)
        }
    }
}
