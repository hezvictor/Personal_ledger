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
import com.hzvictory.zhenghe.domain.model.CategorySuggestion
import com.hzvictory.zhenghe.domain.model.CategoryType
import com.hzvictory.zhenghe.domain.model.TransactionItem
import com.hzvictory.zhenghe.domain.model.TransactionType
import com.hzvictory.zhenghe.utils.CategoryRecommender
import com.hzvictory.zhenghe.utils.CurrencyUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
    val recommendationCandidates: List<CategorySuggestion> = emptyList(),
    val isRecommendationEnabled: Boolean = true,
    val amountError: String? = null,
    val categoryError: String? = null,
    val canDelete: Boolean = false
)

sealed interface AddEditTransactionEvent {
    data class Saved(val alerts: List<BudgetAlert> = emptyList()) : AddEditTransactionEvent
    data object Deleted : AddEditTransactionEvent
    data class ConfirmSave(val alerts: List<BudgetAlert>) : AddEditTransactionEvent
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
    private var recommendationJob: Job? = null
    private var pendingSave: PendingSave? = null

    init {
        observeSettings()
        loadInitialState()
    }

    fun changeType(type: TransactionType) {
        if (_uiState.value.type == type) return
        pendingSave = null
        predictedCategoryId = null
        recommendationJob?.cancel()
        _uiState.value = _uiState.value.copy(
            type = type,
            selectedCategoryId = null,
            recommendationMessage = null,
            recommendationCandidates = emptyList(),
            categoryError = null
        )
        viewModelScope.launch {
            refreshCategories()
            scheduleRecommendation(_uiState.value.note)
        }
    }

    fun updateAmountInput(raw: String) {
        pendingSave = null
        _uiState.value = _uiState.value.copy(amountInput = raw, amountError = null)
    }

    fun selectDate(timeMillis: Long) {
        pendingSave = null
        _uiState.value = _uiState.value.copy(dateMillis = timeMillis)
    }

    fun selectCategory(categoryId: Long) {
        pendingSave = null
        val categoryName = _uiState.value.categories.firstOrNull { it.id == categoryId }?.name
        val selectedFromCandidates = _uiState.value.recommendationCandidates.any { it.categoryId == categoryId }
        _uiState.value = _uiState.value.copy(
            selectedCategoryId = categoryId,
            categoryError = null,
            recommendationMessage = if (selectedFromCandidates && categoryName != null) {
                "已选择推荐类别：$categoryName"
            } else {
                _uiState.value.recommendationMessage
            }
        )
    }

    fun updateNote(note: String) {
        pendingSave = null
        _uiState.value = _uiState.value.copy(note = note)
        scheduleRecommendation(note)
    }

    fun save() {
        viewModelScope.launch {
            val amountInCent = CurrencyUtils.parseToCent(_uiState.value.amountInput)
            if (amountInCent == null || amountInCent <= 0L) {
                _uiState.value = _uiState.value.copy(amountError = "金额必须大于 0")
                return@launch
            }

            val selectedCategoryId = _uiState.value.selectedCategoryId ?: _uiState.value.categories.firstOrNull()?.id
            if (selectedCategoryId == null) {
                _uiState.value = _uiState.value.copy(categoryError = "请先选择类别")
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

            if (alerts.isNotEmpty()) {
                pendingSave = PendingSave(item, alerts)
                _events.emit(AddEditTransactionEvent.ConfirmSave(alerts))
            } else {
                persist(item, alerts)
            }
        }
    }

    fun confirmSaveAfterAlerts() {
        val pending = pendingSave ?: return
        viewModelScope.launch {
            persist(pending.item, pending.alerts)
            pendingSave = null
        }
    }

    fun delete() {
        if (_uiState.value.transactionId == 0L) return
        viewModelScope.launch {
            transactionRepository.delete(_uiState.value.transactionId)
            _events.emit(AddEditTransactionEvent.Deleted)
        }
    }

    private fun observeSettings() {
        viewModelScope.launch {
            settingsRepository.observeSettings().collect { settings ->
                val wasEnabled = _uiState.value.isRecommendationEnabled
                _uiState.value = _uiState.value.copy(isRecommendationEnabled = settings.aiRecommendationEnabled)
                when {
                    !settings.aiRecommendationEnabled -> {
                        recommendationJob?.cancel()
                        predictedCategoryId = null
                        _uiState.value = _uiState.value.copy(
                            recommendationMessage = if (_uiState.value.note.isBlank()) null else "本地智能分类推荐已关闭",
                            recommendationCandidates = emptyList()
                        )
                    }

                    !wasEnabled && settings.aiRecommendationEnabled && _uiState.value.note.isNotBlank() -> {
                        scheduleRecommendation(_uiState.value.note)
                    }
                }
            }
        }
    }

    private fun loadInitialState() {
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
            if (transactionId == 0L && _uiState.value.note.isNotBlank()) {
                scheduleRecommendation(_uiState.value.note)
            }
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

    private fun scheduleRecommendation(note: String) {
        recommendationJob?.cancel()
        if (transactionId != 0L) return
        if (!_uiState.value.isRecommendationEnabled) {
            predictedCategoryId = null
            _uiState.value = _uiState.value.copy(
                recommendationMessage = if (note.isBlank()) null else "本地智能分类推荐已关闭",
                recommendationCandidates = emptyList()
            )
            return
        }
        if (note.isBlank()) {
            predictedCategoryId = null
            _uiState.value = _uiState.value.copy(
                recommendationMessage = null,
                recommendationCandidates = emptyList()
            )
            return
        }
        recommendationJob = viewModelScope.launch {
            delay(250)
            applyRecommendation(note)
        }
    }

    private suspend fun applyRecommendation(note: String) {
        val type = if (_uiState.value.type == TransactionType.EXPENSE) CategoryType.EXPENSE else CategoryType.INCOME
        val recommendations = recommender.recommend(note, type)
        if (recommendations.isEmpty()) {
            predictedCategoryId = null
            _uiState.value = _uiState.value.copy(
                recommendationMessage = "未找到合适推荐，请手动选择类别",
                recommendationCandidates = emptyList()
            )
            return
        }

        predictedCategoryId = recommendations.first().categoryId
        _uiState.value = _uiState.value.copy(
            recommendationMessage = "根据备注为你推荐以下类别，可点按回填：",
            recommendationCandidates = recommendations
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

    private data class PendingSave(
        val item: TransactionItem,
        val alerts: List<BudgetAlert>
    )
}
