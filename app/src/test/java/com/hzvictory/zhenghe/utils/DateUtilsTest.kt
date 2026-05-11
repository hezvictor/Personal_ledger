package com.hzvictory.zhenghe.utils

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class DateUtilsTest {
    @Test
    fun weekRange_shouldCoverMondayToSunday() {
        val input = calendarOf(2026, 5, 13).timeInMillis
        assertEquals("2026.5.11", DateUtils.formatDisplayDate(DateUtils.startOfWeek(input)))
        assertEquals("2026.5.17", DateUtils.formatDisplayDate(DateUtils.endOfWeek(input)))
        assertEquals(3, DateUtils.weekOfMonth(input))
    }

    @Test
    fun endOfMonth_shouldUseRealMonthLength() {
        val february = calendarOf(2026, 2, 10).timeInMillis
        val april = calendarOf(2026, 4, 10).timeInMillis
        assertEquals("2026.2.28", DateUtils.formatDisplayDate(DateUtils.endOfMonth(february)))
        assertEquals("2026.4.30", DateUtils.formatDisplayDate(DateUtils.endOfMonth(april)))
    }

    private fun calendarOf(year: Int, month: Int, day: Int): Calendar {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }
}
