package com.hzvictory.zhenghe.app

import com.hzvictory.zhenghe.data.export.CsvExporter
import com.hzvictory.zhenghe.data.repository.TransactionRepository
import com.hzvictory.zhenghe.domain.model.CsvExportRow
import com.hzvictory.zhenghe.domain.model.TransactionType
import com.hzvictory.zhenghe.utils.CurrencyUtils
import com.hzvictory.zhenghe.utils.DateUtils
import java.io.Writer

class TransactionExportService(
    private val transactionRepository: TransactionRepository,
    private val csvExporter: CsvExporter
) {
    suspend fun exportAll(writer: Writer, currencySymbol: String = "¥") {
        exportTransactions(writer, transactionRepository.exportRows(), currencySymbol)
    }

    fun exportTransactions(
        writer: Writer,
        transactions: List<com.hzvictory.zhenghe.domain.model.TransactionItem>,
        currencySymbol: String = "¥"
    ) {
        val rows = transactions.map {
            CsvExportRow(
                typeLabel = if (it.type == TransactionType.EXPENSE) "支出" else "收入",
                amountText = CurrencyUtils.format(it.amountInCent, currencySymbol),
                categoryName = it.categoryName.ifBlank { "未分类" },
                dateText = DateUtils.formatDate(it.dateMillis),
                note = it.note
            )
        }
        csvExporter.export(rows, writer)
    }
}
