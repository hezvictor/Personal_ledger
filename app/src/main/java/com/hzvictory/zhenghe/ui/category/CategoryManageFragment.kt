package com.hzvictory.zhenghe.ui.category

import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.hzvictory.zhenghe.R
import com.hzvictory.zhenghe.databinding.FragmentCategoryManageBinding
import com.hzvictory.zhenghe.domain.model.CategoryItem
import com.hzvictory.zhenghe.domain.model.CategoryType
import com.hzvictory.zhenghe.ui.common.appContainer
import com.hzvictory.zhenghe.ui.common.navigateUpInApp
import com.hzvictory.zhenghe.ui.common.setupDetailToolbar
import kotlinx.coroutines.launch

class CategoryManageFragment : Fragment(R.layout.fragment_category_manage) {
    private var _binding: FragmentCategoryManageBinding? = null
    private val binding get() = _binding!!
    private var latestCategories: List<CategoryItem> = emptyList()

    private val iconOptions = listOf(
        "restaurant",
        "directions_bus",
        "shopping_bag",
        "home",
        "sports_esports",
        "medical_services",
        "school",
        "volunteer_activism",
        "payments",
        "workspace_premium",
        "trending_up",
        "category"
    )

    private val viewModel: CategoryManageViewModel by viewModels {
        CategoryManageViewModel.factory(appContainer.categoryRepository)
    }

    private val adapter by lazy {
        CategoryManageAdapter(
            onEditClick = { showEditDialog(it.item) },
            onDeleteClick = { viewModel.requestDelete(it.item) },
            onToggleActiveClick = { viewModel.toggleCategoryActive(it.item) },
            onMoveUpClick = { viewModel.moveCategory(it.item, moveUp = true) },
            onMoveDownClick = { viewModel.moveCategory(it.item, moveUp = false) }
        )
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentCategoryManageBinding.bind(view)
        setupDetailToolbar(binding.toolbarCategoryManage)
        binding.recyclerCategories.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerCategories.adapter = adapter
        binding.buttonAddCategory.setOnClickListener { showEditDialog(null) }
        binding.buttonCloseCategoryManage.setOnClickListener { navigateUpInApp() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.uiItems.collect { items ->
                        latestCategories = items.map { it.item }
                        adapter.submitList(items)
                    }
                }
                launch {
                    viewModel.events.collect(::handleEvent)
                }
            }
        }
    }

    private fun handleEvent(event: CategoryManageEvent) {
        when (event) {
            is CategoryManageEvent.Message -> {
                Toast.makeText(requireContext(), event.value, Toast.LENGTH_SHORT).show()
            }

            is CategoryManageEvent.ConfirmDeleteUnused -> {
                showDeleteUnusedDialog(event.item)
            }

            is CategoryManageEvent.ConfirmDeleteInUse -> {
                showDeleteInUseDialog(event.item, event.usageCount, event.migrationTargets)
            }
        }
    }

    private fun showDeleteUnusedDialog(item: CategoryItem) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.delete_category_title)
            .setMessage(getString(R.string.delete_unused_category_message, item.name))
            .setPositiveButton(R.string.delete) { _, _ ->
                viewModel.deleteUnused(item)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showDeleteInUseDialog(item: CategoryItem, usageCount: Int, targets: List<CategoryItem>) {
        if (targets.isEmpty()) {
            AlertDialog.Builder(requireContext())
                .setTitle(R.string.delete_category_title)
                .setMessage(getString(R.string.delete_in_use_category_no_target_message, item.name, usageCount))
                .setPositiveButton(R.string.delete_category_with_records) { _, _ ->
                    showDeleteWithTransactionsConfirm(item, usageCount)
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
            return
        }

        AlertDialog.Builder(requireContext())
            .setTitle(R.string.delete_category_title)
            .setMessage(getString(R.string.delete_in_use_category_message, item.name, usageCount))
            .setPositiveButton(R.string.migrate_then_delete) { _, _ ->
                showMigrationDialog(item, targets, usageCount)
            }
            .setNeutralButton(R.string.delete_category_with_records) { _, _ ->
                showDeleteWithTransactionsConfirm(item, usageCount)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showDeleteWithTransactionsConfirm(item: CategoryItem, usageCount: Int) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.delete_category_title)
            .setMessage(getString(R.string.delete_in_use_category_confirm_message, item.name, usageCount))
            .setPositiveButton(R.string.continue_delete) { _, _ ->
                viewModel.deleteWithTransactions(item)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showMigrationDialog(item: CategoryItem, targets: List<CategoryItem>, usageCount: Int) {
        val spinner = Spinner(requireContext()).apply {
            adapter = ArrayAdapter(
                requireContext(),
                android.R.layout.simple_spinner_dropdown_item,
                targets.map { it.name }
            )
        }
        val container = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 20)
            addView(spinner)
        }

        AlertDialog.Builder(requireContext())
            .setTitle(R.string.migrate_category_title)
            .setMessage(getString(R.string.migrate_category_message, item.name, usageCount))
            .setView(container)
            .setPositiveButton(R.string.migrate_then_delete) { _, _ ->
                val target = targets.getOrNull(spinner.selectedItemPosition)
                viewModel.migrateAndDelete(item, target?.id)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showEditDialog(item: CategoryItem?) {
        val container = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 20)
        }
        val nameInput = EditText(requireContext()).apply {
            hint = getString(R.string.category_name_hint)
            setText(item?.name.orEmpty())
        }
        val typeSpinner = Spinner(requireContext()).apply {
            adapter = ArrayAdapter(
                requireContext(),
                android.R.layout.simple_spinner_dropdown_item,
                listOf(getString(R.string.transaction_type_expense), getString(R.string.transaction_type_income))
            )
            setSelection(if (item?.type == CategoryType.INCOME) 1 else 0)
        }
        val iconSpinner = Spinner(requireContext()).apply {
            adapter = ArrayAdapter(
                requireContext(),
                android.R.layout.simple_spinner_dropdown_item,
                iconOptions
            )
            setSelection(iconOptions.indexOf(item?.icon ?: "category").coerceAtLeast(0))
        }
        container.addView(nameInput)
        container.addView(typeSpinner)
        container.addView(iconSpinner)
        AlertDialog.Builder(requireContext())
            .setTitle(if (item == null) getString(R.string.add_category) else getString(R.string.edit_category_title))
            .setView(container)
            .setPositiveButton(R.string.save) { _, _ ->
                val type = if (typeSpinner.selectedItemPosition == 1) CategoryType.INCOME else CategoryType.EXPENSE
                val nextSortOrder = item?.sortOrder ?: (latestCategories.count { it.type == type } + 1)
                viewModel.saveCategory(
                    id = item?.id ?: 0L,
                    name = nameInput.text.toString(),
                    type = type,
                    icon = iconOptions[iconSpinner.selectedItemPosition],
                    sortOrder = nextSortOrder
                )
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
