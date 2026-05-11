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
                name = "餐饮",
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
                note = "午饭",
                createdAt = 1L,
                updatedAt = 1L
            )
        )

        val rows = transactionDao.observeRecentTransactions(10).first()

        assertEquals(1, rows.size)
        assertEquals("餐饮", rows.first().categoryName)
    }

    @Test
    fun observeSummary_andMigrateCategory_shouldReturnExpectedValues() = runBlocking {
        val sourceId = categoryDao.insert(
            CategoryEntity(name = "交通", type = CategoryType.EXPENSE, icon = "bus", isDefault = true, isActive = true, sortOrder = 1)
        )
        val targetId = categoryDao.insert(
            CategoryEntity(name = "其他支出", type = CategoryType.EXPENSE, icon = "category", isDefault = true, isActive = true, sortOrder = 2)
        )
        val incomeCategoryId = categoryDao.insert(
            CategoryEntity(name = "工资", type = CategoryType.INCOME, icon = "payments", isDefault = true, isActive = true, sortOrder = 3)
        )

        transactionDao.insert(
            TransactionEntity(
                type = TransactionType.EXPENSE,
                amountInCent = 1_200L,
                categoryId = sourceId,
                dateMillis = 1_000L,
                note = "地铁",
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
                note = "工资",
                createdAt = 1L,
                updatedAt = 1L
            )
        )

        val summary = transactionDao.observeSummary(null, null).first()
        assertEquals(8_000L, summary.incomeInCent)
        assertEquals(1_200L, summary.expenseInCent)

        transactionDao.migrateCategory(sourceId, targetId)
        val rows = transactionDao.observeTransactions(null, null, "", targetId).first()
        assertEquals(1, rows.size)
        assertEquals(targetId, rows.single().categoryId)
    }

    @Test
    fun exportRowsAndExpenseQueries_shouldReturnExpectedData() = runBlocking {
        val categoryId = categoryDao.insert(
            CategoryEntity(name = "餐饮", type = CategoryType.EXPENSE, icon = "restaurant", isDefault = true, isActive = true, sortOrder = 1)
        )
        transactionDao.insert(
            TransactionEntity(
                type = TransactionType.EXPENSE,
                amountInCent = 1_000L,
                categoryId = categoryId,
                dateMillis = 10_000L,
                note = "早餐",
                createdAt = 1L,
                updatedAt = 1L
            )
        )
        transactionDao.insert(
            TransactionEntity(
                type = TransactionType.EXPENSE,
                amountInCent = 2_000L,
                categoryId = categoryId,
                dateMillis = 20_000L,
                note = "晚餐",
                createdAt = 1L,
                updatedAt = 1L
            )
        )

        val exportRows = transactionDao.getAllExportRows()
        val values = transactionDao.getExpenseValuesByCategory(categoryId, 0L, 30_000L)
        val sum = transactionDao.getExpenseSum(0L, 30_000L, categoryId)

        assertEquals(2, exportRows.size)
        assertEquals(listOf(2_000L, 1_000L), values)
        assertEquals(3_000L, sum)
    }
}
