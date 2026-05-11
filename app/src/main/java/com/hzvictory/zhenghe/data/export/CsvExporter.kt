package com.hzvictory.zhenghe.data.export

import com.hzvictory.zhenghe.domain.model.CsvExportRow
import java.io.Writer

class CsvExporter {
    fun export(rows: List<CsvExportRow>, writer: Writer) {
        writer.appendLine("交易类型,金额,类别,日期,备注")
        rows.forEach { row ->
            writer.appendLine(
                listOf(
                    row.typeLabel,
                    row.amountText,
                    row.categoryName,
                    row.dateText,
                    row.note
                ).joinToString(",") { escape(it) }
            )
        }
        writer.flush()
    }

    private fun escape(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }
}
