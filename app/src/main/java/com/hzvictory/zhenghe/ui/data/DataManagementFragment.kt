package com.hzvictory.zhenghe.ui.data

import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.PopupMenu
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hzvictory.zhenghe.R
import com.hzvictory.zhenghe.databinding.DialogDataFiltersBinding
import com.hzvictory.zhenghe.databinding.FragmentDataManagementBinding
import com.hzvictory.zhenghe.ui.common.appContainer
import com.hzvictory.zhenghe.ui.common.setupDetailToolbar
import com.hzvictory.zhenghe.utils.DateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStreamWriter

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

    private val exportFilteredLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri == null) return@registerForActivityResult
        viewLifecycleOwner.lifecycleScope.launch {
            val state = viewModel.uiState.value
            if (state.transactions.isEmpty()) {
                Toast.makeText(requireContext(), getString(R.string.data_no_export_rows), Toast.LENGTH_SHORT).show()
                return@launch
            }
            runCatching {
                requireContext().contentResolver.openOutputStream(uri)?.use { output ->
                    withContext(Dispatchers.IO) {
                        OutputStreamWriter(output, Charsets.UTF_8).use { writer ->
                            appContainer.transactionExportService.exportTransactions(writer, state.transactions, state.currencySymbol)
                        }
                    }
                } ?: error("Unable to open output stream")
            }.onSuccess {
                Toast.makeText(requireContext(), getString(R.string.export_success), Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(requireContext(), "${getString(R.string.operation_failed)}: ${it.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val adapter by lazy {
        DataManagementAdapter(
            currencySymbol = { currencySymbol },
            onEdit = { item ->
                findNavController().navigate(
                    R.id.addEditTransactionFragment,
                    Bundle().apply { putLong("transactionId", item.id) }
                )
            },
            onDelete = { item -> viewModel.deleteTransaction(item.id) },
            onRestore = {},
            onToggleSelection = { item -> viewModel.toggleSelection(item.id) }
        )
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentDataManagementBinding.bind(view)
        setupDetailToolbar(binding.toolbarDataManagement)
        applyInitialArguments()

        binding.recyclerTransactions.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerTransactions.adapter = adapter

        binding.editSearch.doAfterTextChanged { viewModel.updateKeyword(it?.toString().orEmpty()) }
        binding.buttonOpenFilters.setOnClickListener { showFiltersDialog(viewModel.uiState.value) }
        binding.buttonOpenActions.setOnClickListener { showActionsMenu() }
        binding.buttonSelectAll.setOnClickListener { viewModel.selectAllVisible() }
        binding.buttonClearSelection.setOnClickListener { viewModel.clearSelection() }
        binding.buttonDeleteSelected.setOnClickListener { viewModel.deleteSelected() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state ->
                        currencySymbol = state.currencySymbol
                        adapter.selectionMode = state.selectionMode
                        adapter.selectedIds = state.selectedIds
                        adapter.submitList(state.transactions)

                        if (binding.editSearch.text?.toString() != state.keyword) {
                            binding.editSearch.setText(state.keyword)
                            binding.editSearch.setSelection(binding.editSearch.text?.length ?: 0)
                        }

                        binding.textSummary.text = getString(R.string.data_management_summary, state.transactions.size)
                        binding.textRangeSummary.text = state.rangeDescription
                        binding.textEmpty.isVisible = state.transactions.isEmpty()
                        binding.textEmpty.text = getString(R.string.empty_transactions)
                        binding.textSelectionSummary.isVisible = state.selectionMode
                        binding.textSelectionSummary.text = getString(R.string.data_selection_summary, state.selectedIds.size)
                        binding.groupBatchActions.isVisible = state.selectionMode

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

    private fun showActionsMenu() {
        val state = viewModel.uiState.value
        PopupMenu(requireContext(), binding.buttonOpenActions).apply {
            menuInflater.inflate(R.menu.menu_data_actions, menu)
            menu.findItem(R.id.action_batch_mode)?.title = getString(
                if (state.selectionMode) R.string.data_selection_done else R.string.data_batch_mode
            )
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    R.id.action_batch_mode -> {
                        viewModel.setSelectionMode(!state.selectionMode)
                        true
                    }

                    R.id.action_recycle_bin -> {
                        RecycleBinDialogFragment().show(childFragmentManager, "recycle_bin_dialog")
                        true
                    }

                    R.id.action_export_filtered -> {
                        exportFilteredLauncher.launch("transactions_filtered.csv")
                        true
                    }

                    else -> false
                }
            }
        }.show()
    }

    private fun showFiltersDialog(state: DataManagementUiState) {
        val dialogBinding = DialogDataFiltersBinding.inflate(layoutInflater)
        configureFilterDialog(dialogBinding, state)

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.data_filters_title)
            .setView(dialogBinding.root)
            .setNegativeButton(R.string.cancel, null)
            .setNeutralButton(R.string.data_filters_reset) { _, _ ->
                viewModel.clearAllFilters()
            }
            .setPositiveButton(R.string.confirm) { _, _ ->
                viewModel.updateKeyword(dialogBinding.editKeywordFilter.text?.toString().orEmpty())
                viewModel.updateMonthFilter(monthLabelMap[dialogBinding.autoMonthFilter.text?.toString().orEmpty()])
                viewModel.updateCategoryFilter(categoryLabelMap[dialogBinding.autoCategoryFilter.text?.toString().orEmpty()])
                viewModel.updateTypeFilter(
                    typeLabelMap[dialogBinding.autoTypeFilter.text?.toString().orEmpty()] ?: TransactionTypeFilter.ALL
                )
                viewModel.updateMinAmount(dialogBinding.editMinAmount.text?.toString().orEmpty())
                viewModel.updateMaxAmount(dialogBinding.editMaxAmount.text?.toString().orEmpty())
                viewModel.updateSortMode(
                    sortLabelMap[dialogBinding.autoSortFilter.text?.toString().orEmpty()] ?: DataSortMode.DATE_DESC
                )
            }
            .show()
    }

    private fun configureFilterDialog(binding: DialogDataFiltersBinding, state: DataManagementUiState) {
        binding.editKeywordFilter.setText(state.keyword)
        binding.editMinAmount.setText(state.minAmountInput)
        binding.editMaxAmount.setText(state.maxAmountInput)

        binding.autoMonthFilter.setOnClickListener { binding.autoMonthFilter.showDropDown() }
        binding.autoCategoryFilter.setOnClickListener { binding.autoCategoryFilter.showDropDown() }
        binding.autoTypeFilter.setOnClickListener { binding.autoTypeFilter.showDropDown() }
        binding.autoSortFilter.setOnClickListener { binding.autoSortFilter.showDropDown() }

        binding.autoMonthFilter.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, monthLabelMap.keys.toList())
        )
        binding.autoCategoryFilter.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, categoryLabelMap.keys.toList())
        )
        binding.autoTypeFilter.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, typeLabelMap.keys.toList())
        )
        binding.autoSortFilter.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, sortLabelMap.keys.toList())
        )

        binding.autoMonthFilter.setText(
            state.selectedMonth?.let(DateUtils::formatYearMonthLabel) ?: getString(R.string.all_months),
            false
        )
        binding.autoCategoryFilter.setText(
            state.categories.firstOrNull { it.id == state.selectedCategoryId }?.name
                ?: getString(R.string.data_filter_all_categories),
            false
        )
        binding.autoTypeFilter.setText(
            typeLabelMap.entries.first { it.value == state.typeFilter }.key,
            false
        )
        binding.autoSortFilter.setText(
            sortLabelMap.entries.first { it.value == state.sortMode }.key,
            false
        )
    }

    private fun applyInitialArguments() {
        val selectedMonth = arguments?.getString("selectedMonth")
        val selectedCategoryId = arguments?.getLong("selectedCategoryId") ?: -1L
        val selectedType = arguments?.getString("selectedType").orEmpty()
        if (!selectedMonth.isNullOrBlank()) {
            viewModel.updateMonthFilter(selectedMonth)
        }
        if (selectedCategoryId > 0L) {
            viewModel.updateCategoryFilter(selectedCategoryId)
        }
        when (selectedType) {
            TransactionTypeFilter.EXPENSE.name -> viewModel.updateTypeFilter(TransactionTypeFilter.EXPENSE)
            TransactionTypeFilter.INCOME.name -> viewModel.updateTypeFilter(TransactionTypeFilter.INCOME)
        }
    }

    private fun renderMonthFilter(state: DataManagementUiState) {
        val allLabel = getString(R.string.all_months)
        monthLabelMap = buildMap {
            put(allLabel, null)
            state.availableMonths.forEach { put(DateUtils.formatYearMonthLabel(it), it) }
        }
    }

    private fun renderCategoryFilter(state: DataManagementUiState) {
        val allLabel = getString(R.string.data_filter_all_categories)
        categoryLabelMap = buildMap {
            put(allLabel, null)
            state.categories.forEach { put(it.name, it.id) }
        }
    }

    private fun renderTypeFilter(state: DataManagementUiState) {
        typeLabelMap = linkedMapOf(
            getString(R.string.data_filter_all_types) to TransactionTypeFilter.ALL,
            getString(R.string.transaction_type_expense) to TransactionTypeFilter.EXPENSE,
            getString(R.string.transaction_type_income) to TransactionTypeFilter.INCOME
        )
    }

    private fun renderSortFilter(state: DataManagementUiState) {
        sortLabelMap = linkedMapOf(
            getString(R.string.data_sort_date_desc) to DataSortMode.DATE_DESC,
            getString(R.string.data_sort_date_asc) to DataSortMode.DATE_ASC,
            getString(R.string.data_sort_amount_desc) to DataSortMode.AMOUNT_DESC,
            getString(R.string.data_sort_amount_asc) to DataSortMode.AMOUNT_ASC
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
