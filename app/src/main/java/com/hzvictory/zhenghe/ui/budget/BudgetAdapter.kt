package com.hzvictory.zhenghe.ui.budget

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.hzvictory.zhenghe.databinding.ItemBudgetBinding
import com.hzvictory.zhenghe.domain.model.BudgetItem
import com.hzvictory.zhenghe.utils.CurrencyUtils

class BudgetAdapter(
    private val currencySymbol: () -> String,
    private val onClick: (BudgetItem) -> Unit
) : ListAdapter<BudgetItem, BudgetAdapter.ViewHolder>(DiffCallback) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        return ViewHolder(ItemBudgetBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(private val binding: ItemBudgetBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: BudgetItem) {
            binding.textCategory.text = item.categoryName
            binding.textAmount.text = CurrencyUtils.format(item.amountInCent, currencySymbol())
            binding.root.setOnClickListener { onClick(item) }
        }
    }

    private companion object {
        val DiffCallback = object : DiffUtil.ItemCallback<BudgetItem>() {
            override fun areItemsTheSame(oldItem: BudgetItem, newItem: BudgetItem): Boolean = oldItem.categoryId == newItem.categoryId
            override fun areContentsTheSame(oldItem: BudgetItem, newItem: BudgetItem): Boolean = oldItem == newItem
        }
    }
}
