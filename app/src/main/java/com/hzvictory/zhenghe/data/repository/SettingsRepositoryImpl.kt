package com.hzvictory.zhenghe.data.repository

import com.hzvictory.zhenghe.data.preferences.SettingsDataStore
import com.hzvictory.zhenghe.domain.model.AppSettings
import kotlinx.coroutines.flow.Flow

class SettingsRepositoryImpl(
    private val settingsDataStore: SettingsDataStore
) : SettingsRepository {
    override fun observeSettings(): Flow<AppSettings> = settingsDataStore.settingsFlow

    override suspend fun update(settings: AppSettings) {
        settingsDataStore.update(settings)
    }
}
