package com.hzvictory.zhenghe.ui.list

import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.hzvictory.zhenghe.R
import com.hzvictory.zhenghe.databinding.FragmentTransactionListBinding
import com.hzvictory.zhenghe.ui.common.DateRangeFilter
import com.hzvictory.zhenghe.ui.common.appContainer
import com.hzvictory.zhenghe.ui.common.navigateUpInApp
import com.hzvictory.zhenghe.ui.common.setupDetailToolbar
import com.hzvictory.zhenghe.ui.home.TransactionAdapter
import com.hzvictory.zhenghe.utils.DateUtils
import kotlinx.coroutines.launch

class TransactionListFragment : Fragment(R.layout.fragment_transaction_list) {
    private var _binding: FragmentTransactionListBinding? = null
    private val binding get() = _binding!!
    private var currencySymbol: String = "¥"
    private var monthLabelMap: Map<String, String?> = emptyMap()

    private val viewModel: TransactionListViewModel by viewModels {
        TransactionListViewModel.factory(
            appContainer.transactionRepository,
            appContainer.settingsRepository
        )
    }

    private val adapter by lazy {
        TransactionAdapter(
            currencySymbol = { currencySymbol },
            onClick = { item ->
                findNavController().navigate(
                    R.id.action_list_to_add_edit,
                    Bundle().apply { putLong("transactionId", item.id) }
                )
            },
            onLongClick = {}
        )
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentTransactionListBinding.bind(view)
        setupDetailToolbar(binding.toolbarTransactionList)
        binding.recyclerTransactions.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerTransactions.adapter = adapter
        binding.editSearch.doAfterTextChanged { viewModel.updateKeyword(it?.toString().orEmpty()) }
        binding.chipToday.setOnClickListener { viewModel.setRange(DateRangeFilter.TODAY) }
        binding.chipWeek.setOnClickListener { viewModel.setRange(DateRangeFilter.WEEK) }
        binding.chipMonth.setOnClickListener { viewModel.setRange(DateRangeFilter.MONTH) }
        binding.chipAll.setOnClickListener { viewModel.setRange(DateRangeFilter.ALL) }
        binding.buttonCloseTransactionList.setOnClickListener { navigateUpInApp() }
        binding.autoMonthFilter.setOnItemClickListener { parent, _, position, _ ->
            val label = parent.getItemAtPosition(position) as String
            viewModel.updateMonthFilter(monthLabelMap[label])
        }
        binding.autoMonthFilter.setOnClickListener { binding.autoMonthFilter.showDropDown() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    currencySymbol = state.currencySymbol
                    adapter.submitList(state.transactions)
                    binding.textEmpty.isVisible = state.transactions.isEmpty()
                    binding.textRangeSummary.text = state.rangeDescription
                    binding.layoutMonthFilter.isVisible = state.showMonthFilter

                    if (state.showMonthFilter) {
                        val allLabel = getString(R.string.all_months)
                        val labels = buildList {
                            add(allLabel)
                            addAll(state.availableMonths.map(DateUtils::formatYearMonthLabel))
                        }
                        monthLabelMap = buildMap {
                            put(allLabel, null)
                            state.availableMonths.forEach { put(DateUtils.formatYearMonthLabel(it), it) }
                        }
                        binding.autoMonthFilter.setAdapter(
                            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, labels)
                        )
                        val selectedLabel = state.selectedMonth?.let(DateUtils::formatYearMonthLabel) ?: allLabel
                        if (binding.autoMonthFilter.text?.toString() != selectedLabel) {
                            binding.autoMonthFilter.setText(selectedLabel, false)
                        }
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
