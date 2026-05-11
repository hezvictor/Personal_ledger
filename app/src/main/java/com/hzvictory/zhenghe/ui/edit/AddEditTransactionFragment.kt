package com.hzvictory.zhenghe.ui.edit

import android.app.DatePickerDialog
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.hzvictory.zhenghe.R
import com.hzvictory.zhenghe.databinding.FragmentAddEditTransactionBinding
import com.hzvictory.zhenghe.domain.model.TransactionType
import com.hzvictory.zhenghe.ui.common.appContainer
import com.hzvictory.zhenghe.ui.common.navigateUpInApp
import com.hzvictory.zhenghe.ui.common.setupDetailToolbar
import com.hzvictory.zhenghe.utils.DateUtils
import kotlinx.coroutines.launch
import java.util.Calendar

class AddEditTransactionFragment : Fragment(R.layout.fragment_add_edit_transaction) {
    private var _binding: FragmentAddEditTransactionBinding? = null
    private val binding get() = _binding!!
    private var categoryMap: Map<String, Long> = emptyMap()

    private val viewModel: AddEditTransactionViewModel by viewModels {
        AddEditTransactionViewModel.factory(
            transactionId = arguments?.getLong("transactionId") ?: 0L,
            transactionRepository = appContainer.transactionRepository,
            categoryRepository = appContainer.categoryRepository,
            feedbackRepository = appContainer.feedbackRepository,
            settingsRepository = appContainer.settingsRepository,
            budgetAlertService = appContainer.budgetAlertService,
            recommender = appContainer.categoryRecommender
        )
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentAddEditTransactionBinding.bind(view)
        setupDetailToolbar(binding.toolbarTransactionEditor)

        binding.toggleType.check(R.id.button_expense)
        binding.buttonExpense.setOnClickListener { viewModel.changeType(TransactionType.EXPENSE) }
        binding.buttonIncome.setOnClickListener { viewModel.changeType(TransactionType.INCOME) }
        binding.editAmount.doAfterTextChanged { viewModel.updateAmountInput(it?.toString().orEmpty()) }
        binding.editNote.doAfterTextChanged { viewModel.updateNote(it?.toString().orEmpty()) }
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

                        if (binding.editAmount.text?.toString() != state.amountInput) {
                            binding.editAmount.setText(state.amountInput)
                            binding.editAmount.setSelection(binding.editAmount.text?.length ?: 0)
                        }
                        if (binding.editNote.text?.toString() != state.note) {
                            binding.editNote.setText(state.note)
                            binding.editNote.setSelection(binding.editNote.text?.length ?: 0)
                        }

                        categoryMap = state.categories.associate { it.name to it.id }
                        binding.autoCategory.setAdapter(
                            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, state.categories.map { it.name })
                        )
                        state.categories.firstOrNull { it.id == state.selectedCategoryId }?.let {
                            if (binding.autoCategory.text?.toString() != it.name) {
                                binding.autoCategory.setText(it.name, false)
                            }
                        }

                        binding.textCategoryRecommendation.isVisible = !state.recommendationMessage.isNullOrBlank()
                        binding.textCategoryRecommendation.text = state.recommendationMessage.orEmpty()
                    }
                }
                launch {
                    viewModel.events.collect { event ->
                        when (event) {
                            is AddEditTransactionEvent.Saved -> {
                                val message = if (event.alerts.isEmpty()) {
                                    getString(R.string.save_success)
                                } else {
                                    getString(
                                        R.string.save_success_with_alerts,
                                        event.alerts.joinToString("；") { it.message }
                                    )
                                }
                                Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
                                navigateUpInApp()
                            }

                            AddEditTransactionEvent.Deleted -> {
                                Toast.makeText(requireContext(), getString(R.string.delete_success), Toast.LENGTH_SHORT).show()
                                navigateUpInApp()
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

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
