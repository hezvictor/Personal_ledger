package com.hzvictory.zhenghe.data.repository

import com.hzvictory.zhenghe.data.local.dao.TransactionDao
import com.hzvictory.zhenghe.data.local.entity.TransactionEntity
import com.hzvictory.zhenghe.domain.model.CategoryTotal
import com.hzvictory.zhenghe.domain.model.MonthlyTotal
import com.hzvictory.zhenghe.domain.model.TransactionItem
import com.hzvictory.zhenghe.domain.model.TransactionSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class TransactionRepositoryImpl(
    private val transactionDao: TransactionDao
) : TransactionRepository {
    override fun observeRecentTransactions(limit: Int): Flow<List<TransactionItem>> {
        return transactionDao.observeRecentTransactions(limit).map { rows ->
            rows.map { row ->
                TransactionItem(
                    id = row.id,
                    type = row.type,
                    amountInCent = row.amountInCent,
                    categoryId = row.categoryId,
                    categoryName = row.categoryName,
                    dateMillis = row.dateMillis,
                    note = row.note,
                    deletedAt = row.deletedAt
                )
            }
        }
    }

    override fun observeTransactions(
        startMillis: Long?,
        endMillis: Long?,
        keyword: String,
        categoryId: Long?,
        deletedOnly: Boolean
    ): Flow<List<TransactionItem>> {
        return transactionDao.observeTransactions(startMillis, endMillis, keyword, categoryId, deletedOnly).map { rows ->
            rows.map { row ->
                TransactionItem(
                    id = row.id,
                    type = row.type,
                    amountInCent = row.amountInCent,
                    categoryId = row.categoryId,
                    categoryName = row.categoryName,
                    dateMillis = row.dateMillis,
                    note = row.note,
                    deletedAt = row.deletedAt
                )
            }
        }
    }

    override fun observeAvailableMonths(deletedOnly: Boolean): Flow<List<String>> {
        return transactionDao.observeAvailableMonths(deletedOnly)
    }

    override fun observeSummary(startMillis: Long?, endMillis: Long?): Flow<TransactionSummary> {
        return transactionDao.observeSummary(startMillis, endMillis).map { row ->
            TransactionSummary(
                incomeInCent = row.incomeInCent ?: 0L,
                expenseInCent = row.expenseInCent ?: 0L
            )
        }
    }

    override fun observeExpenseCategoryTotals(startMillis: Long?, endMillis: Long?): Flow<List<CategoryTotal>> {
        return transactionDao.observeExpenseCategoryTotals(startMillis, endMillis).map { rows ->
            rows.map { CategoryTotal(it.categoryId, it.categoryName, it.totalInCent) }
        }
    }

    override fun observeMonthlyTotals(startMillis: Long, limit: Int): Flow<List<MonthlyTotal>> {
        return transactionDao.observeMonthlyTotals(startMillis, limit).map { rows ->
            rows.reversed().map { MonthlyTotal(it.period, it.incomeInCent, it.expenseInCent) }
        }
    }

    override suspend fun getById(id: Long): TransactionItem? {
        return transactionDao.getById(id)?.let { entity ->
            TransactionItem(
                id = entity.id,
                type = entity.type,
                amountInCent = entity.amountInCent,
                categoryId = entity.categoryId,
                categoryName = "",
                dateMillis = entity.dateMillis,
                note = entity.note,
                deletedAt = entity.deletedAt
            )
        }
    }

    override suspend fun insertOrUpdate(item: TransactionItem) {
        val now = System.currentTimeMillis()
        val entity = TransactionEntity(
            id = item.id,
            type = item.type,
            amountInCent = item.amountInCent,
            categoryId = item.categoryId,
            dateMillis = item.dateMillis,
            note = item.note,
            createdAt = if (item.id == 0L) now else (transactionDao.getById(item.id)?.createdAt ?: now),
            updatedAt = now,
            deletedAt = item.deletedAt
        )
        if (item.id == 0L) {
            transactionDao.insert(entity)
        } else {
            transactionDao.update(entity)
        }
    }

    override suspend fun delete(id: Long) {
        delete(listOf(id))
    }

    override suspend fun delete(ids: List<Long>) {
        if (ids.isEmpty()) return
        val now = System.currentTimeMillis()
        transactionDao.softDeleteByIds(ids, now, now)
    }

    override suspend fun restore(ids: List<Long>) {
        if (ids.isEmpty()) return
        transactionDao.restoreByIds(ids, System.currentTimeMillis())
    }

    override suspend fun hardDelete(ids: List<Long>) {
        if (ids.isEmpty()) return
        transactionDao.deleteByIds(ids)
    }

    override suspend fun updateCategory(ids: List<Long>, categoryId: Long) {
        if (ids.isEmpty()) return
        transactionDao.updateCategoryByIds(ids, categoryId, System.currentTimeMillis())
    }

    override suspend fun updateDate(ids: List<Long>, dateMillis: Long) {
        if (ids.isEmpty()) return
        transactionDao.updateDateByIds(ids, dateMillis, System.currentTimeMillis())
    }

    override suspend fun exportRows(): List<TransactionItem> {
        return transactionDao.getAllExportRows().map {
            TransactionItem(
                id = it.id,
                type = it.type,
                amountInCent = it.amountInCent,
                categoryId = it.categoryId,
                categoryName = it.categoryName,
                dateMillis = it.dateMillis,
                note = it.note,
                deletedAt = it.deletedAt
            )
        }
    }

    override suspend fun getTransactionHistoryByNote(normalizedNote: String): List<TransactionItem> {
        return transactionDao.getTransactionsForNote(normalizedNote).map {
            TransactionItem(
                id = it.id,
                type = it.type,
                amountInCent = it.amountInCent,
                categoryId = it.categoryId,
                categoryName = "",
                dateMillis = it.dateMillis,
                note = it.note,
                deletedAt = it.deletedAt
            )
        }
    }

    override suspend fun migrateCategory(sourceCategoryId: Long, targetCategoryId: Long) {
        transactionDao.migrateCategory(sourceCategoryId, targetCategoryId)
    }

    override suspend fun getExpenseValuesByCategory(categoryId: Long, startMillis: Long, endMillis: Long): List<Long> {
        return transactionDao.getExpenseValuesByCategory(categoryId, startMillis, endMillis)
    }

    override suspend fun getExpenseSum(startMillis: Long, endMillis: Long, categoryId: Long?): Long {
        return transactionDao.getExpenseSum(startMillis, endMillis, categoryId)
    }
}
