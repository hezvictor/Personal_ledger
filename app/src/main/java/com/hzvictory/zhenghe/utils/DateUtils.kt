package com.hzvictory.zhenghe.utils

import com.hzvictory.zhenghe.ui.common.DateRangeFilter
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DateUtils {
    private const val DAY_IN_MILLIS = 24L * 60 * 60 * 1000

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private val monthFormat = SimpleDateFormat("yyyy-MM", Locale.getDefault())
    private val displayDateFormat = SimpleDateFormat("yyyy.M.d", Locale.getDefault())
    private val monthDayFormat = SimpleDateFormat("M/d", Locale.getDefault())

    fun formatDate(timeMillis: Long): String = dateFormat.format(Date(timeMillis))

    fun formatMonth(timeMillis: Long): String = monthFormat.format(Date(timeMillis))

    fun formatDisplayDate(timeMillis: Long): String = displayDateFormat.format(Date(timeMillis))

    fun formatMonthDay(timeMillis: Long): String = monthDayFormat.format(Date(timeMillis))

    fun formatYearMonthLabel(yearMonth: String): String {
        val parts = yearMonth.split("-")
        return "${parts[0]}年${parts[1].toInt()}月"
    }

    fun startOfToday(): Long = startOfDay(System.currentTimeMillis())

    fun endOfToday(): Long = endOfDay(System.currentTimeMillis())

    fun startOfDay(timeMillis: Long): Long {
        val calendar = Calendar.getInstance().apply { timeInMillis = timeMillis }
        return calendar.apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun endOfDay(timeMillis: Long): Long {
        val calendar = Calendar.getInstance().apply { timeInMillis = timeMillis }
        return calendar.apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
    }

    fun startOfWeek(timeMillis: Long = System.currentTimeMillis()): Long {
        val calendar = Calendar.getInstance().apply { this.timeInMillis = timeMillis }
        val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
        val offset = if (dayOfWeek == Calendar.SUNDAY) -6 else Calendar.MONDAY - dayOfWeek
        calendar.add(Calendar.DAY_OF_MONTH, offset)
        return startOfDay(calendar.timeInMillis)
    }

    fun endOfWeek(timeMillis: Long = System.currentTimeMillis()): Long {
        return endOfDay(startOfWeek(timeMillis) + 6 * DAY_IN_MILLIS)
    }

    fun startOfMonth(): Long = startOfMonth(System.currentTimeMillis())

    fun startOfMonth(timeMillis: Long): Long {
        val calendar = Calendar.getInstance().apply { this.timeInMillis = timeMillis }
        return calendar.apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun endOfMonth(timeMillis: Long = System.currentTimeMillis()): Long {
        val calendar = Calendar.getInstance().apply { this.timeInMillis = timeMillis }
        return calendar.apply {
            set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
    }

    fun startOfMonth(yearMonth: String): Long {
        val parts = yearMonth.split("-")
        val calendar = Calendar.getInstance().apply {
            set(Calendar.YEAR, parts[0].toInt())
            set(Calendar.MONTH, parts[1].toInt() - 1)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return calendar.timeInMillis
    }

    fun endOfMonth(yearMonth: String): Long = endOfMonth(startOfMonth(yearMonth))

    fun currentYearMonth(): String = formatMonth(System.currentTimeMillis())

    fun previousYearMonth(yearMonth: String): String {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = startOfMonth(yearMonth)
            add(Calendar.MONTH, -1)
        }
        return formatMonth(calendar.timeInMillis)
    }

    fun sixMonthsAgoStart(referenceYearMonth: String = currentYearMonth()): Long {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = startOfMonth(referenceYearMonth)
            add(Calendar.MONTH, -5)
        }
        return startOfMonth(calendar.timeInMillis)
    }

    fun weekOfMonth(timeMillis: Long): Int {
        val currentWeekStart = startOfWeek(timeMillis)
        val firstWeekStart = startOfWeek(startOfMonth(timeMillis))
        return (((currentWeekStart - firstWeekStart) / DAY_IN_MILLIS) / 7).toInt() + 1
    }

    fun buildRangeDescription(
        range: DateRangeFilter,
        selectedMonth: String? = null,
        referenceTime: Long = System.currentTimeMillis()
    ): String {
        return when (range) {
            DateRangeFilter.TODAY -> "显示今天 ${formatDisplayDate(referenceTime)} 的数据"
            DateRangeFilter.WEEK -> {
                val start = startOfWeek(referenceTime)
                val end = endOfWeek(referenceTime)
                "显示 ${formatDisplayDate(start)} - ${formatDisplayDate(end)} 的数据（第 ${weekOfMonth(referenceTime)} 周）"
            }

            DateRangeFilter.MONTH -> {
                val start = startOfMonth(referenceTime)
                val end = endOfMonth(referenceTime)
                "显示 ${formatDisplayDate(start)} - ${formatDisplayDate(end)} 的数据"
            }

            DateRangeFilter.ALL -> {
                if (selectedMonth == null) {
                    "显示全部数据"
                } else {
                    val start = startOfMonth(selectedMonth)
                    val end = endOfMonth(selectedMonth)
                    "显示 ${formatDisplayDate(start)} - ${formatDisplayDate(end)} 的数据"
                }
            }
        }
    }
}
