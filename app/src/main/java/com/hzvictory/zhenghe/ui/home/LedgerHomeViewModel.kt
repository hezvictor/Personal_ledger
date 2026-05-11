package com.hzvictory.zhenghe.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.hzvictory.zhenghe.data.repository.BudgetRepository
import com.hzvictory.zhenghe.data.repository.SettingsRepository
import com.hzvictory.zhenghe.data.repository.TransactionRepository
import com.hzvictory.zhenghe.domain.model.BudgetProgress
import com.hzvictory.zhenghe.domain.model.TransactionItem
import com.hzvictory.zhenghe.ui.common.DateRangeFilter
import com.hzvictory.zhenghe.utils.DateUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

data class LedgerHomeUiState(
    val currencySymbol: String = "¥",
    val todayExpense: Long = 0L,
    val todayIncome: Long = 0L,
    val monthExpense: Long = 0L,
    val monthIncome: Long = 0L,
    val budgetProgress: BudgetProgress = BudgetProgress(),
    val hasBudget: Boolean = false,
    val transactions: List<TransactionItem> = emptyList(),
    val rangeFilter: DateRangeFilter = DateRangeFilter.MONTH,
    val rangeDescription: String = DateUtils.buildRangeDescription(DateRangeFilter.MONTH)
)

@OptIn(ExperimentalCoroutinesApi::class)
class LedgerHomeViewModel(
    private val transactionRepository: TransactionRepository,
    private val budgetRepository: BudgetRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {
    private val rangeFilter = MutableStateFlow(DateRangeFilter.MONTH)

    private val transactionsFlow = rangeFilter.flatMapLatest { filter ->
        transactionRepository.observeTransactions(filter.startMillis(), filter.endMillis(), "", null)
    }

    private val staticUiData = combine(
        settingsRepository.observeSettings(),
        transactionRepository.observeSummary(DateUtils.startOfToday(), DateUtils.endOfToday()),
        transactionRepository.observeSummary(DateUtils.startOfMonth(), DateUtils.endOfMonth()),
        budgetRepository.observeMonthBudgets(DateUtils.currentYearMonth())
    ) { settings, todaySummary, monthSummary, budgets ->
        StaticUiData(
            currencySymbol = settings.currencySymbol,
            todayExpense = todaySummary.expenseInCent,
            todayIncome = todaySummary.incomeInCent,
            monthExpense = monthSummary.expenseInCent,
            monthIncome = monthSummary.incomeInCent,
            totalBudget = budgets.firstOrNull { it.categoryId == null }?.amountInCent ?: 0L
        )
    }

    val uiState: StateFlow<LedgerHomeUiState> = combine(
        staticUiData,
        transactionsFlow,
        rangeFilter
    ) { staticData, transactions, filter ->
        LedgerHomeUiState(
            currencySymbol = staticData.currencySymbol,
            todayExpense = staticData.todayExpense,
            todayIncome = staticData.todayIncome,
            monthExpense = staticData.monthExpense,
            monthIncome = staticData.monthIncome,
            budgetProgress = BudgetProgress(staticData.totalBudget, staticData.monthExpense),
            hasBudget = staticData.totalBudget > 0L,
            transactions = transactions.take(15),
            rangeFilter = filter,
            rangeDescription = DateUtils.buildRangeDescription(filter)
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LedgerHomeUiState())

    fun updateRange(filter: DateRangeFilter) {
        rangeFilter.value = filter
    }

    companion object {
        fun factory(
            transactionRepository: TransactionRepository,
            budgetRepository: BudgetRepository,
            settingsRepository: SettingsRepository
        ): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return LedgerHomeViewModel(transactionRepository, budgetRepository, settingsRepository) as T
                }
            }
        }
    }

    private data class StaticUiData(
        val currencySymbol: String,
        val todayExpense: Long,
        val todayIncome: Long,
        val monthExpense: Long,
        val monthIncome: Long,
        val totalBudget: Long
    )
}
