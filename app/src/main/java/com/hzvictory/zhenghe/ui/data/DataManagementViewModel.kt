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
import com.hzvictory.zhenghe.ui.common.DateRangeFilter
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
    val sortMode: DataSortMode = DataSortMode.DATE_DESC,
    val selectionMode: Boolean = false,
    val selectedIds: Set<Long> = emptySet(),
    val selectionSummary: String = "",
    val trashMode: Boolean = false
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
    private val selectionMode = MutableStateFlow(false)
    private val selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    private val trashMode = MutableStateFlow(false)

    private val _events = MutableSharedFlow<DataManagementEvent>()
    val events = _events.asSharedFlow()

    private val queryWindow = combine(
        selectedMonth,
        keyword,
        selectedCategoryId,
        trashMode
    ) { month, query, categoryId, isTrashMode ->
        QuerySpec(
            startMillis = month?.let(DateUtils::startOfMonth),
            endMillis = month?.let(DateUtils::endOfMonth),
            keyword = query,
            categoryId = categoryId,
            deletedOnly = isTrashMode
        )
    }

    private val repositoryTransactions = queryWindow.flatMapLatest { spec ->
        transactionRepository.observeTransactions(
            startMillis = spec.startMillis,
            endMillis = spec.endMillis,
            keyword = spec.keyword,
            categoryId = spec.categoryId,
            deletedOnly = spec.deletedOnly
        )
    }

    private val availableMonths = trashMode.flatMapLatest { deletedOnly ->
        transactionRepository.observeAvailableMonths(deletedOnly)
    }

    val uiState: StateFlow<DataManagementUiState> = combine(
        repositoryTransactions,
        categoryRepository.observeActiveCategories(),
        availableMonths,
        settingsRepository.observeSettings(),
        keyword,
        selectedMonth,
        selectedCategoryId,
        typeFilter,
        minAmountInput,
        maxAmountInput,
        sortMode,
        selectionMode,
        selectedIds,
        trashMode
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
        val isSelectionMode = flows[11] as Boolean
        val currentSelectedIds = flows[12] as Set<Long>
        val isTrashMode = flows[13] as Boolean

        val visibleTransactions = transactions
            .filterByType(type)
            .filterByAmount(minInput, maxInput)
            .sortByMode(currentSort)
        val visibleIds = visibleTransactions.map { it.id }.toSet()
        val sanitizedSelectedIds = currentSelectedIds.intersect(visibleIds)

        DataManagementUiState(
            currencySymbol = settings.currencySymbol,
            transactions = visibleTransactions,
            categories = categories,
            keyword = currentKeyword,
            rangeDescription = buildRangeDescription(
                month = month,
                categoryId = categoryId,
                categories = categories,
                typeFilter = type,
                keyword = currentKeyword,
                minInput = minInput,
                maxInput = maxInput,
                sortMode = currentSort
            ),
            availableMonths = availableMonths,
            selectedMonth = month,
            selectedCategoryId = categoryId,
            typeFilter = type,
            minAmountInput = minInput,
            maxAmountInput = maxInput,
            sortMode = currentSort,
            selectionMode = isSelectionMode,
            selectedIds = sanitizedSelectedIds,
            selectionSummary = if (sanitizedSelectedIds.isEmpty()) {
                ""
            } else {
                "Selected ${sanitizedSelectedIds.size} record(s)"
            },
            trashMode = isTrashMode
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

    fun setSelectionMode(enabled: Boolean) {
        selectionMode.value = enabled
        if (!enabled) {
            selectedIds.value = emptySet()
        }
    }

    fun clearAllFilters() {
        keyword.value = ""
        selectedMonth.value = null
        selectedCategoryId.value = null
        typeFilter.value = TransactionTypeFilter.ALL
        minAmountInput.value = ""
        maxAmountInput.value = ""
        sortMode.value = DataSortMode.DATE_DESC
    }

    fun toggleTrashMode() {
        trashMode.value = !trashMode.value
        clearSelectionState()
    }

    fun toggleSelectionMode() {
        val next = !selectionMode.value
        selectionMode.value = next
        if (!next) {
            selectedIds.value = emptySet()
        }
    }

    fun toggleSelection(id: Long) {
        val current = selectedIds.value.toMutableSet()
        if (!current.add(id)) {
            current.remove(id)
        }
        selectedIds.value = current
    }

    fun selectAllVisible() {
        selectedIds.value = uiState.value.transactions.map { it.id }.toSet()
    }

    fun clearSelection() {
        selectedIds.value = emptySet()
    }

    fun restoreTransaction(id: Long) {
        viewModelScope.launch {
            transactionRepository.restore(listOf(id))
            _events.emit(DataManagementEvent.Message("Record restored"))
        }
    }

    fun deleteTransaction(id: Long) {
        viewModelScope.launch {
            if (trashMode.value) {
                transactionRepository.hardDelete(listOf(id))
                _events.emit(DataManagementEvent.Message("Record permanently deleted"))
            } else {
                transactionRepository.delete(id)
                _events.emit(DataManagementEvent.Message("Record moved to recycle bin"))
            }
        }
    }

    fun deleteSelected() {
        viewModelScope.launch {
            val ids = currentSelectionIds()
            if (ids.isEmpty()) {
                _events.emit(DataManagementEvent.Message("Select at least one record"))
                return@launch
            }
            if (trashMode.value) {
                transactionRepository.hardDelete(ids)
                _events.emit(DataManagementEvent.Message("Selected records permanently deleted"))
            } else {
                transactionRepository.delete(ids)
                _events.emit(DataManagementEvent.Message("Selected records moved to recycle bin"))
            }
            clearSelectionState()
        }
    }

    fun restoreSelected() {
        viewModelScope.launch {
            val ids = currentSelectionIds()
            if (ids.isEmpty()) {
                _events.emit(DataManagementEvent.Message("Select at least one record"))
                return@launch
            }
            transactionRepository.restore(ids)
            clearSelectionState()
            _events.emit(DataManagementEvent.Message("Selected records restored"))
        }
    }

    fun updateSelectedCategory(categoryId: Long) {
        viewModelScope.launch {
            val ids = currentSelectionIds()
            if (ids.isEmpty()) {
                _events.emit(DataManagementEvent.Message("Select at least one record"))
                return@launch
            }
            transactionRepository.updateCategory(ids, categoryId)
            clearSelectionState()
            _events.emit(DataManagementEvent.Message("Selected category updated"))
        }
    }

    fun updateSelectedDate(dateMillis: Long) {
        viewModelScope.launch {
            val ids = currentSelectionIds()
            if (ids.isEmpty()) {
                _events.emit(DataManagementEvent.Message("Select at least one record"))
                return@launch
            }
            transactionRepository.updateDate(ids, dateMillis)
            clearSelectionState()
            _events.emit(DataManagementEvent.Message("Selected date updated"))
        }
    }

    private fun currentSelectionIds(): List<Long> {
        val selected = uiState.value.selectedIds
        return uiState.value.transactions
            .map { it.id }
            .filter { it in selected }
    }

    private fun clearSelectionState() {
        selectedIds.value = emptySet()
        selectionMode.value = false
    }

    private fun buildRangeDescription(
        month: String?,
        categoryId: Long?,
        categories: List<CategoryItem>,
        typeFilter: TransactionTypeFilter,
        keyword: String,
        minInput: String,
        maxInput: String,
        sortMode: DataSortMode
    ): String {
        val parts = mutableListOf<String>()
        if (month != null) {
            parts += "月份 ${DateUtils.formatYearMonthLabel(month)}"
        }
        categories.firstOrNull { it.id == categoryId }?.let { parts += "分类 ${it.name}" }
        when (typeFilter) {
            TransactionTypeFilter.EXPENSE -> parts += "类型 支出"
            TransactionTypeFilter.INCOME -> parts += "类型 收入"
            TransactionTypeFilter.ALL -> Unit
        }
        if (keyword.isNotBlank()) {
            parts += "备注含“$keyword”"
        }
        if (minInput.isNotBlank() || maxInput.isNotBlank()) {
            val minLabel = minInput.ifBlank { "不限" }
            val maxLabel = maxInput.ifBlank { "不限" }
            parts += "金额 $minLabel - $maxLabel"
        }
        if (sortMode != DataSortMode.DATE_DESC) {
            parts += "排序 ${sortMode.label()}"
        }
        return if (parts.isEmpty()) {
            DateUtils.buildRangeDescription(DateRangeFilter.ALL)
        } else {
            parts.joinToString(" · ")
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
        val categoryId: Long?,
        val deletedOnly: Boolean
    )
}

private fun DataSortMode.label(): String {
    return when (this) {
        DataSortMode.DATE_DESC -> "按日期从新到旧"
        DataSortMode.DATE_ASC -> "按日期从旧到新"
        DataSortMode.AMOUNT_DESC -> "按金额从高到低"
        DataSortMode.AMOUNT_ASC -> "按金额从低到高"
    }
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
