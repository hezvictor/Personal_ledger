package com.hzvictory.zhenghe.app

import com.hzvictory.zhenghe.domain.model.BudgetAlert
import com.hzvictory.zhenghe.domain.model.BudgetAlertRequest
import com.hzvictory.zhenghe.domain.model.BudgetAlertType
import com.hzvictory.zhenghe.domain.model.Sensitivity
import kotlin.math.pow
import kotlin.math.sqrt

class BudgetAlertEngine {
    fun evaluate(request: BudgetAlertRequest): List<BudgetAlert> {
        val alerts = mutableListOf<BudgetAlert>()
        val multiplier = when (request.sensitivity) {
            Sensitivity.LOOSE -> 2.5
            Sensitivity.NORMAL -> 2.0
            Sensitivity.STRICT -> 1.5
        }

        if (request.recentCategoryExpenseValues.size >= 3) {
            val average = request.recentCategoryExpenseValues.average()
            val variance = request.recentCategoryExpenseValues
                .map { (it - average).toDouble().pow(2) }
                .average()
            val threshold = average + multiplier * sqrt(variance)
            if (request.amountInCent > threshold) {
                alerts += BudgetAlert(
                    type = BudgetAlertType.SINGLE_EXPENSE_ABNORMAL,
                    message = "这笔${request.categoryName}支出明显高于近期平均水平"
                )
            }
        }

        request.dayBudgetInCent?.takeIf { it > 0 }?.let { dayBudget ->
            val afterSave = request.todaySpentBeforeInCent + request.amountInCent
            if (afterSave > (dayBudget * 1.5).toLong()) {
                alerts += BudgetAlert(
                    type = BudgetAlertType.DAY_TOTAL_ABNORMAL,
                    message = "今日累计支出已经超过日均预算的 150%"
                )
            }
        }

        request.categoryBudgetInCent?.takeIf { it > 0 }?.let { categoryBudget ->
            val afterSave = request.categorySpentBeforeInCent + request.amountInCent
            when {
                afterSave > categoryBudget -> alerts += BudgetAlert(
                    type = BudgetAlertType.CATEGORY_BUDGET_EXCEEDED,
                    message = "${request.categoryName}预算已超支"
                )

                afterSave >= (categoryBudget * 0.9).toLong() -> alerts += BudgetAlert(
                    type = BudgetAlertType.CATEGORY_BUDGET_WARNING,
                    message = "${request.categoryName}预算已达到 90%"
                )
            }
        }

        request.totalBudgetInCent?.takeIf { it > 0 }?.let { totalBudget ->
            if (request.totalSpentBeforeInCent + request.amountInCent > totalBudget) {
                alerts += BudgetAlert(
                    type = BudgetAlertType.TOTAL_BUDGET_EXCEEDED,
                    message = "本月总预算已超支"
                )
            }
        }

        return alerts
    }
}
