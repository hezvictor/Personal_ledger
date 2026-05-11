package com.hzvictory.zhenghe.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.hzvictory.zhenghe.data.repository.SettingsRepository
import com.hzvictory.zhenghe.data.repository.TransactionRepository
import com.hzvictory.zhenghe.domain.model.CategoryTotal
import com.hzvictory.zhenghe.domain.model.MonthlyTotal
import com.hzvictory.zhenghe.domain.model.TransactionItem
import com.hzvictory.zhenghe.domain.model.TransactionType
import com.hzvictory.zhenghe.utils.DateUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

data class DailyTrendItem(
    val label: String,
    val incomeInCent: Long,
    val expenseInCent: Long,
    val progress: Int
)

data class StatsUiState(
    val currencySymbol: String = "¥",
    val selectedMonth: String = DateUtils.currentYearMonth(),
    val availableMonths: List<String> = listOf(DateUtils.currentYearMonth()),
    val monthIncome: Long = 0L,
    val monthExpense: Long = 0L,
    val balanceInCent: Long = 0L,
    val transactionCount: Int = 0,
    val topExpenseCategory: String = "暂无",
    val categoryTotals: List<CategoryTotal> = emptyList(),
    val dailyTrends: List<DailyTrendItem> = emptyList(),
    val monthlyTotals: List<MonthlyTotal> = emptyList(),
    val pieChartEntries: List<PieChartEntry> = emptyList(),
    val barChartEntries: List<BarChartEntry> = emptyList(),
    val lineChartEntries: List<LineChartEntry> = emptyList(),
    val empty: Boolean = true
)

@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModel(
    private val transactionRepository: TransactionRepository,
    settingsRepository: SettingsRepository
) : ViewModel() {
    private val selectedMonth = MutableStateFlow(DateUtils.currentYearMonth())

    private val selectedMonthTransactions = selectedMonth.flatMapLatest { yearMonth ->
        transactionRepository.observeTransactions(
            startMillis = DateUtils.startOfMonth(yearMonth),
            endMillis = DateUtils.endOfMonth(yearMonth),
            keyword = "",
            categoryId = null
        )
    }

    private val recentMonthlyTotals = transactionRepository.observeMonthlyTotals(
        startMillis = DateUtils.sixMonthsAgoStart(),
        limit = 6
    )

    val uiState: StateFlow<StatsUiState> = combine(
        settingsRepository.observeSettings(),
        transactionRepository.observeAvailableMonths(),
        selectedMonth,
        selectedMonthTransactions,
        recentMonthlyTotals
    ) { settings, months, month, transactions, monthlyTotals ->
        val availableMonths = (months + month).distinct().sortedDescending()
        val monthIncome = transactions
            .filter { it.type == TransactionType.INCOME }
            .sumOf { it.amountInCent }
        val monthExpense = transactions
            .filter { it.type == TransactionType.EXPENSE }
            .sumOf { it.amountInCent }
        val categoryTotals = transactions
            .filter { it.type == TransactionType.EXPENSE }
            .groupBy { it.categoryId to it.categoryName }
            .map { (key, rows) ->
                CategoryTotal(
                    categoryId = key.first,
                    categoryName = key.second,
                    totalInCent = rows.sumOf { it.amountInCent }
                )
            }
            .sortedByDescending { it.totalInCent }

        StatsUiState(
            currencySymbol = settings.currencySymbol,
            selectedMonth = month,
            availableMonths = availableMonths,
            monthIncome = monthIncome,
            monthExpense = monthExpense,
            balanceInCent = monthIncome - monthExpense,
            transactionCount = transactions.size,
            topExpenseCategory = categoryTotals.firstOrNull()?.categoryName ?: "暂无",
            categoryTotals = categoryTotals,
            dailyTrends = transactions.buildDailyTrends(),
            monthlyTotals = monthlyTotals,
            pieChartEntries = categoryTotals.map { PieChartEntry(it.categoryName, it.totalInCent) }.take(5),
            barChartEntries = monthlyTotals.map { BarChartEntry(it.period, it.expenseInCent) },
            lineChartEntries = transactions.buildDailyTrends().map { LineChartEntry(it.label, it.expenseInCent + it.incomeInCent) },
            empty = transactions.isEmpty()
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsUiState())

    fun selectMonth(yearMonth: String) {
        selectedMonth.value = yearMonth
    }

    companion object {
        fun factory(
            transactionRepository: TransactionRepository,
            settingsRepository: SettingsRepository
        ): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return StatsViewModel(transactionRepository, settingsRepository) as T
                }
            }
        }
    }
}

private fun List<TransactionItem>.buildDailyTrends(): List<DailyTrendItem> {
    if (isEmpty()) return emptyList()
    val grouped = groupBy { DateUtils.startOfDay(it.dateMillis) }.toSortedMap()
    val maxDayTotal = grouped.values.maxOf { rows -> rows.sumOf { it.amountInCent } }.coerceAtLeast(1L)
    return grouped.map { (dayMillis, rows) ->
        val income = rows.filter { it.type == TransactionType.INCOME }.sumOf { it.amountInCent }
        val expense = rows.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountInCent }
        DailyTrendItem(
            label = DateUtils.formatMonthDay(dayMillis),
            incomeInCent = income,
            expenseInCent = expense,
            progress = (((income + expense).toFloat() / maxDayTotal.toFloat()) * 100).toInt().coerceIn(0, 100)
        )
    }
}
