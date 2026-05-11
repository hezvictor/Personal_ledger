package com.hzvictory.zhenghe.ui.home

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.hzvictory.zhenghe.R
import com.hzvictory.zhenghe.databinding.ItemTransactionBinding
import com.hzvictory.zhenghe.domain.model.TransactionItem
import com.hzvictory.zhenghe.domain.model.TransactionType
import com.hzvictory.zhenghe.utils.CurrencyUtils
import com.hzvictory.zhenghe.utils.DateUtils

class TransactionAdapter(
    private val currencySymbol: () -> String,
    private val onClick: (TransactionItem) -> Unit,
    private val onLongClick: (TransactionItem) -> Unit
) : ListAdapter<TransactionItem, TransactionAdapter.TransactionViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TransactionViewHolder {
        val binding = ItemTransactionBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return TransactionViewHolder(binding)
    }

    override fun onBindViewHolder(holder: TransactionViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class TransactionViewHolder(
        private val binding: ItemTransactionBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: TransactionItem) {
            binding.textCategory.text = item.categoryName
            binding.textNote.text = if (item.note.isBlank()) binding.root.context.getString(R.string.empty_note) else item.note
            binding.textDate.text = DateUtils.formatDate(item.dateMillis)
            binding.textAmount.text = CurrencyUtils.format(item.amountInCent, currencySymbol())
            val color = if (item.type == TransactionType.EXPENSE) R.color.expense else R.color.income
            binding.viewTypeIndicator.setBackgroundResource(color)
            binding.root.setOnClickListener { onClick(item) }
            binding.root.setOnLongClickListener {
                onLongClick(item)
                true
            }
        }
    }

    private companion object {
        val DiffCallback = object : DiffUtil.ItemCallback<TransactionItem>() {
            override fun areItemsTheSame(oldItem: TransactionItem, newItem: TransactionItem): Boolean = oldItem.id == newItem.id
            override fun areContentsTheSame(oldItem: TransactionItem, newItem: TransactionItem): Boolean = oldItem == newItem
        }
    }
}
