package com.hzvictory.zhenghe.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.hzvictory.zhenghe.data.repository.SettingsRepository
import com.hzvictory.zhenghe.domain.model.AppSettings
import com.hzvictory.zhenghe.domain.model.Sensitivity
import com.hzvictory.zhenghe.domain.model.ThemeMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settingsRepository: SettingsRepository
) : ViewModel() {
    val settings: StateFlow<AppSettings> = settingsRepository.observeSettings()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    fun save(
        currency: String,
        themeMode: ThemeMode,
        aiRecommendationEnabled: Boolean,
        aiLedgerParsingEnabled: Boolean,
        aiMonthlyInsightEnabled: Boolean,
        sensitivity: Sensitivity
    ) {
        viewModelScope.launch {
            settingsRepository.update(
                AppSettings(
                    currencySymbol = currency.ifBlank { "¥" },
                    themeMode = themeMode,
                    aiRecommendationEnabled = aiRecommendationEnabled,
                    aiLedgerParsingEnabled = aiLedgerParsingEnabled,
                    aiMonthlyInsightEnabled = aiMonthlyInsightEnabled,
                    sensitivity = sensitivity
                )
            )
        }
    }

    companion object {
        fun factory(settingsRepository: SettingsRepository): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SettingsViewModel(settingsRepository) as T
                }
            }
        }
    }
}
