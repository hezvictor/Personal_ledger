package com.hzvictory.zhenghe.ui.edit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.hzvictory.zhenghe.ai.model.LedgerDraft
import com.hzvictory.zhenghe.ai.model.LedgerParseResult
import com.hzvictory.zhenghe.ai.model.LedgerParseStatus
import com.hzvictory.zhenghe.ai.usecase.ParseLedgerAudioUseCase
import com.hzvictory.zhenghe.ai.usecase.ParseLedgerTextUseCase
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
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

enum class AddEditAiStatus {
    IDLE,
    RECORDING,
    TRANSCRIBING,
    PARSING,
    DRAFT_READY,
    ERROR
}

data class AddEditTransactionUiState(
    val transactionId: Long = 0L,
    val pageTitle: String = "添加记录",
    val type: TransactionType = TransactionType.EXPENSE,
    val categories: List<CategoryItem> = emptyList(),
    val selectedCategoryId: Long? = null,
    val dateMillis: Long = System.currentTimeMillis(),
    val amountInput: String = "",
    val note: String = "",
    val merchantName: String = "",
    val paymentMethod: String = "",
    val sourceText: String = "",
    val aiGenerated: Boolean = false,
    val recommendationMessage: String? = null,
    val recommendationCandidates: List<CategorySuggestion> = emptyList(),
    val isRecommendationEnabled: Boolean = true,
    val isAiLedgerEnabled: Boolean = true,
    val amountError: String? = null,
    val categoryError: String? = null,
    val canDelete: Boolean = false,
    val aiStatus: AddEditAiStatus = AddEditAiStatus.IDLE,
    val aiStatusMessage: String? = null,
    val aiDraft: LedgerDraft? = null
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
    private val recommender: CategoryRecommender,
    private val parseLedgerTextUseCase: ParseLedgerTextUseCase,
    private val parseLedgerAudioUseCase: ParseLedgerAudioUseCase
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
            refreshCategories(autoSelectFirst = true)
            scheduleRecommendation(_uiState.value.note)
        }
    }

    fun updateAmountInput(raw: String) {
        pendingSave = null
        _uiState.value = _uiState.value.copy(amountInput = raw, amountError = null)
    }

    fun updateMerchantName(value: String) {
        pendingSave = null
        _uiState.value = _uiState.value.copy(merchantName = value)
    }

    fun updatePaymentMethod(value: String) {
        pendingSave = null
        _uiState.value = _uiState.value.copy(paymentMethod = value)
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
                "已选择推荐分类：$categoryName"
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

    fun markRecordingStarted() {
        if (!_uiState.value.isAiLedgerEnabled) {
            viewModelScope.launch {
                _events.emit(AddEditTransactionEvent.Message("设置中已关闭 AI 记账解析。"))
            }
            return
        }
        _uiState.value = _uiState.value.copy(
            aiStatus = AddEditAiStatus.RECORDING,
            aiStatusMessage = "正在录音…"
        )
    }

    fun cancelRecording() {
        _uiState.value = _uiState.value.copy(
            aiStatus = AddEditAiStatus.IDLE,
            aiStatusMessage = null
        )
    }

    fun parseLedgerText(input: String) {
        val text = input.trim()
        if (text.isBlank()) {
            viewModelScope.launch {
                _events.emit(AddEditTransactionEvent.Message("请输入要解析的记账内容。"))
            }
            return
        }
        if (!_uiState.value.isAiLedgerEnabled) {
            viewModelScope.launch {
                _events.emit(AddEditTransactionEvent.Message("设置中已关闭 AI 记账解析。"))
            }
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                aiStatus = AddEditAiStatus.PARSING,
                aiStatusMessage = "正在解析文本…"
            )
            runCatching {
                parseLedgerTextUseCase(text)
            }.onSuccess { result ->
                applyParseResult(result)
            }.onFailure { error ->
                handleParseFailure(error.message ?: "AI 解析失败，请稍后重试。")
            }
        }
    }

    fun parseLedgerAudio(audioFile: File) {
        if (!_uiState.value.isAiLedgerEnabled) {
            viewModelScope.launch {
                _events.emit(AddEditTransactionEvent.Message("设置中已关闭 AI 记账解析。"))
            }
            runCatching { audioFile.delete() }
            return
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                aiStatus = AddEditAiStatus.TRANSCRIBING,
                aiStatusMessage = "正在识别语音…"
            )
            try {
                val result = parseLedgerAudioUseCase(audioFile)
                applyParseResult(result)
            } catch (error: Throwable) {
                handleParseFailure(error.message ?: "AI 语音解析失败，请稍后重试。")
            } finally {
                runCatching { audioFile.delete() }
            }
        }
    }

    fun save() {
        viewModelScope.launch {
            val amountInCent = CurrencyUtils.parseToCent(_uiState.value.amountInput)
            if (amountInCent == null || amountInCent <= 0L) {
                _uiState.value = _uiState.value.copy(amountError = "金额必须大于 0")
                return@launch
            }

            val selectedCategoryId = _uiState.value.selectedCategoryId
            if (selectedCategoryId == null) {
                _uiState.value = _uiState.value.copy(categoryError = "请选择分类")
                return@launch
            }

            val item = TransactionItem(
                id = _uiState.value.transactionId,
                type = _uiState.value.type,
                amountInCent = amountInCent,
                categoryId = selectedCategoryId,
                categoryName = selectedCategoryName(selectedCategoryId),
                dateMillis = _uiState.value.dateMillis,
                note = _uiState.value.note.trim(),
                merchantName = _uiState.value.merchantName.trim(),
                paymentMethod = _uiState.value.paymentMethod.trim(),
                sourceText = _uiState.value.sourceText.trim(),
                aiGenerated = _uiState.value.aiGenerated
            )

            val alerts = if (item.type == TransactionType.EXPENSE) {
                val settings = settingsRepository.observeSettings().first()
                budgetAlertService.evaluateExpense(
                    amountInCent = item.amountInCent,
                    categoryId = item.categoryId,
                    categoryName = item.categoryName,
                    dateMillis = item.dateMillis,
                    sensitivity = settings.sensitivity,
                    transactionIdToExclude = item.id.takeIf { it != 0L }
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
                val wasRecommendationEnabled = _uiState.value.isRecommendationEnabled
                _uiState.value = _uiState.value.copy(
                    isRecommendationEnabled = settings.aiRecommendationEnabled,
                    isAiLedgerEnabled = settings.aiLedgerParsingEnabled
                )
                when {
                    !settings.aiRecommendationEnabled -> {
                        recommendationJob?.cancel()
                        predictedCategoryId = null
                        _uiState.value = _uiState.value.copy(
                            recommendationMessage = if (_uiState.value.note.isBlank()) null else "本地分类推荐已关闭。",
                            recommendationCandidates = emptyList()
                        )
                    }

                    !wasRecommendationEnabled && settings.aiRecommendationEnabled && _uiState.value.note.isNotBlank() -> {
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
                        merchantName = existing.merchantName,
                        paymentMethod = existing.paymentMethod,
                        sourceText = existing.sourceText,
                        aiGenerated = existing.aiGenerated,
                        canDelete = true
                    )
                }
            }
            refreshCategories(preferredSelectedId = _uiState.value.selectedCategoryId, autoSelectFirst = transactionId == 0L)
            if (transactionId == 0L && _uiState.value.note.isNotBlank()) {
                scheduleRecommendation(_uiState.value.note)
            }
        }
    }

    private suspend fun applyParseResult(result: LedgerParseResult) {
        val draft = result.draft
        if (draft?.type != null && draft.type != _uiState.value.type) {
            _uiState.value = _uiState.value.copy(type = draft.type)
            refreshCategories(preferredSelectedId = draft.categoryId, autoSelectFirst = draft.categoryId != null)
        } else if (draft?.categoryId == null) {
            refreshCategories(preferredSelectedId = null, autoSelectFirst = false)
        }

        _uiState.value = _uiState.value.copy(
            amountInput = draft?.amountInCent?.let(::formatAmountInput) ?: _uiState.value.amountInput,
            note = draft?.note ?: _uiState.value.note,
            merchantName = draft?.merchantName ?: _uiState.value.merchantName,
            paymentMethod = draft?.paymentMethod ?: _uiState.value.paymentMethod,
            sourceText = result.transcript,
            aiGenerated = draft != null,
            dateMillis = draft?.dateMillis ?: _uiState.value.dateMillis,
            selectedCategoryId = draft?.categoryId ?: _uiState.value.selectedCategoryId,
            categoryError = if (result.status == LedgerParseStatus.PARTIAL && draft?.categoryId == null) {
                "请确认分类"
            } else {
                null
            },
            aiDraft = draft,
            aiStatus = when (result.status) {
                LedgerParseStatus.SUCCESS, LedgerParseStatus.PARTIAL -> AddEditAiStatus.DRAFT_READY
                LedgerParseStatus.FAILED -> AddEditAiStatus.ERROR
            },
            aiStatusMessage = buildStatusMessage(result)
        )
        if (result.status == LedgerParseStatus.FAILED) {
            _events.emit(AddEditTransactionEvent.Message(result.errorMessage ?: "AI 解析失败。"))
        }
    }

    private suspend fun handleParseFailure(message: String) {
        _uiState.value = _uiState.value.copy(
            aiStatus = AddEditAiStatus.ERROR,
            aiStatusMessage = message
        )
        _events.emit(AddEditTransactionEvent.Message(message))
    }

    private fun buildStatusMessage(result: LedgerParseResult): String {
        return when (result.status) {
            LedgerParseStatus.SUCCESS -> {
                val warnings = result.draft?.parseWarnings.orEmpty()
                if (warnings.isEmpty()) {
                    "AI 已填充表单，请确认后保存。"
                } else {
                    "AI 已填充表单，请留意：${warnings.joinToString(" / ")}"
                }
            }

            LedgerParseStatus.PARTIAL -> {
                val warnings = result.draft?.parseWarnings.orEmpty()
                val warningText = if (warnings.isEmpty()) "" else " 提示：${warnings.joinToString(" / ")}"
                "${result.errorMessage ?: "AI 结果需要你进一步确认。"}$warningText"
            }

            LedgerParseStatus.FAILED -> result.errorMessage ?: "AI 解析失败。"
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

    private suspend fun refreshCategories(
        preferredSelectedId: Long? = _uiState.value.selectedCategoryId,
        autoSelectFirst: Boolean = true
    ) {
        val type = if (_uiState.value.type == TransactionType.EXPENSE) CategoryType.EXPENSE else CategoryType.INCOME
        val categories = categoryRepository.getByType(type)
        val selected = preferredSelectedId?.takeIf { currentId ->
            categories.any { it.id == currentId }
        } ?: if (autoSelectFirst) {
            categories.firstOrNull()?.id
        } else {
            null
        }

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
                recommendationMessage = if (note.isBlank()) null else "本地分类推荐已关闭。",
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
                recommendationMessage = "未找到合适推荐，请手动选择分类。",
                recommendationCandidates = emptyList()
            )
            return
        }

        predictedCategoryId = recommendations.first().categoryId
        _uiState.value = _uiState.value.copy(
            recommendationMessage = "根据备注为你推荐以下分类：",
            recommendationCandidates = recommendations
        )
    }

    private fun formatAmountInput(amountInCent: Long): String {
        return if (amountInCent == 0L) {
            ""
        } else {
            String.format(Locale.US, "%.2f", amountInCent / 100.0)
                .let { formatted ->
                    when {
                        formatted.endsWith(".00") -> formatted.dropLast(3)
                        formatted.endsWith("0") -> formatted.dropLast(1)
                        else -> formatted
                    }
                }
        }
    }

    companion object {
        fun factory(
            transactionId: Long,
            transactionRepository: TransactionRepository,
            categoryRepository: CategoryRepository,
            feedbackRepository: FeedbackRepository,
            settingsRepository: SettingsRepository,
            budgetAlertService: BudgetAlertService,
            recommender: CategoryRecommender,
            parseLedgerTextUseCase: ParseLedgerTextUseCase,
            parseLedgerAudioUseCase: ParseLedgerAudioUseCase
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
                        recommender = recommender,
                        parseLedgerTextUseCase = parseLedgerTextUseCase,
                        parseLedgerAudioUseCase = parseLedgerAudioUseCase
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
