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

    private val viewModel: CategoryManageViewModel by viewModels {
        CategoryManageViewModel.factory(appContainer.categoryRepository)
    }

    private val adapter by lazy {
        CategoryManageAdapter(
            onEditClick = { showEditDialog(it) },
            onDeleteClick = { viewModel.requestDelete(it) }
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
                    viewModel.categories.collect(adapter::submitList)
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
            .setTitle("删除类别")
            .setMessage("类别“${item.name}”当前没有关联数据，确认删除吗？")
            .setPositiveButton(R.string.delete) { _, _ ->
                viewModel.deleteUnused(item)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showDeleteInUseDialog(item: CategoryItem, usageCount: Int, targets: List<CategoryItem>) {
        if (targets.isEmpty()) {
            AlertDialog.Builder(requireContext())
                .setTitle("删除类别")
                .setMessage("类别“${item.name}”正在被 $usageCount 条记录使用，当前没有可迁移的同类型类别。是否同时删除该类别和这些记录？")
                .setPositiveButton("删除类别和记录") { _, _ ->
                    viewModel.deleteWithTransactions(item)
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
            return
        }

        val options = arrayOf("删除类别和关联记录", "迁移记录到其他类别后删除")
        AlertDialog.Builder(requireContext())
            .setTitle("删除类别")
            .setMessage("类别“${item.name}”正在被 $usageCount 条记录使用，请选择处理方式。")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showDeleteWithTransactionsConfirm(item, usageCount)
                    1 -> showMigrationDialog(item, targets, usageCount)
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showDeleteWithTransactionsConfirm(item: CategoryItem, usageCount: Int) {
        AlertDialog.Builder(requireContext())
            .setTitle("确认删除")
            .setMessage("删除类别“${item.name}”后，会同时删除关联的 $usageCount 条记录，且无法恢复。是否继续？")
            .setPositiveButton("继续删除") { _, _ ->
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
            .setTitle("迁移后删除")
            .setMessage("类别“${item.name}”正在被 $usageCount 条记录使用。请选择新的归属类别。")
            .setView(container)
            .setPositiveButton("迁移并删除") { _, _ ->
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
            hint = "请输入类别名称"
            setText(item?.name.orEmpty())
        }
        val spinner = Spinner(requireContext()).apply {
            adapter = ArrayAdapter(
                requireContext(),
                android.R.layout.simple_spinner_dropdown_item,
                listOf(getString(R.string.transaction_type_expense), getString(R.string.transaction_type_income))
            )
            setSelection(if (item?.type == CategoryType.INCOME) 1 else 0)
        }
        container.addView(nameInput)
        container.addView(spinner)
        AlertDialog.Builder(requireContext())
            .setTitle(if (item == null) getString(R.string.add_category) else getString(R.string.edit_category_title))
            .setView(container)
            .setPositiveButton(R.string.save) { _, _ ->
                val type = if (spinner.selectedItemPosition == 1) CategoryType.INCOME else CategoryType.EXPENSE
                val nextSortOrder = item?.sortOrder ?: (viewModel.categories.value.count { it.type == type } + 1)
                viewModel.saveCategory(
                    id = item?.id ?: 0L,
                    name = nameInput.text.toString(),
                    type = type,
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
