package com.hzvictory.zhenghe.ui.category

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.hzvictory.zhenghe.databinding.ItemCategoryManageBinding
import com.hzvictory.zhenghe.domain.model.CategoryItem
import com.hzvictory.zhenghe.domain.model.CategoryType

class CategoryManageAdapter(
    private val onEditClick: (CategoryItem) -> Unit,
    private val onDeleteClick: (CategoryItem) -> Unit
) : ListAdapter<CategoryItem, CategoryManageAdapter.ViewHolder>(DiffCallback) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        return ViewHolder(ItemCategoryManageBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(private val binding: ItemCategoryManageBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: CategoryItem) {
            binding.textName.text = item.name
            binding.textType.text = if (item.type == CategoryType.EXPENSE) "支出类别" else "收入类别"
            binding.buttonEdit.setOnClickListener { onEditClick(item) }
            binding.buttonDelete.setOnClickListener { onDeleteClick(item) }
        }
    }

    private companion object {
        val DiffCallback = object : DiffUtil.ItemCallback<CategoryItem>() {
            override fun areItemsTheSame(oldItem: CategoryItem, newItem: CategoryItem): Boolean = oldItem.id == newItem.id
            override fun areContentsTheSame(oldItem: CategoryItem, newItem: CategoryItem): Boolean = oldItem == newItem
        }
    }
}
