package com.hzvictory.zhenghe.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.hzvictory.zhenghe.domain.model.AppSettings
import com.hzvictory.zhenghe.domain.model.Sensitivity
import com.hzvictory.zhenghe.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SettingsDataStore(context: Context) {
    private val dataStore = PreferenceDataStoreFactory.create(
        produceFile = { context.preferencesDataStoreFile("settings.preferences_pb") }
    )

    val settingsFlow: Flow<AppSettings> = dataStore.data.map { preferences ->
        AppSettings(
            currencySymbol = preferences[KEY_CURRENCY] ?: "¥",
            themeMode = parseThemeMode(preferences[KEY_THEME]),
            aiRecommendationEnabled = preferences[KEY_AI_ENABLED] ?: true,
            aiLedgerParsingEnabled = preferences[KEY_AI_LEDGER_ENABLED] ?: true,
            aiMonthlyInsightEnabled = preferences[KEY_AI_MONTHLY_ENABLED] ?: true,
            sensitivity = parseSensitivity(preferences[KEY_SENSITIVITY])
        )
    }

    suspend fun update(settings: AppSettings) {
        dataStore.edit { preferences ->
            preferences[KEY_CURRENCY] = settings.currencySymbol
            preferences[KEY_THEME] = settings.themeMode.name
            preferences[KEY_AI_ENABLED] = settings.aiRecommendationEnabled
            preferences[KEY_AI_LEDGER_ENABLED] = settings.aiLedgerParsingEnabled
            preferences[KEY_AI_MONTHLY_ENABLED] = settings.aiMonthlyInsightEnabled
            preferences[KEY_SENSITIVITY] = settings.sensitivity.name
        }
    }

    private companion object {
        val KEY_CURRENCY = stringPreferencesKey("currency_symbol")
        val KEY_THEME = stringPreferencesKey("theme_mode")
        val KEY_AI_ENABLED = booleanPreferencesKey("ai_enabled")
        val KEY_AI_LEDGER_ENABLED = booleanPreferencesKey("ai_ledger_enabled")
        val KEY_AI_MONTHLY_ENABLED = booleanPreferencesKey("ai_monthly_enabled")
        val KEY_SENSITIVITY = stringPreferencesKey("sensitivity")
    }
}

internal fun parseThemeMode(value: String?): ThemeMode {
    return ThemeMode.entries.firstOrNull { it.name == value } ?: ThemeMode.SYSTEM
}

internal fun parseSensitivity(value: String?): Sensitivity {
    return Sensitivity.entries.firstOrNull { it.name == value } ?: Sensitivity.NORMAL
}
