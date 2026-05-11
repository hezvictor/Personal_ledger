package com.hzvictory.zhenghe.app

import com.hzvictory.zhenghe.data.export.CsvExporter
import com.hzvictory.zhenghe.data.repository.TransactionRepository
import com.hzvictory.zhenghe.domain.model.CategoryTotal
import com.hzvictory.zhenghe.domain.model.MonthlyTotal
import com.hzvictory.zhenghe.domain.model.TransactionItem
import com.hzvictory.zhenghe.domain.model.TransactionSummary
import com.hzvictory.zhenghe.domain.model.TransactionType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringWriter

class TransactionExportServiceTest {
    @Test
    fun exportAll_shouldWriteLocalizedCsvRows() = runBlocking {
        val service = TransactionExportService(
            transactionRepository = object : TransactionRepository {
                override fun observeRecentTransactions(limit: Int): Flow<List<TransactionItem>> = flowOf(emptyList())
                override fun observeTransactions(
                    startMillis: Long?,
                    endMillis: Long?,
                    keyword: String,
                    categoryId: Long?,
                    deletedOnly: Boolean
                ): Flow<List<TransactionItem>> = flowOf(emptyList())
                override fun observeAvailableMonths(deletedOnly: Boolean): Flow<List<String>> = flowOf(emptyList())
                override fun observeSummary(startMillis: Long?, endMillis: Long?): Flow<TransactionSummary> = flowOf(TransactionSummary())
                override fun observeExpenseCategoryTotals(startMillis: Long?, endMillis: Long?): Flow<List<CategoryTotal>> = flowOf(emptyList())
                override fun observeMonthlyTotals(startMillis: Long, limit: Int): Flow<List<MonthlyTotal>> = flowOf(emptyList())
                override suspend fun getById(id: Long): TransactionItem? = null
                override suspend fun insertOrUpdate(item: TransactionItem) = Unit
                override suspend fun delete(id: Long) = Unit
                override suspend fun delete(ids: List<Long>) = Unit
                override suspend fun restore(ids: List<Long>) = Unit
                override suspend fun hardDelete(ids: List<Long>) = Unit
                override suspend fun updateCategory(ids: List<Long>, categoryId: Long) = Unit
                override suspend fun updateDate(ids: List<Long>, dateMillis: Long) = Unit
                override suspend fun exportRows(): List<TransactionItem> = listOf(
                    TransactionItem(1, TransactionType.EXPENSE, 2_500L, 1L, "餐饮", 1_700_000_000_000L, "午饭")
                )
                override suspend fun getTransactionHistoryByNote(normalizedNote: String): List<TransactionItem> = emptyList()
                override suspend fun migrateCategory(sourceCategoryId: Long, targetCategoryId: Long) = Unit
                override suspend fun getExpenseValuesByCategory(categoryId: Long, startMillis: Long, endMillis: Long): List<Long> = emptyList()
                override suspend fun getExpenseSum(startMillis: Long, endMillis: Long, categoryId: Long?): Long = 0L
            },
            csvExporter = CsvExporter()
        )

        val writer = StringWriter()
        service.exportAll(writer, "¥")

        val content = writer.toString()
        assertTrue(content.contains("支出"))
        assertTrue(content.contains("餐饮"))
        assertTrue(content.contains("¥25.00"))
    }
}
