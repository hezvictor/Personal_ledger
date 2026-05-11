package com.hzvictory.zhenghe.app

import com.hzvictory.zhenghe.domain.model.BudgetAlertRequest
import com.hzvictory.zhenghe.domain.model.BudgetAlertType
import com.hzvictory.zhenghe.domain.model.Sensitivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BudgetAlertEngineTest {
    @Test
    fun evaluate_shouldEmitAllExpectedWarnings() {
        val alerts = BudgetAlertEngine().evaluate(
            BudgetAlertRequest(
                amountInCent = 8_000L,
                categoryName = "餐饮",
                sensitivity = Sensitivity.NORMAL,
                recentCategoryExpenseValues = listOf(1_000L, 1_200L, 900L, 1_100L),
                todaySpentBeforeInCent = 4_000L,
                dayBudgetInCent = 5_000L,
                categoryBudgetInCent = 10_000L,
                categorySpentBeforeInCent = 3_000L,
                totalBudgetInCent = 11_000L,
                totalSpentBeforeInCent = 4_000L
            )
        )

        assertTrue(alerts.any { it.type == BudgetAlertType.SINGLE_EXPENSE_ABNORMAL })
        assertTrue(alerts.any { it.type == BudgetAlertType.DAY_TOTAL_ABNORMAL })
        assertTrue(alerts.any { it.type == BudgetAlertType.CATEGORY_BUDGET_EXCEEDED })
        assertTrue(alerts.any { it.type == BudgetAlertType.TOTAL_BUDGET_EXCEEDED })
    }

    @Test
    fun evaluate_shouldStayEmptyWhenUsageIsNormal() {
        val alerts = BudgetAlertEngine().evaluate(
            BudgetAlertRequest(
                amountInCent = 1_000L,
                categoryName = "交通",
                sensitivity = Sensitivity.LOOSE,
                recentCategoryExpenseValues = listOf(900L, 1_000L, 1_100L),
                todaySpentBeforeInCent = 500L,
                dayBudgetInCent = 5_000L,
                categoryBudgetInCent = 20_000L,
                categorySpentBeforeInCent = 2_000L,
                totalBudgetInCent = 50_000L,
                totalSpentBeforeInCent = 8_000L
            )
        )

        assertEquals(0, alerts.size)
    }
}
