package com.hzvictory.zhenghe.data.local.dao

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.hzvictory.zhenghe.data.local.db.AppDatabase
import com.hzvictory.zhenghe.data.local.entity.CategoryEntity
import com.hzvictory.zhenghe.data.local.entity.TransactionEntity
import com.hzvictory.zhenghe.domain.model.CategoryType
import com.hzvictory.zhenghe.domain.model.TransactionType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CategoryDaoTest {
    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    private lateinit var database: AppDatabase
    private lateinit var categoryDao: CategoryDao
    private lateinit var transactionDao: TransactionDao

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        categoryDao = database.categoryDao()
        transactionDao = database.transactionDao()
    }

    @After
    fun tearDown() {
        if (::database.isInitialized) {
            database.close()
        }
    }

    @Test
    fun insert_shouldEnforceUniqueNormalizedName() = runBlocking {
        categoryDao.insert(
            CategoryEntity(
                name = "餐饮",
                nameNormalized = "餐饮",
                type = CategoryType.EXPENSE,
                icon = "restaurant",
                isDefault = false,
                isActive = true,
                sortOrder = 1
            )
        )

        var thrown: Throwable? = null
        try {
            categoryDao.insert(
                CategoryEntity(
                    name = " 餐饮 ",
                    nameNormalized = "餐饮",
                    type = CategoryType.EXPENSE,
                    icon = "restaurant",
                    isDefault = false,
                    isActive = true,
                    sortOrder = 2
                )
            )
        } catch (throwable: Throwable) {
            thrown = throwable
        }

        assertTrue(thrown is SQLiteConstraintException)
    }

    @Test
    fun existsByNameNormalizedAndDelete_shouldReflectDatabaseState() = runBlocking {
        val categoryId = categoryDao.insert(
            CategoryEntity(
                name = "交通",
                nameNormalized = "交通",
                type = CategoryType.EXPENSE,
                icon = "directions_bus",
                isDefault = false,
                isActive = true,
                sortOrder = 1
            )
        )

        assertTrue(categoryDao.existsByNameNormalized("交通", 0L))
        assertFalse(categoryDao.existsByNameNormalized("交通", categoryId))

        categoryDao.deleteById(categoryId)

        assertEquals(null, categoryDao.getById(categoryId))
    }

    @Test
    fun countLinkedTransactions_shouldReturnUsageCount() = runBlocking {
        val categoryId = categoryDao.insert(
            CategoryEntity(
                name = "购物",
                nameNormalized = "购物",
                type = CategoryType.EXPENSE,
                icon = "shopping_bag",
                isDefault = false,
                isActive = true,
                sortOrder = 1
            )
        )
        transactionDao.insert(
            TransactionEntity(
                type = TransactionType.EXPENSE,
                amountInCent = 6_600L,
                categoryId = categoryId,
                dateMillis = 1_700_000_000_000L,
                note = "日用品",
                createdAt = 1L,
                updatedAt = 1L
            )
        )

        assertEquals(1, categoryDao.countLinkedTransactions(categoryId))
    }
}
