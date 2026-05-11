package com.hzvictory.zhenghe.ui.data

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.hzvictory.zhenghe.data.repository.CategoryRepository
import com.hzvictory.zhenghe.data.repository.SettingsRepository
import com.hzvictory.zhenghe.data.repository.TransactionRepository
import com.hzvictory.zhenghe.domain.model.AppSettings
import com.hzvictory.zhenghe.domain.model.CategoryItem
import com.hzvictory.zhenghe.domain.model.TransactionItem
import com.hzvictory.zhenghe.domain.model.TransactionType
import com.hzvictory.zhenghe.utils.CurrencyUtils
import com.hzvictory.zhenghe.utils.DateUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class TransactionTypeFilter {
    ALL,
    EXPENSE,
    INCOME
}

enum class DataSortMode {
    DATE_DESC,
    DATE_ASC,
    AMOUNT_DESC,
    AMOUNT_ASC
}

data class DataManagementUiState(
    val currencySymbol: String = "¥",
    val transactions: List<TransactionItem> = emptyList(),
    val categories: List<CategoryItem> = emptyList(),
    val keyword: String = "",
    val rangeDescription: String = "显示全部数据",
    val availableMonths: List<String> = emptyList(),
    val selectedMonth: String? = null,
    val selectedCategoryId: Long? = null,
    val typeFilter: TransactionTypeFilter = TransactionTypeFilter.ALL,
    val minAmountInput: String = "",
    val maxAmountInput: String = "",
    val sortMode: DataSortMode = DataSortMode.DATE_DESC
)

sealed interface DataManagementEvent {
    data class Message(val value: String) : DataManagementEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class DataManagementViewModel(
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {
    private val keyword = MutableStateFlow("")
    private val selectedMonth = MutableStateFlow<String?>(null)
    private val selectedCategoryId = MutableStateFlow<Long?>(null)
    private val typeFilter = MutableStateFlow(TransactionTypeFilter.ALL)
    private val minAmountInput = MutableStateFlow("")
    private val maxAmountInput = MutableStateFlow("")
    private val sortMode = MutableStateFlow(DataSortMode.DATE_DESC)

    private val _events = MutableSharedFlow<DataManagementEvent>()
    val events = _events.asSharedFlow()

    private val queryWindow = selectedMonth
        .flatMapLatest { month ->
            val start = month?.let(DateUtils::startOfMonth)
            val end = month?.let(DateUtils::endOfMonth)
            combine(keyword, selectedCategoryId) { query, categoryId ->
                QuerySpec(
                    startMillis = start,
                    endMillis = end,
                    keyword = query,
                    categoryId = categoryId
                )
            }
        }

    private val repositoryTransactions = queryWindow.flatMapLatest { spec ->
        transactionRepository.observeTransactions(
            startMillis = spec.startMillis,
            endMillis = spec.endMillis,
            keyword = spec.keyword,
            categoryId = spec.categoryId
        )
    }

    val uiState: StateFlow<DataManagementUiState> = combine(
        repositoryTransactions,
        categoryRepository.observeActiveCategories(),
        transactionRepository.observeAvailableMonths(),
        settingsRepository.observeSettings(),
        keyword,
        selectedMonth,
        selectedCategoryId,
        typeFilter,
        minAmountInput,
        maxAmountInput,
        sortMode
    ) { flows ->
        val transactions = flows[0] as List<TransactionItem>
        val categories = flows[1] as List<CategoryItem>
        val availableMonths = flows[2] as List<String>
        val settings = flows[3] as AppSettings
        val currentKeyword = flows[4] as String
        val month = flows[5] as String?
        val categoryId = flows[6] as Long?
        val type = flows[7] as TransactionTypeFilter
        val minInput = flows[8] as String
        val maxInput = flows[9] as String
        val currentSort = flows[10] as DataSortMode

        DataManagementUiState(
            currencySymbol = settings.currencySymbol,
            transactions = transactions
                .filterByType(type)
                .filterByAmount(minInput, maxInput)
                .sortByMode(currentSort),
            categories = categories,
            keyword = currentKeyword,
            rangeDescription = month?.let { DateUtils.buildRangeDescription(com.hzvictory.zhenghe.ui.common.DateRangeFilter.ALL, it) }
                ?: "显示全部数据",
            availableMonths = availableMonths,
            selectedMonth = month,
            selectedCategoryId = categoryId,
            typeFilter = type,
            minAmountInput = minInput,
            maxAmountInput = maxInput,
            sortMode = currentSort
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DataManagementUiState())

    fun updateKeyword(value: String) {
        keyword.value = value.trim()
    }

    fun updateMonthFilter(yearMonth: String?) {
        selectedMonth.value = yearMonth
    }

    fun updateCategoryFilter(categoryId: Long?) {
        selectedCategoryId.value = categoryId
    }

    fun updateTypeFilter(filter: TransactionTypeFilter) {
        typeFilter.value = filter
    }

    fun updateMinAmount(value: String) {
        minAmountInput.value = value.trim()
    }

    fun updateMaxAmount(value: String) {
        maxAmountInput.value = value.trim()
    }

    fun updateSortMode(mode: DataSortMode) {
        sortMode.value = mode
    }

    fun deleteTransaction(id: Long) {
        viewModelScope.launch {
            transactionRepository.delete(id)
            _events.emit(DataManagementEvent.Message("记录已删除"))
        }
    }

    companion object {
        fun factory(
            transactionRepository: TransactionRepository,
            categoryRepository: CategoryRepository,
            settingsRepository: SettingsRepository
        ): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return DataManagementViewModel(
                        transactionRepository = transactionRepository,
                        categoryRepository = categoryRepository,
                        settingsRepository = settingsRepository
                    ) as T
                }
            }
        }
    }

    private data class QuerySpec(
        val startMillis: Long?,
        val endMillis: Long?,
        val keyword: String,
        val categoryId: Long?
    )
}

private fun List<TransactionItem>.filterByType(typeFilter: TransactionTypeFilter): List<TransactionItem> {
    return when (typeFilter) {
        TransactionTypeFilter.ALL -> this
        TransactionTypeFilter.EXPENSE -> filter { it.type == TransactionType.EXPENSE }
        TransactionTypeFilter.INCOME -> filter { it.type == TransactionType.INCOME }
    }
}

private fun List<TransactionItem>.filterByAmount(minInput: String, maxInput: String): List<TransactionItem> {
    val minAmount = CurrencyUtils.parseToCent(minInput)
    val maxAmount = CurrencyUtils.parseToCent(maxInput)
    return filter { item ->
        val meetsMin = minAmount == null || item.amountInCent >= minAmount
        val meetsMax = maxAmount == null || item.amountInCent <= maxAmount
        meetsMin && meetsMax
    }
}

private fun List<TransactionItem>.sortByMode(sortMode: DataSortMode): List<TransactionItem> {
    return when (sortMode) {
        DataSortMode.DATE_DESC -> sortedWith(compareByDescending<TransactionItem> { it.dateMillis }.thenByDescending { it.id })
        DataSortMode.DATE_ASC -> sortedWith(compareBy<TransactionItem> { it.dateMillis }.thenBy { it.id })
        DataSortMode.AMOUNT_DESC -> sortedWith(compareByDescending<TransactionItem> { it.amountInCent }.thenByDescending { it.dateMillis })
        DataSortMode.AMOUNT_ASC -> sortedWith(compareBy<TransactionItem> { it.amountInCent }.thenByDescending { it.dateMillis })
    }
}
