package com.hzvictory.zhenghe.ui.category

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.hzvictory.zhenghe.R
import com.hzvictory.zhenghe.databinding.ItemCategoryManageBinding
import com.hzvictory.zhenghe.domain.model.CategoryItem
import com.hzvictory.zhenghe.domain.model.CategoryType

data class CategoryManageUiItem(
    val item: CategoryItem,
    val usageCount: Int,
    val canMoveUp: Boolean,
    val canMoveDown: Boolean
)

class CategoryManageAdapter(
    private val onEditClick: (CategoryManageUiItem) -> Unit,
    private val onDeleteClick: (CategoryManageUiItem) -> Unit,
    private val onToggleActiveClick: (CategoryManageUiItem) -> Unit,
    private val onMoveUpClick: (CategoryManageUiItem) -> Unit,
    private val onMoveDownClick: (CategoryManageUiItem) -> Unit
) : ListAdapter<CategoryManageUiItem, CategoryManageAdapter.ViewHolder>(DiffCallback) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        return ViewHolder(ItemCategoryManageBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(
        private val binding: ItemCategoryManageBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(uiItem: CategoryManageUiItem) {
            val item = uiItem.item
            binding.textName.text = item.name
            binding.textType.text = if (item.type == CategoryType.EXPENSE) {
                binding.root.context.getString(R.string.category_type_expense_text)
            } else {
                binding.root.context.getString(R.string.category_type_income_text)
            }
            binding.textUsageStatus.text = if (uiItem.usageCount == 0) {
                binding.root.context.getString(R.string.category_usage_unused)
            } else {
                binding.root.context.getString(R.string.category_usage_used, uiItem.usageCount)
            }
            binding.textStatus.text = if (item.isActive) {
                binding.root.context.getString(R.string.category_status_active)
            } else {
                binding.root.context.getString(R.string.category_status_inactive)
            }
            binding.textMeta.text = if (item.isDefault) {
                binding.root.context.getString(R.string.category_default_tag)
            } else {
                binding.root.context.getString(R.string.category_custom_tag)
            }
            binding.buttonToggleActive.text = if (item.isActive) {
                binding.root.context.getString(R.string.deactivate)
            } else {
                binding.root.context.getString(R.string.activate)
            }
            binding.buttonMoveUp.isEnabled = uiItem.canMoveUp
            binding.buttonMoveDown.isEnabled = uiItem.canMoveDown
            binding.buttonEdit.setOnClickListener { onEditClick(uiItem) }
            binding.buttonDelete.setOnClickListener { onDeleteClick(uiItem) }
            binding.buttonToggleActive.setOnClickListener { onToggleActiveClick(uiItem) }
            binding.buttonMoveUp.setOnClickListener { onMoveUpClick(uiItem) }
            binding.buttonMoveDown.setOnClickListener { onMoveDownClick(uiItem) }
        }
    }

    private companion object {
        val DiffCallback = object : DiffUtil.ItemCallback<CategoryManageUiItem>() {
            override fun areItemsTheSame(oldItem: CategoryManageUiItem, newItem: CategoryManageUiItem): Boolean {
                return oldItem.item.id == newItem.item.id
            }

            override fun areContentsTheSame(oldItem: CategoryManageUiItem, newItem: CategoryManageUiItem): Boolean {
                return oldItem == newItem
            }
        }
    }
}
