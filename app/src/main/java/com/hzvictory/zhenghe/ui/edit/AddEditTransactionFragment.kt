package com.hzvictory.zhenghe.ui.edit

import android.Manifest
import android.app.DatePickerDialog
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.content.PermissionChecker
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.chip.Chip
import com.hzvictory.zhenghe.R
import com.hzvictory.zhenghe.databinding.FragmentAddEditTransactionBinding
import com.hzvictory.zhenghe.domain.model.TransactionType
import com.hzvictory.zhenghe.ui.common.appContainer
import com.hzvictory.zhenghe.ui.common.navigateUpInApp
import com.hzvictory.zhenghe.ui.common.setupDetailToolbar
import com.hzvictory.zhenghe.utils.DateUtils
import kotlinx.coroutines.launch
import java.io.File
import java.util.Calendar

class AddEditTransactionFragment : Fragment(R.layout.fragment_add_edit_transaction) {
    private var _binding: FragmentAddEditTransactionBinding? = null
    private val binding get() = _binding!!
    private var categoryMap: Map<String, Long> = emptyMap()
    private val audioRecorder = SimpleAudioRecorder()
    private var currentRecordingFile: File? = null

    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startVoiceRecording()
        } else {
            Toast.makeText(requireContext(), R.string.ai_record_permission_denied, Toast.LENGTH_SHORT).show()
        }
    }

    private val viewModel: AddEditTransactionViewModel by viewModels {
        AddEditTransactionViewModel.factory(
            transactionId = arguments?.getLong("transactionId") ?: 0L,
            transactionRepository = appContainer.transactionRepository,
            categoryRepository = appContainer.categoryRepository,
            feedbackRepository = appContainer.feedbackRepository,
            settingsRepository = appContainer.settingsRepository,
            budgetAlertService = appContainer.budgetAlertService,
            recommender = appContainer.categoryRecommender,
            parseLedgerTextUseCase = appContainer.parseLedgerTextUseCase,
            parseLedgerAudioUseCase = appContainer.parseLedgerAudioUseCase
        )
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentAddEditTransactionBinding.bind(view)
        setupDetailToolbar(binding.toolbarTransactionEditor)

        binding.toggleType.check(R.id.button_expense)
        binding.buttonExpense.setOnClickListener { viewModel.changeType(TransactionType.EXPENSE) }
        binding.buttonIncome.setOnClickListener { viewModel.changeType(TransactionType.INCOME) }
        binding.buttonAiParse.setOnClickListener { showAiParseDialog() }
        binding.buttonVoiceRecord.setOnClickListener { toggleVoiceRecording() }
        binding.editAmount.doAfterTextChanged { viewModel.updateAmountInput(it?.toString().orEmpty()) }
        binding.editNote.doAfterTextChanged { viewModel.updateNote(it?.toString().orEmpty()) }
        binding.editMerchant.doAfterTextChanged { viewModel.updateMerchantName(it?.toString().orEmpty()) }
        binding.editPaymentMethod.doAfterTextChanged { viewModel.updatePaymentMethod(it?.toString().orEmpty()) }
        binding.autoCategory.setOnItemClickListener { parent, _, position, _ ->
            val name = parent.getItemAtPosition(position) as String
            viewModel.selectCategory(categoryMap[name] ?: return@setOnItemClickListener)
        }
        binding.autoCategory.setOnClickListener { binding.autoCategory.showDropDown() }
        binding.buttonDate.setOnClickListener { showDatePicker() }
        binding.buttonSave.setOnClickListener { viewModel.save() }
        binding.buttonCancelEdit.setOnClickListener { navigateUpInApp() }
        binding.buttonDeleteRecord.setOnClickListener {
            AlertDialog.Builder(requireContext())
                .setMessage(getString(R.string.delete_record_confirm))
                .setPositiveButton(R.string.delete) { _, _ -> viewModel.delete() }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state ->
                        binding.toolbarTransactionEditor.title = state.pageTitle
                        if (state.type == TransactionType.EXPENSE) {
                            binding.toggleType.check(R.id.button_expense)
                        } else {
                            binding.toggleType.check(R.id.button_income)
                        }
                        binding.buttonDate.text = DateUtils.formatDate(state.dateMillis)
                        binding.buttonDeleteRecord.isVisible = state.canDelete
                        binding.layoutAmount.error = state.amountError
                        binding.layoutCategory.error = state.categoryError

                        if (binding.editAmount.text?.toString() != state.amountInput) {
                            binding.editAmount.setText(state.amountInput)
                            binding.editAmount.setSelection(binding.editAmount.text?.length ?: 0)
                        }
                        if (binding.editNote.text?.toString() != state.note) {
                            binding.editNote.setText(state.note)
                            binding.editNote.setSelection(binding.editNote.text?.length ?: 0)
                        }
                        if (binding.editMerchant.text?.toString() != state.merchantName) {
                            binding.editMerchant.setText(state.merchantName)
                            binding.editMerchant.setSelection(binding.editMerchant.text?.length ?: 0)
                        }
                        if (binding.editPaymentMethod.text?.toString() != state.paymentMethod) {
                            binding.editPaymentMethod.setText(state.paymentMethod)
                            binding.editPaymentMethod.setSelection(binding.editPaymentMethod.text?.length ?: 0)
                        }

                        categoryMap = state.categories.associate { it.name to it.id }
                        binding.autoCategory.setAdapter(
                            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, state.categories.map { it.name })
                        )
                        state.categories.firstOrNull { it.id == state.selectedCategoryId }?.let {
                            if (binding.autoCategory.text?.toString() != it.name) {
                                binding.autoCategory.setText(it.name, false)
                            }
                        } ?: run {
                            if (state.selectedCategoryId == null && binding.autoCategory.text?.isNotEmpty() == true) {
                                binding.autoCategory.setText("", false)
                            }
                        }

                        binding.textCategoryRecommendation.isVisible = !state.recommendationMessage.isNullOrBlank()
                        binding.textCategoryRecommendation.text = state.recommendationMessage.orEmpty()
                        renderRecommendationChips(state)
                        renderAiState(state)
                    }
                }
                launch {
                    viewModel.events.collect { event ->
                        when (event) {
                            is AddEditTransactionEvent.Saved -> {
                                Toast.makeText(requireContext(), getString(R.string.save_success), Toast.LENGTH_LONG).show()
                                navigateUpInApp()
                            }

                            AddEditTransactionEvent.Deleted -> {
                                Toast.makeText(requireContext(), getString(R.string.delete_success), Toast.LENGTH_SHORT).show()
                                navigateUpInApp()
                            }

                            is AddEditTransactionEvent.ConfirmSave -> {
                                showBudgetAlertConfirm(event.alerts.map { it.message })
                            }

                            is AddEditTransactionEvent.Message -> {
                                Toast.makeText(requireContext(), event.value, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
            }
        }
    }

    private fun showAiParseDialog() {
        val input = EditText(requireContext()).apply {
            hint = getString(R.string.ai_parse_hint)
            setText(binding.editNote.text?.toString().orEmpty())
        }
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.ai_parse_action)
            .setView(input)
            .setPositiveButton(R.string.confirm) { _, _ ->
                viewModel.parseLedgerText(input.text?.toString().orEmpty())
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun toggleVoiceRecording() {
        val status = viewModel.uiState.value.aiStatus
        if (status == AddEditAiStatus.RECORDING) {
            stopVoiceRecording()
            return
        }
        val permissionState = ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.RECORD_AUDIO)
        if (permissionState == PermissionChecker.PERMISSION_GRANTED) {
            startVoiceRecording()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    private fun startVoiceRecording() {
        runCatching {
            currentRecordingFile = audioRecorder.start(requireContext())
            viewModel.markRecordingStarted()
        }.onFailure {
            currentRecordingFile?.delete()
            currentRecordingFile = null
            Toast.makeText(requireContext(), R.string.ai_record_start_failed, Toast.LENGTH_SHORT).show()
        }
    }

    private fun stopVoiceRecording() {
        val file = runCatching { audioRecorder.stop() }.getOrNull() ?: currentRecordingFile
        currentRecordingFile = null
        if (file == null) {
            viewModel.cancelRecording()
            Toast.makeText(requireContext(), R.string.ai_record_stop_failed, Toast.LENGTH_SHORT).show()
            return
        }
        viewModel.parseLedgerAudio(file)
    }

    private fun showDatePicker() {
        val calendar = Calendar.getInstance().apply { timeInMillis = viewModel.uiState.value.dateMillis }
        DatePickerDialog(
            requireContext(),
            { _, year, month, dayOfMonth ->
                val picked = Calendar.getInstance().apply {
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, dayOfMonth)
                    set(Calendar.HOUR_OF_DAY, 12)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                viewModel.selectDate(picked)
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun renderRecommendationChips(state: AddEditTransactionUiState) {
        binding.chipGroupCategoryRecommendation.removeAllViews()
        binding.chipGroupCategoryRecommendation.isVisible = state.recommendationCandidates.isNotEmpty()
        state.recommendationCandidates.forEach { suggestion ->
            val chip = Chip(requireContext()).apply {
                text = suggestion.categoryName
                isCheckable = false
                setOnClickListener {
                    viewModel.selectCategory(suggestion.categoryId)
                    binding.autoCategory.setText(suggestion.categoryName, false)
                }
            }
            binding.chipGroupCategoryRecommendation.addView(chip)
        }
    }

    private fun renderAiState(state: AddEditTransactionUiState) {
        val visible = state.aiStatus != AddEditAiStatus.IDLE || state.sourceText.isNotBlank()
        binding.cardAiStatus.isVisible = visible
        binding.textAiStatus.text = state.aiStatusMessage.orEmpty()
        binding.textAiSource.isVisible = state.sourceText.isNotBlank()
        binding.textAiSource.text = if (state.sourceText.isBlank()) {
            ""
        } else {
            getString(R.string.ai_source_template, state.sourceText)
        }
        binding.buttonVoiceRecord.text = if (state.aiStatus == AddEditAiStatus.RECORDING) {
            getString(R.string.ai_voice_stop_action)
        } else {
            getString(R.string.ai_voice_action)
        }
    }

    private fun showBudgetAlertConfirm(messages: List<String>) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.budget_alert_title)
            .setMessage(buildString {
                append(getString(R.string.budget_alert_message))
                messages.forEach { message ->
                    append("\n• ")
                    append(message)
                }
            })
            .setPositiveButton(R.string.budget_alert_continue) { _, _ ->
                viewModel.confirmSaveAfterAlerts()
            }
            .setNegativeButton(R.string.budget_alert_back, null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        audioRecorder.release()
        currentRecordingFile?.delete()
        currentRecordingFile = null
        if (viewModel.uiState.value.aiStatus == AddEditAiStatus.RECORDING) {
            viewModel.cancelRecording()
        }
        _binding = null
    }
}
