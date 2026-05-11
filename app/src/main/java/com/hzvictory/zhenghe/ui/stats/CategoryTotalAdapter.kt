package com.hzvictory.zhenghe.ui.stats

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.hzvictory.zhenghe.databinding.ItemCategoryTotalBinding
import com.hzvictory.zhenghe.domain.model.CategoryTotal
import com.hzvictory.zhenghe.utils.CurrencyUtils

class CategoryTotalAdapter(
    private val currencySymbol: () -> String,
    private val onClick: (CategoryTotal) -> Unit
) : ListAdapter<CategoryTotal, CategoryTotalAdapter.ViewHolder>(DiffCallback) {
    private var maxValue: Long = 1L

    override fun submitList(list: List<CategoryTotal>?) {
        maxValue = list?.maxOfOrNull { it.totalInCent } ?: 1L
        super.submitList(list)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        return ViewHolder(ItemCategoryTotalBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(private val binding: ItemCategoryTotalBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: CategoryTotal) {
            binding.textName.text = item.categoryName
            binding.textAmount.text = CurrencyUtils.format(item.totalInCent, currencySymbol())
            binding.progressRatio.progress = ((item.totalInCent.toFloat() / maxValue.toFloat()) * 100).toInt().coerceIn(0, 100)
            binding.root.setOnClickListener { onClick(item) }
        }
    }

    private companion object {
        val DiffCallback = object : DiffUtil.ItemCallback<CategoryTotal>() {
            override fun areItemsTheSame(oldItem: CategoryTotal, newItem: CategoryTotal): Boolean = oldItem.categoryId == newItem.categoryId
            override fun areContentsTheSame(oldItem: CategoryTotal, newItem: CategoryTotal): Boolean = oldItem == newItem
        }
    }
}
