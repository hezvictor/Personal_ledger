package com.hzvictory.zhenghe.ui.data

import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Toast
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
import com.hzvictory.zhenghe.databinding.FragmentDataManagementBinding
import com.hzvictory.zhenghe.ui.common.appContainer
import com.hzvictory.zhenghe.ui.home.TransactionAdapter
import com.hzvictory.zhenghe.utils.DateUtils
import kotlinx.coroutines.launch

class DataManagementFragment : Fragment(R.layout.fragment_data_management) {
    private var _binding: FragmentDataManagementBinding? = null
    private val binding get() = _binding!!

    private var currencySymbol: String = "¥"
    private var monthLabelMap: Map<String, String?> = emptyMap()
    private var categoryLabelMap: Map<String, Long?> = emptyMap()
    private var typeLabelMap: Map<String, TransactionTypeFilter> = emptyMap()
    private var sortLabelMap: Map<String, DataSortMode> = emptyMap()

    private val viewModel: DataManagementViewModel by viewModels {
        DataManagementViewModel.factory(
            transactionRepository = appContainer.transactionRepository,
            categoryRepository = appContainer.categoryRepository,
            settingsRepository = appContainer.settingsRepository
        )
    }

    private val adapter by lazy {
        TransactionAdapter(
            currencySymbol = { currencySymbol },
            onClick = { item ->
                findNavController().navigate(
                    R.id.addEditTransactionFragment,
                    Bundle().apply { putLong("transactionId", item.id) }
                )
            },
            onLongClick = {}
        )
    }

    override fun onViewCreated(view: android.view.View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentDataManagementBinding.bind(view)

        binding.recyclerTransactions.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerTransactions.adapter = adapter

        binding.editSearch.doAfterTextChanged { viewModel.updateKeyword(it?.toString().orEmpty()) }
        binding.editMinAmount.doAfterTextChanged { viewModel.updateMinAmount(it?.toString().orEmpty()) }
        binding.editMaxAmount.doAfterTextChanged { viewModel.updateMaxAmount(it?.toString().orEmpty()) }

        binding.autoMonthFilter.setOnClickListener { binding.autoMonthFilter.showDropDown() }
        binding.autoCategoryFilter.setOnClickListener { binding.autoCategoryFilter.showDropDown() }
        binding.autoTypeFilter.setOnClickListener { binding.autoTypeFilter.showDropDown() }
        binding.autoSortFilter.setOnClickListener { binding.autoSortFilter.showDropDown() }

        binding.autoMonthFilter.setOnItemClickListener { parent, _, position, _ ->
            val label = parent.getItemAtPosition(position) as String
            viewModel.updateMonthFilter(monthLabelMap[label])
        }
        binding.autoCategoryFilter.setOnItemClickListener { parent, _, position, _ ->
            val label = parent.getItemAtPosition(position) as String
            viewModel.updateCategoryFilter(categoryLabelMap[label])
        }
        binding.autoTypeFilter.setOnItemClickListener { parent, _, position, _ ->
            val label = parent.getItemAtPosition(position) as String
            viewModel.updateTypeFilter(typeLabelMap.getValue(label))
        }
        binding.autoSortFilter.setOnItemClickListener { parent, _, position, _ ->
            val label = parent.getItemAtPosition(position) as String
            viewModel.updateSortMode(sortLabelMap.getValue(label))
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state ->
                        currencySymbol = state.currencySymbol
                        adapter.submitList(state.transactions)
                        binding.textSummary.text = getString(R.string.data_management_summary, state.transactions.size)
                        binding.textRangeSummary.text = state.rangeDescription
                        binding.textEmpty.isVisible = state.transactions.isEmpty()
                        renderMonthFilter(state)
                        renderCategoryFilter(state)
                        renderTypeFilter(state)
                        renderSortFilter(state)
                    }
                }
                launch {
                    viewModel.events.collect { event ->
                        when (event) {
                            is DataManagementEvent.Message ->
                                Toast.makeText(requireContext(), event.value, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }

    private fun renderMonthFilter(state: DataManagementUiState) {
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

    private fun renderCategoryFilter(state: DataManagementUiState) {
        val allLabel = getString(R.string.data_filter_all_categories)
        val labels = buildList {
            add(allLabel)
            addAll(state.categories.map { it.name })
        }
        categoryLabelMap = buildMap {
            put(allLabel, null)
            state.categories.forEach { put(it.name, it.id) }
        }
        binding.autoCategoryFilter.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, labels)
        )
        val selectedLabel = state.categories.firstOrNull { it.id == state.selectedCategoryId }?.name ?: allLabel
        if (binding.autoCategoryFilter.text?.toString() != selectedLabel) {
            binding.autoCategoryFilter.setText(selectedLabel, false)
        }
    }

    private fun renderTypeFilter(state: DataManagementUiState) {
        typeLabelMap = linkedMapOf(
            getString(R.string.data_filter_all_types) to TransactionTypeFilter.ALL,
            getString(R.string.transaction_type_expense) to TransactionTypeFilter.EXPENSE,
            getString(R.string.transaction_type_income) to TransactionTypeFilter.INCOME
        )
        binding.autoTypeFilter.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, typeLabelMap.keys.toList())
        )
        val selectedLabel = typeLabelMap.entries.first { it.value == state.typeFilter }.key
        if (binding.autoTypeFilter.text?.toString() != selectedLabel) {
            binding.autoTypeFilter.setText(selectedLabel, false)
        }
    }

    private fun renderSortFilter(state: DataManagementUiState) {
        sortLabelMap = linkedMapOf(
            getString(R.string.data_sort_date_desc) to DataSortMode.DATE_DESC,
            getString(R.string.data_sort_date_asc) to DataSortMode.DATE_ASC,
            getString(R.string.data_sort_amount_desc) to DataSortMode.AMOUNT_DESC,
            getString(R.string.data_sort_amount_asc) to DataSortMode.AMOUNT_ASC
        )
        binding.autoSortFilter.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, sortLabelMap.keys.toList())
        )
        val selectedLabel = sortLabelMap.entries.first { it.value == state.sortMode }.key
        if (binding.autoSortFilter.text?.toString() != selectedLabel) {
            binding.autoSortFilter.setText(selectedLabel, false)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
