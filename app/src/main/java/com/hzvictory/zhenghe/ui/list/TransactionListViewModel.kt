package com.hzvictory.zhenghe.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.hzvictory.zhenghe.data.repository.SettingsRepository
import com.hzvictory.zhenghe.data.repository.TransactionRepository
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

data class TransactionListUiState(
    val transactions: List<TransactionItem> = emptyList(),
    val rangeFilter: DateRangeFilter = DateRangeFilter.MONTH,
    val keyword: String = "",
    val currencySymbol: String = "¥",
    val rangeDescription: String = DateUtils.buildRangeDescription(DateRangeFilter.MONTH),
    val availableMonths: List<String> = emptyList(),
    val selectedMonth: String? = null,
    val showMonthFilter: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionListViewModel(
    private val transactionRepository: TransactionRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {
    private val rangeFilter = MutableStateFlow(DateRangeFilter.MONTH)
    private val keyword = MutableStateFlow("")
    private val selectedMonth = MutableStateFlow<String?>(null)

    private val queryWindow = combine(rangeFilter, selectedMonth) { range, month ->
        if (range == DateRangeFilter.ALL && !month.isNullOrBlank()) {
            DateUtils.startOfMonth(month) to DateUtils.endOfMonth(month)
        } else {
            range.startMillis() to range.endMillis()
        }
    }

    private val transactionsFlow = combine(queryWindow, keyword) { window, query -> window to query }
        .flatMapLatest { (window, query) ->
            transactionRepository.observeTransactions(window.first, window.second, query, null)
        }

    private val filterMeta = combine(
        rangeFilter,
        keyword,
        transactionRepository.observeAvailableMonths(),
        selectedMonth
    ) { range, query, months, month ->
        FilterMeta(
            range = range,
            keyword = query,
            availableMonths = months,
            selectedMonth = month
        )
    }

    val uiState: StateFlow<TransactionListUiState> = combine(
        transactionsFlow,
        settingsRepository.observeSettings(),
        filterMeta
    ) { list, settings, meta ->
        TransactionListUiState(
            transactions = list,
            rangeFilter = meta.range,
            keyword = meta.keyword,
            currencySymbol = settings.currencySymbol,
            rangeDescription = DateUtils.buildRangeDescription(meta.range, meta.selectedMonth),
            availableMonths = meta.availableMonths,
            selectedMonth = meta.selectedMonth,
            showMonthFilter = meta.range == DateRangeFilter.ALL
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TransactionListUiState())

    fun setRange(filter: DateRangeFilter) {
        rangeFilter.value = filter
        if (filter != DateRangeFilter.ALL) {
            selectedMonth.value = null
        }
    }

    fun updateKeyword(value: String) {
        keyword.value = value.trim()
    }

    fun updateMonthFilter(yearMonth: String?) {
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
                    return TransactionListViewModel(transactionRepository, settingsRepository) as T
                }
            }
        }
    }

    private data class FilterMeta(
        val range: DateRangeFilter,
        val keyword: String,
        val availableMonths: List<String>,
        val selectedMonth: String?
    )
}
