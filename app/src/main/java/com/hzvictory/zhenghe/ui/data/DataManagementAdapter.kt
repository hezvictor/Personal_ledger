package com.hzvictory.zhenghe.ui.data

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.hzvictory.zhenghe.databinding.ItemDataManagementTransactionBinding
import com.hzvictory.zhenghe.domain.model.TransactionItem
import com.hzvictory.zhenghe.domain.model.TransactionType
import com.hzvictory.zhenghe.utils.CurrencyUtils
import com.hzvictory.zhenghe.utils.DateUtils

class DataManagementAdapter(
    private val currencySymbol: () -> String,
    private val onEdit: (TransactionItem) -> Unit,
    private val onDelete: (TransactionItem) -> Unit
) : ListAdapter<TransactionItem, DataManagementAdapter.ViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        return ViewHolder(
            ItemDataManagementTransactionBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        )
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(
        private val binding: ItemDataManagementTransactionBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: TransactionItem) {
            binding.textCategory.text = item.categoryName
            binding.textNote.text = item.note.ifBlank { "无备注" }
            binding.textDate.text = DateUtils.formatDate(item.dateMillis)
            binding.textAmount.text = CurrencyUtils.format(item.amountInCent, currencySymbol())
            binding.textType.text = if (item.type == TransactionType.EXPENSE) "支出" else "收入"
            binding.buttonEdit.setOnClickListener { onEdit(item) }
            binding.buttonDelete.setOnClickListener { onDelete(item) }
        }
    }

    private companion object {
        val DiffCallback = object : DiffUtil.ItemCallback<TransactionItem>() {
            override fun areItemsTheSame(oldItem: TransactionItem, newItem: TransactionItem): Boolean = oldItem.id == newItem.id
            override fun areContentsTheSame(oldItem: TransactionItem, newItem: TransactionItem): Boolean = oldItem == newItem
        }
    }
}
