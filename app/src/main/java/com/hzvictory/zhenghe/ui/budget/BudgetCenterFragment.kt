package com.hzvictory.zhenghe.ui.budget

import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.hzvictory.zhenghe.R
import com.hzvictory.zhenghe.databinding.FragmentBudgetCenterBinding
import com.hzvictory.zhenghe.ui.common.appContainer
import com.hzvictory.zhenghe.ui.common.navigateUpInApp
import com.hzvictory.zhenghe.ui.common.setupDetailToolbar
import com.hzvictory.zhenghe.utils.CurrencyUtils
import kotlinx.coroutines.launch

class BudgetCenterFragment : Fragment(R.layout.fragment_budget_center) {
    private var _binding: FragmentBudgetCenterBinding? = null
    private val binding get() = _binding!!
    private var currency = "¥"

    private val viewModel: BudgetCenterViewModel by viewModels {
        BudgetCenterViewModel.factory(
            appContainer.budgetRepository,
            appContainer.categoryRepository,
            appContainer.settingsRepository
        )
    }

    private val adapter by lazy {
        BudgetAdapter({ currency }) { item ->
            val input = EditText(requireContext()).apply {
                setText(if (item.amountInCent == 0L) "" else (item.amountInCent / 100.0).toString())
                hint = getString(R.string.budget_amount_hint)
            }
            AlertDialog.Builder(requireContext())
                .setTitle(getString(R.string.edit_category_budget_title, item.categoryName))
                .setView(input)
                .setPositiveButton(R.string.save) { _, _ ->
                    viewModel.saveCategoryBudget(
                        categoryId = item.categoryId ?: return@setPositiveButton,
                        categoryName = item.categoryName,
                        amountInCent = CurrencyUtils.parseToCent(input.text.toString())
                    )
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentBudgetCenterBinding.bind(view)
        setupDetailToolbar(binding.toolbarBudget)
        binding.recyclerBudgets.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerBudgets.adapter = adapter

        binding.buttonSaveTotalBudget.setOnClickListener {
            viewModel.saveTotalBudget(CurrencyUtils.parseToCent(binding.editTotalBudget.text?.toString().orEmpty()))
        }
        binding.buttonCloseBudget.setOnClickListener {
            navigateUpInApp()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state ->
                        currency = state.currencySymbol
                        val displayValue = if (state.totalBudgetInCent == 0L) "" else (state.totalBudgetInCent / 100.0).toString()
                        if (binding.editTotalBudget.text?.toString() != displayValue) {
                            binding.editTotalBudget.setText(displayValue)
                        }
                        adapter.submitList(state.categoryBudgets)
                    }
                }
                launch {
                    viewModel.events.collect { message ->
                        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
