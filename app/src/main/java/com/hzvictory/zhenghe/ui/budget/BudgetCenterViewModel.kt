package com.hzvictory.zhenghe.ui.budget

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.hzvictory.zhenghe.data.repository.BudgetRepository
import com.hzvictory.zhenghe.data.repository.CategoryRepository
import com.hzvictory.zhenghe.data.repository.SettingsRepository
import com.hzvictory.zhenghe.domain.model.BudgetItem
import com.hzvictory.zhenghe.domain.model.CategoryType
import com.hzvictory.zhenghe.utils.DateUtils
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BudgetCenterUiState(
    val currencySymbol: String = "¥",
    val totalBudgetInCent: Long = 0L,
    val categoryBudgets: List<BudgetItem> = emptyList()
)

class BudgetCenterViewModel(
    private val budgetRepository: BudgetRepository,
    private val categoryRepository: CategoryRepository,
    settingsRepository: SettingsRepository
) : ViewModel() {
    private val currentMonth = DateUtils.currentYearMonth()
    private val _events = MutableSharedFlow<String>()
    val events = _events.asSharedFlow()

    val uiState: StateFlow<BudgetCenterUiState> = combine(
        settingsRepository.observeSettings(),
        budgetRepository.observeMonthBudgets(currentMonth),
        categoryRepository.observeActiveCategories()
    ) { settings, budgets, categories ->
        val expenseCategories = categories.filter { it.type == CategoryType.EXPENSE }
        val totalBudget = budgets.firstOrNull { it.categoryId == null }?.amountInCent ?: 0L
        val categoryBudgetMap = budgets.filter { it.categoryId != null }.associateBy { it.categoryId }
        BudgetCenterUiState(
            currencySymbol = settings.currencySymbol,
            totalBudgetInCent = totalBudget,
            categoryBudgets = expenseCategories.map { category ->
                BudgetItem(
                    categoryId = category.id,
                    categoryName = category.name,
                    amountInCent = categoryBudgetMap[category.id]?.amountInCent ?: 0L
                )
            }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BudgetCenterUiState())

    fun saveTotalBudget(amountInCent: Long?) {
        viewModelScope.launch {
            if (amountInCent == null || amountInCent <= 0L) {
                _events.emit("请输入有效的总预算金额")
                return@launch
            }
            budgetRepository.saveBudget(currentMonth, null, amountInCent)
            _events.emit("总预算已保存")
        }
    }

    fun saveCategoryBudget(categoryId: Long, categoryName: String, amountInCent: Long?) {
        viewModelScope.launch {
            if (amountInCent == null || amountInCent <= 0L) {
                _events.emit("请输入有效的分类预算金额")
                return@launch
            }
            budgetRepository.saveBudget(currentMonth, categoryId, amountInCent)
            _events.emit("${categoryName}预算已保存")
        }
    }

    companion object {
        fun factory(
            budgetRepository: BudgetRepository,
            categoryRepository: CategoryRepository,
            settingsRepository: SettingsRepository
        ): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return BudgetCenterViewModel(budgetRepository, categoryRepository, settingsRepository) as T
                }
            }
        }
    }
}
