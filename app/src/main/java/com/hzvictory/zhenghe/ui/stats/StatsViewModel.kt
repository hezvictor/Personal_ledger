package com.hzvictory.zhenghe.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.hzvictory.zhenghe.ai.model.AiResultState
import com.hzvictory.zhenghe.ai.model.MonthlyInsightPayload
import com.hzvictory.zhenghe.ai.usecase.BuildMonthlyInsightUseCase
import com.hzvictory.zhenghe.ai.usecase.MonthlyInsightPayloadBuilder
import com.hzvictory.zhenghe.data.repository.BudgetRepository
import com.hzvictory.zhenghe.data.repository.MonthlyInsightCacheRepository
import com.hzvictory.zhenghe.data.repository.SettingsRepository
import com.hzvictory.zhenghe.data.repository.TransactionRepository
import com.hzvictory.zhenghe.domain.model.AppSettings
import com.hzvictory.zhenghe.domain.model.CategoryTotal
import com.hzvictory.zhenghe.domain.model.MonthlyInsight
import com.hzvictory.zhenghe.domain.model.MonthlyTotal
import com.hzvictory.zhenghe.domain.model.TransactionItem
import com.hzvictory.zhenghe.domain.model.TransactionType
import com.hzvictory.zhenghe.utils.DateUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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
    val empty: Boolean = true,
    val isAiMonthlyInsightEnabled: Boolean = true,
    val monthlyInsightState: AiResultState<MonthlyInsight> = AiResultState.Idle
)

sealed interface StatsEvent {
    data class Message(val value: String) : StatsEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModel(
    private val transactionRepository: TransactionRepository,
    private val budgetRepository: BudgetRepository,
    private val settingsRepository: SettingsRepository,
    private val monthlyInsightCacheRepository: MonthlyInsightCacheRepository,
    private val buildMonthlyInsightUseCase: BuildMonthlyInsightUseCase
) : ViewModel() {
    private val selectedMonth = MutableStateFlow(DateUtils.currentYearMonth())
    private val insightState = MutableStateFlow<AiResultState<MonthlyInsight>>(AiResultState.Idle)
    private val _events = MutableSharedFlow<StatsEvent>()
    val events = _events.asSharedFlow()

    private var currentPayload: MonthlyInsightPayload? = null
    private var insightLoadJob: Job? = null

    private val selectedMonthTransactions = selectedMonth.flatMapLatest { yearMonth ->
        transactionRepository.observeTransactions(
            startMillis = DateUtils.startOfMonth(yearMonth),
            endMillis = DateUtils.endOfMonth(yearMonth),
            keyword = "",
            categoryId = null
        )
    }

    private val selectedMonthBudgets = selectedMonth.flatMapLatest { yearMonth ->
        budgetRepository.observeMonthBudgets(yearMonth)
    }

    private val recentMonthlyTotals = transactionRepository.observeMonthlyTotals(
        startMillis = DateUtils.sixMonthsAgoStart(),
        limit = 6
    )

    private val baseState = combine(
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
        val dailyTrends = transactions.buildDailyTrends()
        BaseStats(
            settings = settings,
            month = month,
            availableMonths = availableMonths,
            transactions = transactions,
            monthIncome = monthIncome,
            monthExpense = monthExpense,
            categoryTotals = categoryTotals,
            dailyTrends = dailyTrends,
            monthlyTotals = monthlyTotals
        )
    }

    val uiState: StateFlow<StatsUiState> = combine(
        baseState,
        selectedMonthBudgets,
        insightState
    ) { base, budgets, insight ->
        currentPayload = MonthlyInsightPayloadBuilder.build(
            yearMonth = base.month,
            currency = base.settings.currencySymbol,
            incomeInCent = base.monthIncome,
            expenseInCent = base.monthExpense,
            balanceInCent = base.monthIncome - base.monthExpense,
            transactionCount = base.transactions.size,
            topExpenseCategory = base.categoryTotals.firstOrNull()?.categoryName,
            categoryTotals = base.categoryTotals,
            dailyTrends = base.dailyTrends,
            monthlyTotals = base.monthlyTotals,
            budgets = budgets
        )

        StatsUiState(
            currencySymbol = base.settings.currencySymbol,
            selectedMonth = base.month,
            availableMonths = base.availableMonths,
            monthIncome = base.monthIncome,
            monthExpense = base.monthExpense,
            balanceInCent = base.monthIncome - base.monthExpense,
            transactionCount = base.transactions.size,
            topExpenseCategory = base.categoryTotals.firstOrNull()?.categoryName ?: "暂无",
            categoryTotals = base.categoryTotals,
            dailyTrends = base.dailyTrends,
            monthlyTotals = base.monthlyTotals,
            pieChartEntries = base.categoryTotals.map { PieChartEntry(it.categoryName, it.totalInCent) }.take(5),
            barChartEntries = base.monthlyTotals.map { BarChartEntry(it.period, it.expenseInCent) },
            lineChartEntries = base.dailyTrends.map { LineChartEntry(it.label, it.expenseInCent + it.incomeInCent) },
            empty = base.transactions.isEmpty(),
            isAiMonthlyInsightEnabled = base.settings.aiMonthlyInsightEnabled,
            monthlyInsightState = insight
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsUiState())

    init {
        loadCachedInsight(selectedMonth.value)
    }

    fun selectMonth(yearMonth: String) {
        if (selectedMonth.value == yearMonth) return
        selectedMonth.value = yearMonth
        loadCachedInsight(yearMonth)
    }

    fun generateMonthlyInsight() {
        if (!uiState.value.isAiMonthlyInsightEnabled) {
            viewModelScope.launch {
                _events.emit(StatsEvent.Message("设置中已关闭 AI 月度洞察。"))
            }
            return
        }

        val payload = currentPayload ?: return
        val previousInsight = when (val currentState = insightState.value) {
            is AiResultState.Success -> currentState.value
            is AiResultState.Partial -> currentState.value
            else -> null
        }

        viewModelScope.launch {
            insightState.value = AiResultState.Loading
            runCatching {
                buildMonthlyInsightUseCase(payload)
            }.onSuccess { insight ->
                val cacheFailure = try {
                    monthlyInsightCacheRepository.save(insight)
                    null
                } catch (error: Throwable) {
                    error
                }
                if (cacheFailure == null) {
                    insightState.value = AiResultState.Success(insight)
                } else {
                    _events.emit(StatsEvent.Message("AI 洞察已生成，但缓存失败：${cacheFailure.message.orEmpty()}"))
                    insightState.value = AiResultState.Partial(insight, "本次结果未能写入本地缓存。")
                }
            }.onFailure { error ->
                val message = error.message ?: "生成 AI 月度洞察失败。"
                insightState.value = if (previousInsight != null) {
                    AiResultState.Partial(previousInsight, message)
                } else {
                    AiResultState.Error(message)
                }
            }
        }
    }

    private fun loadCachedInsight(yearMonth: String) {
        insightLoadJob?.cancel()
        insightState.value = AiResultState.Idle
        insightLoadJob = viewModelScope.launch {
            val cacheResult = runCatching {
                monthlyInsightCacheRepository.getLatest(yearMonth)
            }
            cacheResult.exceptionOrNull()?.let { error ->
                _events.emit(StatsEvent.Message("读取 AI 月度洞察缓存失败：${error.message.orEmpty()}"))
            }
            val cached = cacheResult.getOrNull()
            if (selectedMonth.value != yearMonth) {
                return@launch
            }
            insightState.value = if (cached == null) {
                AiResultState.Idle
            } else {
                AiResultState.Success(cached.toCachePreview())
            }
        }
    }

    companion object {
        fun factory(
            transactionRepository: TransactionRepository,
            budgetRepository: BudgetRepository,
            settingsRepository: SettingsRepository,
            monthlyInsightCacheRepository: MonthlyInsightCacheRepository,
            buildMonthlyInsightUseCase: BuildMonthlyInsightUseCase
        ): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return StatsViewModel(
                        transactionRepository = transactionRepository,
                        budgetRepository = budgetRepository,
                        settingsRepository = settingsRepository,
                        monthlyInsightCacheRepository = monthlyInsightCacheRepository,
                        buildMonthlyInsightUseCase = buildMonthlyInsightUseCase
                    ) as T
                }
            }
        }
    }
}

private fun MonthlyInsight.toCachePreview(): MonthlyInsight {
    return copy(
        highlights = emptyList(),
        risks = emptyList(),
        actions = emptyList()
    )
}

private data class BaseStats(
    val settings: AppSettings,
    val month: String,
    val availableMonths: List<String>,
    val transactions: List<TransactionItem>,
    val monthIncome: Long,
    val monthExpense: Long,
    val categoryTotals: List<CategoryTotal>,
    val dailyTrends: List<DailyTrendItem>,
    val monthlyTotals: List<MonthlyTotal>
)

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
