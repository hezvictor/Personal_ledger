package com.hzvictory.zhenghe.ui.home

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.hzvictory.zhenghe.R
import com.hzvictory.zhenghe.databinding.FragmentLedgerHomeBinding
import com.hzvictory.zhenghe.ui.common.DateRangeFilter
import com.hzvictory.zhenghe.ui.common.appContainer
import com.hzvictory.zhenghe.utils.CurrencyUtils
import kotlinx.coroutines.launch

class LedgerHomeFragment : Fragment(R.layout.fragment_ledger_home) {
    private var _binding: FragmentLedgerHomeBinding? = null
    private val binding get() = _binding!!

    private val viewModel: LedgerHomeViewModel by viewModels {
        LedgerHomeViewModel.factory(
            appContainer.transactionRepository,
            appContainer.budgetRepository,
            appContainer.settingsRepository
        )
    }

    private val adapter by lazy {
        TransactionAdapter(
            currencySymbol = { currentCurrencySymbol },
            onClick = { item ->
                findNavController().navigate(
                    R.id.action_home_to_add_edit,
                    Bundle().apply { putLong("transactionId", item.id) }
                )
            },
            onLongClick = { item ->
                AlertDialog.Builder(requireContext())
                    .setMessage(getString(R.string.delete_record_confirm))
                    .setPositiveButton(R.string.delete) { _, _ ->
                        lifecycleScope.launch {
                            appContainer.transactionRepository.delete(item.id)
                            Toast.makeText(requireContext(), getString(R.string.delete_success), Toast.LENGTH_SHORT).show()
                        }
                    }
                    .setNegativeButton(R.string.cancel, null)
                    .show()
            }
        )
    }

    private var currentCurrencySymbol: String = "¥"

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentLedgerHomeBinding.bind(view)

        binding.recyclerRecent.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerRecent.adapter = adapter

        binding.fabAdd.setOnClickListener {
            findNavController().navigate(R.id.action_home_to_add_edit)
        }
        binding.buttonViewAll.setOnClickListener {
            requireActivity()
                .findViewById<BottomNavigationView>(R.id.bottom_navigation)
                .selectedItemId = R.id.dataManagementFragment
        }

        binding.chipToday.setOnClickListener { viewModel.updateRange(DateRangeFilter.TODAY) }
        binding.chipWeek.setOnClickListener { viewModel.updateRange(DateRangeFilter.WEEK) }
        binding.chipMonth.setOnClickListener { viewModel.updateRange(DateRangeFilter.MONTH) }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    currentCurrencySymbol = state.currencySymbol
                    binding.textTodayExpense.text = CurrencyUtils.format(state.todayExpense, state.currencySymbol)
                    binding.textTodayIncome.text = getString(R.string.today_income) + "  " +
                        CurrencyUtils.format(state.todayIncome, state.currencySymbol)
                    binding.chipGroupRange.check(
                        when (state.rangeFilter) {
                            DateRangeFilter.TODAY -> R.id.chip_today
                            DateRangeFilter.WEEK -> R.id.chip_week
                            DateRangeFilter.MONTH -> R.id.chip_month
                            DateRangeFilter.ALL -> R.id.chip_month
                        }
                    )
                    if (state.hasBudget) {
                        binding.textBudgetRemaining.text =
                            CurrencyUtils.format(state.budgetProgress.remainingInCent, state.currencySymbol)
                        binding.progressBudget.progress = (state.budgetProgress.ratio * 100).toInt().coerceIn(0, 100)
                    } else {
                        binding.textBudgetRemaining.text = getString(R.string.budget_not_set)
                        binding.progressBudget.progress = 0
                    }
                    binding.textMonthSummary.text = getString(
                        R.string.home_month_summary,
                        CurrencyUtils.format(state.monthExpense, state.currencySymbol),
                        CurrencyUtils.format(state.monthIncome, state.currencySymbol)
                    )
                    binding.textRangeSummary.text = state.rangeDescription
                    adapter.submitList(state.transactions)
                    binding.textEmpty.isVisible = state.transactions.isEmpty()
                    if (state.transactions.isEmpty()) {
                        binding.textEmpty.text = getString(R.string.home_no_recent_transactions)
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
