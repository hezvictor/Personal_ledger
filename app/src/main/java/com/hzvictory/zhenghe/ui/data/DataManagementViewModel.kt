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
    val currencySymbol: String = "$",
    val transactions: List<TransactionItem> = emptyList(),
    val categories: List<CategoryItem> = emptyList(),
    val keyword: String = "",
    val rangeDescription: String = "Showing all records",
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
            rangeDescription = buildRangeDescription(month, isTrashMode),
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

    private fun buildRangeDescription(month: String?, isTrashMode: Boolean): String {
        if (month != null) {
            return DateUtils.buildRangeDescription(DateRangeFilter.ALL, month)
        }
        return if (isTrashMode) {
            "Showing deleted records"
        } else {
            "Showing all records"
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
