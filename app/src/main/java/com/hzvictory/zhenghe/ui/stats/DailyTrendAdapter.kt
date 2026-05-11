package com.hzvictory.zhenghe.ui.stats

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.hzvictory.zhenghe.databinding.ItemDailyTrendBinding
import com.hzvictory.zhenghe.utils.CurrencyUtils

class DailyTrendAdapter(
    private val currencySymbol: () -> String,
    private val onClick: (DailyTrendItem) -> Unit
) : ListAdapter<DailyTrendItem, DailyTrendAdapter.ViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        return ViewHolder(ItemDailyTrendBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(
        private val binding: ItemDailyTrendBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: DailyTrendItem) {
            binding.textDay.text = item.label
            binding.textIncome.text = "收入 ${CurrencyUtils.format(item.incomeInCent, currencySymbol())}"
            binding.textExpense.text = "支出 ${CurrencyUtils.format(item.expenseInCent, currencySymbol())}"
            binding.progressDayTotal.progress = item.progress
            binding.root.setOnClickListener { onClick(item) }
        }
    }

    private companion object {
        val DiffCallback = object : DiffUtil.ItemCallback<DailyTrendItem>() {
            override fun areItemsTheSame(oldItem: DailyTrendItem, newItem: DailyTrendItem): Boolean = oldItem.label == newItem.label
            override fun areContentsTheSame(oldItem: DailyTrendItem, newItem: DailyTrendItem): Boolean = oldItem == newItem
        }
    }
}
