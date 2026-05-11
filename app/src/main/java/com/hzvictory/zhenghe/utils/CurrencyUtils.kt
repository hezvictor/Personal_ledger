package com.hzvictory.zhenghe.utils

import java.text.DecimalFormat

object CurrencyUtils {
    private val decimalFormat = DecimalFormat("0.00")

    fun format(amountInCent: Long, symbol: String = "¥"): String {
        val sign = if (amountInCent < 0L) "-" else ""
        val value = kotlin.math.abs(amountInCent) / 100.0
        return sign + symbol + decimalFormat.format(value)
    }

    fun parseToCent(text: String): Long? {
        val clean = text.trim()
        if (clean.isEmpty()) return null
        return runCatching {
            (clean.toBigDecimal() * "100".toBigDecimal()).toLong()
        }.getOrNull()
    }
}
