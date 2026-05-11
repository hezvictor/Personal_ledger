package com.hzvictory.zhenghe.data.repository

import android.content.Context
import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.hzvictory.zhenghe.data.local.db.AppDatabase
import com.hzvictory.zhenghe.domain.model.CategoryItem
import com.hzvictory.zhenghe.domain.model.CategoryType
import com.hzvictory.zhenghe.domain.model.TransactionItem
import com.hzvictory.zhenghe.domain.model.TransactionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CategoryRepositoryImplTest {
    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    private lateinit var database: AppDatabase
    private lateinit var categoryRepository: CategoryRepositoryImpl
    private lateinit var transactionRepository: TransactionRepositoryImpl

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        categoryRepository = CategoryRepositoryImpl(database)
        transactionRepository = TransactionRepositoryImpl(database.transactionDao())
    }

    @After
    fun tearDown() {
        if (::database.isInitialized) {
            database.close()
        }
    }

    @Test
    fun save_shouldRejectDuplicateNormalizedName() = runBlocking {
        categoryRepository.save(
            CategoryItem(
                id = 0L,
                name = "餐饮",
                type = CategoryType.EXPENSE,
                icon = "restaurant",
                isDefault = false,
                isActive = true,
                sortOrder = 1
            )
        )

        var thrown: Throwable? = null
        try {
            categoryRepository.save(
                CategoryItem(
                    id = 0L,
                    name = " 餐饮 ",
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

        assertTrue(thrown is IllegalArgumentException)
        assertEquals(CategoryRepositoryImpl.DUPLICATE_CATEGORY_NAME, thrown?.message)
    }

    @Test
    fun migrateTransactionsAndDelete_shouldMoveRecordsAndRemoveSourceCategory() = runBlocking {
        val sourceId = categoryRepository.save(
            CategoryItem(0L, "交通", CategoryType.EXPENSE, "bus", false, true, 1)
        )
        val targetId = categoryRepository.save(
            CategoryItem(0L, "其他支出", CategoryType.EXPENSE, "category", false, true, 2)
        )
        transactionRepository.insertOrUpdate(
            TransactionItem(
                id = 0L,
                type = TransactionType.EXPENSE,
                amountInCent = 1_800L,
                categoryId = sourceId,
                categoryName = "交通",
                dateMillis = 1_700_000_000_000L,
                note = "打车"
            )
        )

        categoryRepository.migrateTransactionsAndDelete(sourceId, targetId)

        val rows = transactionRepository.observeTransactions(null, null, "", targetId).first()
        assertEquals(1, rows.size)
        assertEquals(targetId, rows.single().categoryId)
        assertNull(categoryRepository.getById(sourceId))
    }

    @Test
    fun deleteWithTransactions_shouldRemoveCategoryAndLinkedRows() = runBlocking {
        val categoryId = categoryRepository.save(
            CategoryItem(0L, "娱乐", CategoryType.EXPENSE, "sports_esports", false, true, 1)
        )
        transactionRepository.insertOrUpdate(
            TransactionItem(
                id = 0L,
                type = TransactionType.EXPENSE,
                amountInCent = 3_500L,
                categoryId = categoryId,
                categoryName = "娱乐",
                dateMillis = 1_700_000_000_000L,
                note = "电影"
            )
        )

        categoryRepository.deleteWithTransactions(categoryId)

        assertNull(categoryRepository.getById(categoryId))
        assertTrue(transactionRepository.observeTransactions(null, null, "", null).first().isEmpty())
    }
}
