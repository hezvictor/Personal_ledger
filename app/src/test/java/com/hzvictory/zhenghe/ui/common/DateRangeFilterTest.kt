package com.hzvictory.zhenghe.ui.common

import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DateRangeFilterTest {
    @Test
    fun all_shouldNotRestrictDates() {
        assertNull(DateRangeFilter.ALL.startMillis())
        assertNull(DateRangeFilter.ALL.endMillis())
    }

    @Test
    fun boundedRanges_shouldProduceOrderedTimestamps() {
        listOf(DateRangeFilter.TODAY, DateRangeFilter.WEEK, DateRangeFilter.MONTH).forEach { filter ->
            val start = filter.startMillis()
            val end = filter.endMillis()
            assertTrue(start != null && end != null && start <= end)
        }
    }
}
