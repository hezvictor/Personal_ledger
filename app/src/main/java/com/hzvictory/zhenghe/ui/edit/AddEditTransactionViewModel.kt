package com.hzvictory.zhenghe.ui.edit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.hzvictory.zhenghe.app.BudgetAlertService
import com.hzvictory.zhenghe.data.repository.CategoryRepository
import com.hzvictory.zhenghe.data.repository.FeedbackRepository
import com.hzvictory.zhenghe.data.repository.SettingsRepository
import com.hzvictory.zhenghe.data.repository.TransactionRepository
import com.hzvictory.zhenghe.domain.model.BudgetAlert
import com.hzvictory.zhenghe.domain.model.CategoryItem
import com.hzvictory.zhenghe.domain.model.CategoryType
import com.hzvictory.zhenghe.domain.model.TransactionItem
import com.hzvictory.zhenghe.domain.model.TransactionType
import com.hzvictory.zhenghe.utils.CategoryRecommender
import com.hzvictory.zhenghe.utils.CurrencyUtils
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class AddEditTransactionUiState(
    val transactionId: Long = 0L,
    val pageTitle: String = "添加记录",
    val type: TransactionType = TransactionType.EXPENSE,
    val categories: List<CategoryItem> = emptyList(),
    val selectedCategoryId: Long? = null,
    val dateMillis: Long = System.currentTimeMillis(),
    val amountInput: String = "",
    val note: String = "",
    val recommendationMessage: String? = null,
    val canDelete: Boolean = false
)

sealed interface AddEditTransactionEvent {
    data class Saved(val alerts: List<BudgetAlert> = emptyList()) : AddEditTransactionEvent
    data object Deleted : AddEditTransactionEvent
    data class Message(val value: String) : AddEditTransactionEvent
}

class AddEditTransactionViewModel(
    private val transactionId: Long,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val feedbackRepository: FeedbackRepository,
    private val settingsRepository: SettingsRepository,
    private val budgetAlertService: BudgetAlertService,
    private val recommender: CategoryRecommender
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        AddEditTransactionUiState(
            transactionId = transactionId,
            canDelete = transactionId != 0L
        )
    )
    val uiState = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<AddEditTransactionEvent>()
    val events = _events.asSharedFlow()

    private var predictedCategoryId: Long? = null
    private var hasTriggeredInitialRecommendation = transactionId != 0L

    init {
        viewModelScope.launch {
            if (transactionId != 0L) {
                val existing = transactionRepository.getById(transactionId)
                if (existing != null) {
                    _uiState.value = _uiState.value.copy(
                        transactionId = existing.id,
                        pageTitle = "编辑记录",
                        type = existing.type,
                        selectedCategoryId = existing.categoryId,
                        dateMillis = existing.dateMillis,
                        amountInput = formatAmountInput(existing.amountInCent),
                        note = existing.note,
                        canDelete = true
                    )
                }
            }
            refreshCategories()
        }
    }

    fun changeType(type: TransactionType) {
        if (_uiState.value.type == type) return
        _uiState.value = _uiState.value.copy(
            type = type,
            selectedCategoryId = null,
            recommendationMessage = null
        )
        predictedCategoryId = null
        viewModelScope.launch { refreshCategories() }
    }

    fun updateAmountInput(raw: String) {
        _uiState.value = _uiState.value.copy(amountInput = raw)
    }

    fun selectDate(timeMillis: Long) {
        _uiState.value = _uiState.value.copy(dateMillis = timeMillis)
    }

    fun selectCategory(categoryId: Long) {
        _uiState.value = _uiState.value.copy(
            selectedCategoryId = categoryId,
            recommendationMessage = null
        )
    }

    fun updateNote(note: String) {
        val shouldRecommend = transactionId == 0L &&
            !hasTriggeredInitialRecommendation &&
            _uiState.value.note.isBlank() &&
            note.isNotBlank()

        _uiState.value = _uiState.value.copy(note = note)
        if (shouldRecommend) {
            hasTriggeredInitialRecommendation = true
            viewModelScope.launch { applyInitialRecommendation(note) }
        }
    }

    fun save() {
        viewModelScope.launch {
            val amountInCent = CurrencyUtils.parseToCent(_uiState.value.amountInput)
            if (amountInCent == null || amountInCent <= 0L) {
                _events.emit(AddEditTransactionEvent.Message("金额必须大于 0"))
                return@launch
            }

            val selectedCategoryId = _uiState.value.selectedCategoryId ?: _uiState.value.categories.firstOrNull()?.id
            if (selectedCategoryId == null) {
                _events.emit(AddEditTransactionEvent.Message("请先选择类别"))
                return@launch
            }

            val item = TransactionItem(
                id = _uiState.value.transactionId,
                type = _uiState.value.type,
                amountInCent = amountInCent,
                categoryId = selectedCategoryId,
                categoryName = selectedCategoryName(selectedCategoryId),
                dateMillis = _uiState.value.dateMillis,
                note = _uiState.value.note.trim()
            )

            val alerts = if (item.type == TransactionType.EXPENSE) {
                val settings = settingsRepository.observeSettings().first()
                budgetAlertService.evaluateExpense(
                    amountInCent = item.amountInCent,
                    categoryId = item.categoryId,
                    categoryName = item.categoryName,
                    dateMillis = item.dateMillis,
                    sensitivity = settings.sensitivity
                )
            } else {
                emptyList()
            }

            persist(item, alerts)
        }
    }

    fun delete() {
        if (_uiState.value.transactionId == 0L) return
        viewModelScope.launch {
            transactionRepository.delete(_uiState.value.transactionId)
            _events.emit(AddEditTransactionEvent.Deleted)
        }
    }

    private suspend fun persist(item: TransactionItem, alerts: List<BudgetAlert>) {
        transactionRepository.insertOrUpdate(item)
        feedbackRepository.recordFeedback(
            normalizedNote = recommender.normalize(_uiState.value.note),
            predictedCategoryId = predictedCategoryId,
            selectedCategoryId = item.categoryId
        )
        _events.emit(AddEditTransactionEvent.Saved(alerts))
    }

    private fun selectedCategoryName(selectedCategoryId: Long): String {
        return _uiState.value.categories.firstOrNull { it.id == selectedCategoryId }?.name ?: "未分类"
    }

    private suspend fun refreshCategories() {
        val type = if (_uiState.value.type == TransactionType.EXPENSE) CategoryType.EXPENSE else CategoryType.INCOME
        val categories = categoryRepository.getByType(type)
        val selected = _uiState.value.selectedCategoryId?.takeIf { currentId ->
            categories.any { it.id == currentId }
        } ?: categories.firstOrNull()?.id

        _uiState.value = _uiState.value.copy(
            categories = categories,
            selectedCategoryId = selected
        )
    }

    private suspend fun applyInitialRecommendation(note: String) {
        val type = if (_uiState.value.type == TransactionType.EXPENSE) CategoryType.EXPENSE else CategoryType.INCOME
        val recommendation = recommender.recommend(note, type).firstOrNull()
        if (recommendation == null) {
            predictedCategoryId = null
            _uiState.value = _uiState.value.copy(recommendationMessage = "未找到合适推荐，请手动选择类别")
            return
        }

        predictedCategoryId = recommendation.categoryId
        _uiState.value = _uiState.value.copy(
            selectedCategoryId = recommendation.categoryId,
            recommendationMessage = "已根据备注推荐类别：${recommendation.categoryName}，你仍可手动修改"
        )
    }

    private fun formatAmountInput(amountInCent: Long): String {
        return if (amountInCent == 0L) "" else (amountInCent / 100.0).toString()
    }

    companion object {
        fun factory(
            transactionId: Long,
            transactionRepository: TransactionRepository,
            categoryRepository: CategoryRepository,
            feedbackRepository: FeedbackRepository,
            settingsRepository: SettingsRepository,
            budgetAlertService: BudgetAlertService,
            recommender: CategoryRecommender
        ): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AddEditTransactionViewModel(
                        transactionId = transactionId,
                        transactionRepository = transactionRepository,
                        categoryRepository = categoryRepository,
                        feedbackRepository = feedbackRepository,
                        settingsRepository = settingsRepository,
                        budgetAlertService = budgetAlertService,
                        recommender = recommender
                    ) as T
                }
            }
        }
    }
}
