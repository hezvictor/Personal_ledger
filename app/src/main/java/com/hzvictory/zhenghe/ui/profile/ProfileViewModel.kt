package com.hzvictory.zhenghe.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.hzvictory.zhenghe.data.repository.SettingsRepository
import com.hzvictory.zhenghe.domain.model.Sensitivity
import com.hzvictory.zhenghe.domain.model.ThemeMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class ProfileViewModel(
    settingsRepository: SettingsRepository
) : ViewModel() {
    val settingsSummary: StateFlow<String> = settingsRepository.observeSettings()
        .map { settings ->
            "货币 ${settings.currencySymbol} · 分类推荐${settings.aiRecommendationEnabled.flag()} · AI记账${settings.aiLedgerParsingEnabled.flag()} · 月度洞察${settings.aiMonthlyInsightEnabled.flag()} · 灵敏度 ${settings.sensitivity.label()} · 主题 ${settings.themeMode.label()}"
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

    companion object {
        fun factory(settingsRepository: SettingsRepository): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ProfileViewModel(settingsRepository) as T
                }
            }
        }
    }
}

private fun Boolean.flag(): String = if (this) "已开启" else "已关闭"

private fun Sensitivity.label(): String = when (this) {
    Sensitivity.LOOSE -> "宽松"
    Sensitivity.NORMAL -> "正常"
    Sensitivity.STRICT -> "严格"
}

private fun ThemeMode.label(): String = when (this) {
    ThemeMode.SYSTEM -> "跟随系统"
    ThemeMode.LIGHT -> "浅色"
    ThemeMode.DARK -> "深色"
}
