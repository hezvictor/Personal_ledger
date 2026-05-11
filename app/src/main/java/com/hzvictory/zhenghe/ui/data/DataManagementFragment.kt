package com.hzvictory.zhenghe.ui.data

import android.app.DatePickerDialog
import android.os.Bundle
import android.widget.ArrayAdapter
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
import com.hzvictory.zhenghe.databinding.FragmentDataManagementBinding
import com.hzvictory.zhenghe.domain.model.CategoryItem
import com.hzvictory.zhenghe.ui.common.appContainer
import com.hzvictory.zhenghe.ui.common.setupDetailToolbar
import com.hzvictory.zhenghe.utils.DateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStreamWriter
import java.util.Calendar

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
            onRestore = { item -> viewModel.restoreTransaction(item.id) },
            onToggleSelection = { item -> viewModel.toggleSelection(item.id) }
        )
    }

    override fun onViewCreated(view: android.view.View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentDataManagementBinding.bind(view)
        setupDetailToolbar(binding.toolbarDataManagement)
        applyInitialArguments()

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

        binding.buttonToggleTrashMode.setOnClickListener { viewModel.toggleTrashMode() }
        binding.buttonToggleSelectionMode.setOnClickListener { viewModel.toggleSelectionMode() }
        binding.buttonSelectAll.setOnClickListener { viewModel.selectAllVisible() }
        binding.buttonClearSelection.setOnClickListener { viewModel.clearSelection() }
        binding.buttonDeleteSelected.setOnClickListener { viewModel.deleteSelected() }
        binding.buttonRestoreSelected.setOnClickListener { viewModel.restoreSelected() }
        binding.buttonUpdateSelectedCategory.setOnClickListener {
            showCategoryPicker(viewModel.uiState.value.categories)
        }
        binding.buttonUpdateSelectedDate.setOnClickListener { showDatePicker() }
        binding.buttonExportFiltered.setOnClickListener {
            exportFilteredLauncher.launch("transactions_filtered.csv")
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiState.collect { state ->
                        currencySymbol = state.currencySymbol
                        adapter.selectionMode = state.selectionMode
                        adapter.selectedIds = state.selectedIds
                        adapter.trashMode = state.trashMode
                        adapter.submitList(state.transactions)

                        binding.textSummary.text = getString(R.string.data_management_summary, state.transactions.size)
                        binding.textRangeSummary.text = state.rangeDescription
                        binding.textEmpty.isVisible = state.transactions.isEmpty()
                        binding.textEmpty.text = getString(
                            if (state.trashMode) R.string.data_empty_trash else R.string.empty_transactions
                        )
                        binding.textSelectionSummary.isVisible = state.selectionMode
                        binding.textSelectionSummary.text = state.selectionSummary
                        binding.groupBatchActions.isVisible = state.selectionMode
                        binding.buttonToggleSelectionMode.text = getString(
                            if (state.selectionMode) R.string.data_selection_done else R.string.data_batch_mode
                        )
                        binding.buttonToggleTrashMode.text = getString(
                            if (state.trashMode) R.string.data_exit_recycle_bin else R.string.data_recycle_bin
                        )
                        binding.buttonDeleteSelected.text = getString(
                            if (state.trashMode) R.string.data_delete_permanently_selected else R.string.data_delete_selected
                        )
                        binding.buttonRestoreSelected.isVisible = state.selectionMode && state.trashMode
                        binding.buttonUpdateSelectedCategory.isVisible = state.selectionMode && !state.trashMode
                        binding.buttonUpdateSelectedDate.isVisible = state.selectionMode && !state.trashMode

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

    private fun showCategoryPicker(categories: List<CategoryItem>) {
        if (categories.isEmpty()) {
            Toast.makeText(requireContext(), getString(R.string.data_no_categories), Toast.LENGTH_SHORT).show()
            return
        }
        val labels = categories.map { it.name }.toTypedArray()
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.data_update_selected_category)
            .setItems(labels) { _, which ->
                viewModel.updateSelectedCategory(categories[which].id)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showDatePicker() {
        val calendar = Calendar.getInstance()
        DatePickerDialog(
            requireContext(),
            { _, year, month, dayOfMonth ->
                val selected = Calendar.getInstance().apply {
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, dayOfMonth)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                viewModel.updateSelectedDate(selected.timeInMillis)
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        ).show()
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
