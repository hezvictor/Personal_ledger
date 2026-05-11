package com.hzvictory.zhenghe.data.repository

import com.hzvictory.zhenghe.domain.model.CategoryTotal
import com.hzvictory.zhenghe.domain.model.MonthlyTotal
import com.hzvictory.zhenghe.domain.model.TransactionItem
import com.hzvictory.zhenghe.domain.model.TransactionSummary
import kotlinx.coroutines.flow.Flow

interface TransactionRepository {
    fun observeRecentTransactions(limit: Int = 15): Flow<List<TransactionItem>>
    fun observeTransactions(
        startMillis: Long?,
        endMillis: Long?,
        keyword: String,
        categoryId: Long?,
        deletedOnly: Boolean = false
    ): Flow<List<TransactionItem>>
    fun observeAvailableMonths(deletedOnly: Boolean = false): Flow<List<String>>
    fun observeSummary(startMillis: Long?, endMillis: Long?): Flow<TransactionSummary>
    fun observeExpenseCategoryTotals(startMillis: Long?, endMillis: Long?): Flow<List<CategoryTotal>>
    fun observeMonthlyTotals(startMillis: Long, limit: Int = 6): Flow<List<MonthlyTotal>>
    suspend fun getById(id: Long): TransactionItem?
    suspend fun insertOrUpdate(item: TransactionItem)
    suspend fun delete(id: Long)
    suspend fun delete(ids: List<Long>)
    suspend fun restore(ids: List<Long>)
    suspend fun hardDelete(ids: List<Long>)
    suspend fun updateCategory(ids: List<Long>, categoryId: Long)
    suspend fun updateDate(ids: List<Long>, dateMillis: Long)
    suspend fun exportRows(): List<TransactionItem>
    suspend fun getTransactionHistoryByNote(normalizedNote: String): List<TransactionItem>
    suspend fun migrateCategory(sourceCategoryId: Long, targetCategoryId: Long)
    suspend fun getExpenseValuesByCategory(categoryId: Long, startMillis: Long, endMillis: Long): List<Long>
    suspend fun getExpenseSum(startMillis: Long, endMillis: Long, categoryId: Long? = null): Long
}
