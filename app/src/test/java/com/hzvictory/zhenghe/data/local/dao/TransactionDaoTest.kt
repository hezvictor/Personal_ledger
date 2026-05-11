package com.hzvictory.zhenghe.data.local.dao

import android.content.Context
import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.hzvictory.zhenghe.data.local.db.AppDatabase
import com.hzvictory.zhenghe.data.local.entity.CategoryEntity
import com.hzvictory.zhenghe.data.local.entity.TransactionEntity
import com.hzvictory.zhenghe.domain.model.CategoryType
import com.hzvictory.zhenghe.domain.model.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TransactionDaoTest {
    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    private lateinit var database: AppDatabase
    private lateinit var transactionDao: TransactionDao
    private lateinit var categoryDao: CategoryDao

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        transactionDao = database.transactionDao()
        categoryDao = database.categoryDao()
    }

    @After
    fun tearDown() {
        if (::database.isInitialized) {
            database.close()
        }
    }

    @Test
    fun observeRecentTransactions_shouldJoinCategoryNames() = runBlocking {
        val categoryId = categoryDao.insert(
            CategoryEntity(
                name = "Food",
                type = CategoryType.EXPENSE,
                icon = "restaurant",
                isDefault = true,
                isActive = true,
                sortOrder = 1
            )
        )
        transactionDao.insert(
            TransactionEntity(
                type = TransactionType.EXPENSE,
                amountInCent = 2_500L,
                categoryId = categoryId,
                dateMillis = 10_000L,
                note = "Lunch",
                createdAt = 1L,
                updatedAt = 1L
            )
        )

        val rows = transactionDao.observeRecentTransactions(10).first()

        assertEquals(1, rows.size)
        assertEquals("Food", rows.first().categoryName)
        assertNull(rows.first().deletedAt)
    }

    @Test
    fun observeSummary_andMigrateCategory_shouldReturnExpectedValues() = runBlocking {
        val sourceId = categoryDao.insert(
            CategoryEntity(name = "Transport", type = CategoryType.EXPENSE, icon = "bus", isDefault = true, isActive = true, sortOrder = 1)
        )
        val targetId = categoryDao.insert(
            CategoryEntity(name = "Other", type = CategoryType.EXPENSE, icon = "category", isDefault = true, isActive = true, sortOrder = 2)
        )
        val incomeCategoryId = categoryDao.insert(
            CategoryEntity(name = "Salary", type = CategoryType.INCOME, icon = "payments", isDefault = true, isActive = true, sortOrder = 3)
        )

        transactionDao.insert(
            TransactionEntity(
                type = TransactionType.EXPENSE,
                amountInCent = 1_200L,
                categoryId = sourceId,
                dateMillis = 1_000L,
                note = "Subway",
                createdAt = 1L,
                updatedAt = 1L
            )
        )
        transactionDao.insert(
            TransactionEntity(
                type = TransactionType.INCOME,
                amountInCent = 8_000L,
                categoryId = incomeCategoryId,
                dateMillis = 2_000L,
                note = "Salary",
                createdAt = 1L,
                updatedAt = 1L
            )
        )

        val summary = transactionDao.observeSummary(null, null).first()
        assertEquals(8_000L, summary.incomeInCent)
        assertEquals(1_200L, summary.expenseInCent)

        transactionDao.migrateCategory(sourceId, targetId)
        val rows = transactionDao.observeTransactions(null, null, "", targetId, false).first()
        assertEquals(1, rows.size)
        assertEquals(targetId, rows.single().categoryId)
    }

    @Test
    fun softDelete_restore_andHardDelete_shouldAffectQueryResults() = runBlocking {
        val categoryId = categoryDao.insert(
            CategoryEntity(name = "Food", type = CategoryType.EXPENSE, icon = "restaurant", isDefault = true, isActive = true, sortOrder = 1)
        )
        val firstId = transactionDao.insert(
            TransactionEntity(
                type = TransactionType.EXPENSE,
                amountInCent = 1_000L,
                categoryId = categoryId,
                dateMillis = 10_000L,
                note = "Breakfast",
                createdAt = 1L,
                updatedAt = 1L
            )
        )
        val secondId = transactionDao.insert(
            TransactionEntity(
                type = TransactionType.EXPENSE,
                amountInCent = 2_000L,
                categoryId = categoryId,
                dateMillis = 20_000L,
                note = "Dinner",
                createdAt = 1L,
                updatedAt = 1L
            )
        )

        transactionDao.softDeleteByIds(listOf(secondId), deletedAt = 99L, updatedAt = 99L)

        val activeRows = transactionDao.observeTransactions(null, null, "", null, false).first()
        val deletedRows = transactionDao.observeTransactions(null, null, "", null, true).first()
        val activeMonths = transactionDao.observeAvailableMonths(false).first()
        val deletedMonths = transactionDao.observeAvailableMonths(true).first()

        assertEquals(listOf(firstId), activeRows.map { it.id })
        assertEquals(listOf(secondId), deletedRows.map { it.id })
        assertEquals(listOf("1970-01"), activeMonths)
        assertEquals(listOf("1970-01"), deletedMonths)
        assertEquals(1, transactionDao.getAllExportRows().size)

        transactionDao.restoreByIds(listOf(secondId), updatedAt = 100L)
        assertEquals(2, transactionDao.observeTransactions(null, null, "", null, false).first().size)

        transactionDao.deleteByIds(listOf(firstId))
        val remaining = transactionDao.observeTransactions(null, null, "", null, false).first()
        assertEquals(listOf(secondId), remaining.map { it.id })
    }

    @Test
    fun exportRowsAndExpenseQueries_shouldIgnoreDeletedData() = runBlocking {
        val categoryId = categoryDao.insert(
            CategoryEntity(name = "Food", type = CategoryType.EXPENSE, icon = "restaurant", isDefault = true, isActive = true, sortOrder = 1)
        )
        val activeId = transactionDao.insert(
            TransactionEntity(
                type = TransactionType.EXPENSE,
                amountInCent = 1_000L,
                categoryId = categoryId,
                dateMillis = 10_000L,
                note = "Breakfast",
                createdAt = 1L,
                updatedAt = 1L
            )
        )
        val deletedId = transactionDao.insert(
            TransactionEntity(
                type = TransactionType.EXPENSE,
                amountInCent = 2_000L,
                categoryId = categoryId,
                dateMillis = 20_000L,
                note = "Dinner",
                createdAt = 1L,
                updatedAt = 1L
            )
        )
        transactionDao.softDeleteByIds(listOf(deletedId), deletedAt = 50L, updatedAt = 50L)

        val exportRows = transactionDao.getAllExportRows()
        val values = transactionDao.getExpenseValuesByCategory(categoryId, 0L, 30_000L)
        val sum = transactionDao.getExpenseSum(0L, 30_000L, categoryId)

        assertEquals(listOf(activeId), exportRows.map { it.id })
        assertEquals(listOf(1_000L), values)
        assertEquals(1_000L, sum)
    }
}
