package com.hzvictory.zhenghe.ui.common

import com.hzvictory.zhenghe.utils.DateUtils

enum class DateRangeFilter {
    TODAY,
    WEEK,
    MONTH,
    ALL;

    fun startMillis(): Long? = when (this) {
        TODAY -> DateUtils.startOfToday()
        WEEK -> DateUtils.startOfWeek()
        MONTH -> DateUtils.startOfMonth()
        ALL -> null
    }

    fun endMillis(): Long? = when (this) {
        TODAY -> DateUtils.endOfToday()
        WEEK -> DateUtils.endOfWeek()
        MONTH -> DateUtils.endOfMonth()
        ALL -> null
    }
}
