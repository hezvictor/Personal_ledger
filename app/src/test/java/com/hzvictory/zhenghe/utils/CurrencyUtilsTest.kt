package com.hzvictory.zhenghe.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CurrencyUtilsTest {
    @Test
    fun format_shouldRenderCurrencyWithTwoDecimals() {
        assertEquals("¥123.45", CurrencyUtils.format(12_345))
        assertEquals("-¥45.67", CurrencyUtils.format(-4_567))
    }

    @Test
    fun parseToCent_shouldConvertValidValues() {
        assertEquals(3_250L, CurrencyUtils.parseToCent("32.50"))
        assertEquals(700L, CurrencyUtils.parseToCent("7"))
    }

    @Test
    fun parseToCent_shouldReturnNullForInvalidValue() {
        assertNull(CurrencyUtils.parseToCent(""))
        assertNull(CurrencyUtils.parseToCent("abc"))
    }
}
