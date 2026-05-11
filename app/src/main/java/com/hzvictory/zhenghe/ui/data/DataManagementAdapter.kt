package com.hzvictory.zhenghe.ui.data

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.hzvictory.zhenghe.R
import com.hzvictory.zhenghe.databinding.ItemDataManagementTransactionBinding
import com.hzvictory.zhenghe.domain.model.TransactionItem
import com.hzvictory.zhenghe.domain.model.TransactionType
import com.hzvictory.zhenghe.utils.CurrencyUtils
import com.hzvictory.zhenghe.utils.DateUtils

class DataManagementAdapter(
    private val currencySymbol: () -> String,
    private val onEdit: (TransactionItem) -> Unit,
    private val onDelete: (TransactionItem) -> Unit,
    private val onRestore: (TransactionItem) -> Unit,
    private val onToggleSelection: (TransactionItem) -> Unit
) : ListAdapter<TransactionItem, DataManagementAdapter.ViewHolder>(DiffCallback) {
    var selectionMode: Boolean = false
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    var selectedIds: Set<Long> = emptySet()
        set(value) {
            field = value
            notifyDataSetChanged()
        }

    var trashMode: Boolean = false
        set(value) {
            field = value
            notifyDataSetChanged()
        }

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
            val context = binding.root.context
            binding.textCategory.text = item.categoryName
            binding.textNote.text = item.note.ifBlank { context.getString(R.string.empty_note) }
            binding.textDate.text = DateUtils.formatDate(item.dateMillis)
            binding.textAmount.text = CurrencyUtils.format(item.amountInCent, currencySymbol())
            binding.textType.text = if (item.type == TransactionType.EXPENSE) {
                context.getString(R.string.transaction_type_expense)
            } else {
                context.getString(R.string.transaction_type_income)
            }

            binding.buttonEdit.visibility = if (selectionMode) View.GONE else View.VISIBLE
            binding.buttonDelete.visibility = if (selectionMode) View.GONE else View.VISIBLE
            binding.buttonSelect.visibility = if (selectionMode) View.VISIBLE else View.GONE
            binding.buttonSelect.text = if (selectedIds.contains(item.id)) {
                context.getString(R.string.data_selected)
            } else {
                context.getString(R.string.data_select)
            }

            if (trashMode) {
                binding.buttonEdit.text = context.getString(R.string.data_restore)
                binding.buttonDelete.text = context.getString(R.string.data_delete_permanently)
                binding.buttonEdit.setOnClickListener { onRestore(item) }
            } else {
                binding.buttonEdit.text = context.getString(R.string.edit_label)
                binding.buttonDelete.text = context.getString(R.string.delete)
                binding.buttonEdit.setOnClickListener { onEdit(item) }
            }
            binding.buttonDelete.setOnClickListener { onDelete(item) }
            binding.buttonSelect.setOnClickListener { onToggleSelection(item) }
            binding.root.setOnClickListener {
                when {
                    selectionMode -> onToggleSelection(item)
                    trashMode -> Unit
                    else -> onEdit(item)
                }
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
