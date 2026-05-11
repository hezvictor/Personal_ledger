package com.hzvictory.zhenghe.data.repository

import com.hzvictory.zhenghe.domain.model.AppSettings
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    fun observeSettings(): Flow<AppSettings>
    suspend fun update(settings: AppSettings)
}
