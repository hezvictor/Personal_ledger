package com.hzvictory.zhenghe.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.hzvictory.zhenghe.data.local.entity.FeedbackSampleEntity

@Dao
interface FeedbackDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(feedback: FeedbackSampleEntity): Long

    @Update
    suspend fun update(feedback: FeedbackSampleEntity)

    @Query(
        """
        SELECT selectedCategoryId, count
        FROM feedback_samples
        WHERE noteNormalized = :normalizedNote
        ORDER BY count DESC, lastUsed DESC
        """
    )
    suspend fun getFeedbackForNote(normalizedNote: String): List<FeedbackCountRow>

    @Query(
        """
        SELECT * FROM feedback_samples
        WHERE noteNormalized = :normalizedNote AND selectedCategoryId = :selectedCategoryId
        LIMIT 1
        """
    )
    suspend fun getFeedback(normalizedNote: String, selectedCategoryId: Long): FeedbackSampleEntity?
}
