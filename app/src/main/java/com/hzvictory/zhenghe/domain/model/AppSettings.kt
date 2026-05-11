package com.hzvictory.zhenghe.domain.model

data class AppSettings(
    val currencySymbol: String = "¥",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val aiRecommendationEnabled: Boolean = true,
    val aiLedgerParsingEnabled: Boolean = true,
    val aiMonthlyInsightEnabled: Boolean = true,
    val sensitivity: Sensitivity = Sensitivity.NORMAL
)
