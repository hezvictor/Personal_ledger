package com.hzvictory.zhenghe.data.export

import com.hzvictory.zhenghe.domain.model.CsvExportRow
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringWriter

class CsvExporterTest {
    @Test
    fun export_shouldWriteHeaderAndEscapedRows() {
        val writer = StringWriter()
        CsvExporter().export(
            rows = listOf(
                CsvExportRow("支出", "¥12.30", "餐饮", "2026-05-10", "午饭,奶茶"),
                CsvExportRow("收入", "¥8000.00", "工资", "2026-05-01", "月薪\"到账")
            ),
            writer = writer
        )

        val content = writer.toString()
        assertTrue(content.contains("交易类型,金额,类别,日期,备注"))
        assertTrue(content.contains("\"午饭,奶茶\""))
        assertTrue(content.contains("\"月薪\"\"到账\""))
    }
}
