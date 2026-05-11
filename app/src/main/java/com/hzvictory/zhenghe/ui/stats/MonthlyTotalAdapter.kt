package com.hzvictory.zhenghe.ui.stats

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.hzvictory.zhenghe.databinding.ItemMonthlyTotalBinding
import com.hzvictory.zhenghe.domain.model.MonthlyTotal
import com.hzvictory.zhenghe.utils.CurrencyUtils
import com.hzvictory.zhenghe.utils.DateUtils

class MonthlyTotalAdapter(
    private val currencySymbol: () -> String,
    private val onClick: (MonthlyTotal) -> Unit
) : ListAdapter<MonthlyTotal, MonthlyTotalAdapter.ViewHolder>(DiffCallback) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        return ViewHolder(ItemMonthlyTotalBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(private val binding: ItemMonthlyTotalBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: MonthlyTotal) {
            binding.textPeriod.text = DateUtils.formatYearMonthLabel(item.period)
            binding.textIncome.text = "收入 ${CurrencyUtils.format(item.incomeInCent, currencySymbol())}"
            binding.textExpense.text = "支出 ${CurrencyUtils.format(item.expenseInCent, currencySymbol())}"
            binding.root.setOnClickListener { onClick(item) }
        }
    }

    private companion object {
        val DiffCallback = object : DiffUtil.ItemCallback<MonthlyTotal>() {
            override fun areItemsTheSame(oldItem: MonthlyTotal, newItem: MonthlyTotal): Boolean = oldItem.period == newItem.period
            override fun areContentsTheSame(oldItem: MonthlyTotal, newItem: MonthlyTotal): Boolean = oldItem == newItem
        }
    }
}
