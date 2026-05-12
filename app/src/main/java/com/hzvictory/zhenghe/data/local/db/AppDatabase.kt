package com.hzvictory.zhenghe.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.RoomDatabase.Callback
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.hzvictory.zhenghe.data.local.converter.EnumConverter
import com.hzvictory.zhenghe.data.local.dao.AiMonthlyInsightDao
import com.hzvictory.zhenghe.data.local.dao.BudgetDao
import com.hzvictory.zhenghe.data.local.dao.CategoryDao
import com.hzvictory.zhenghe.data.local.dao.FeedbackDao
import com.hzvictory.zhenghe.data.local.dao.TransactionDao
import com.hzvictory.zhenghe.data.local.entity.AiMonthlyInsightEntity
import com.hzvictory.zhenghe.data.local.entity.BudgetEntity
import com.hzvictory.zhenghe.data.local.entity.CategoryEntity
import com.hzvictory.zhenghe.data.local.entity.FeedbackSampleEntity
import com.hzvictory.zhenghe.data.local.entity.TransactionEntity
import com.hzvictory.zhenghe.data.repository.CategoryRepositoryImpl

@Database(
    entities = [
        TransactionEntity::class,
        CategoryEntity::class,
        BudgetEntity::class,
        FeedbackSampleEntity::class,
        AiMonthlyInsightEntity::class
    ],
    version = 6,
    exportSchema = false
)
@TypeConverters(EnumConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun categoryDao(): CategoryDao
    abstract fun budgetDao(): BudgetDao
    abstract fun feedbackDao(): FeedbackDao
    abstract fun aiMonthlyInsightDao(): AiMonthlyInsightDao

    companion object {
        const val DB_NAME = "finance_assistant.db"

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DB_NAME
                )
                    .fallbackToDestructiveMigration(false)
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                    .addCallback(SeedCallback())
                    .build()
                    .also { INSTANCE = it }
            }
        }

        fun closeInstance() {
            INSTANCE?.close()
            INSTANCE = null
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE categories ADD COLUMN nameNormalized TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    UPDATE categories
                    SET nameNormalized = CASE
                        WHEN TRIM(name) = '' THEN 'category_' || id
                        ELSE LOWER(TRIM(name))
                    END
                    WHERE nameNormalized = ''
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    UPDATE categories
                    SET nameNormalized = nameNormalized || '_' || id
                    WHERE id NOT IN (
                        SELECT MIN(id)
                        FROM categories
                        GROUP BY nameNormalized
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_categories_nameNormalized ON categories(nameNormalized)")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN deletedAt INTEGER")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN merchantName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE transactions ADD COLUMN paymentMethod TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE transactions ADD COLUMN sourceText TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE transactions ADD COLUMN aiGenerated INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS ai_monthly_insights (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        yearMonth TEXT NOT NULL,
                        summary TEXT NOT NULL,
                        highlightsJson TEXT NOT NULL,
                        risksJson TEXT NOT NULL,
                        actionsJson TEXT NOT NULL,
                        generatedAt INTEGER NOT NULL,
                        modelName TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_ai_monthly_insights_yearMonth ON ai_monthly_insights(yearMonth)"
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                repairCategoryName(db, "椁愰ギ", "餐饮")
                repairCategoryName(db, "浜ら€?", "交通")
                repairCategoryName(db, "璐墿", "购物")
                repairCategoryName(db, "灞呬綇", "居住")
                repairCategoryName(db, "濞变箰", "娱乐")
                repairCategoryName(db, "鍖荤枟", "医疗")
                repairCategoryName(db, "鏁欒偛", "教育")
                repairCategoryName(db, "浜烘儏", "人情")
                repairCategoryName(db, "鍏朵粬鏀嚭", "其他支出")
                repairCategoryName(db, "宸ヨ祫", "工资")
                repairCategoryName(db, "濂栭噾", "奖金")
                repairCategoryName(db, "鎶曡祫", "投资")
                repairCategoryName(db, "鍏朵粬鏀跺叆", "其他收入")
            }

            private fun repairCategoryName(db: SupportSQLiteDatabase, wrong: String, correct: String) {
                db.execSQL(
                    "UPDATE categories SET name = ?, nameNormalized = ? WHERE name = ?",
                    arrayOf<Any>(correct, CategoryRepositoryImpl.normalizeCategoryName(correct), wrong)
                )
            }
        }
    }

    private class SeedCallback : Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            super.onCreate(db)
            defaultCategories.forEachIndexed { index, category ->
                db.execSQL(
                    """
                    INSERT INTO categories (name, nameNormalized, type, icon, isDefault, isActive, sortOrder)
                    VALUES (?, ?, ?, ?, 1, 1, ?)
                    """.trimIndent(),
                    arrayOf<Any>(
                        category.name,
                        CategoryRepositoryImpl.normalizeCategoryName(category.name),
                        category.type,
                        category.icon,
                        category.sortOrder ?: (index + 1)
                    )
                )
            }
        }
    }
}

private data class SeedCategory(
    val name: String,
    val type: String,
    val icon: String,
    val sortOrder: Int? = null
)

private val defaultCategories = listOf(
    SeedCategory("餐饮", "EXPENSE", "restaurant", 1),
    SeedCategory("交通", "EXPENSE", "directions_bus", 2),
    SeedCategory("购物", "EXPENSE", "shopping_bag", 3),
    SeedCategory("居住", "EXPENSE", "home", 4),
    SeedCategory("娱乐", "EXPENSE", "sports_esports", 5),
    SeedCategory("医疗", "EXPENSE", "medical_services", 6),
    SeedCategory("教育", "EXPENSE", "school", 7),
    SeedCategory("人情", "EXPENSE", "volunteer_activism", 8),
    SeedCategory("其他支出", "EXPENSE", "category", 99),
    SeedCategory("工资", "INCOME", "payments", 1),
    SeedCategory("奖金", "INCOME", "workspace_premium", 2),
    SeedCategory("投资", "INCOME", "trending_up", 3),
    SeedCategory("其他收入", "INCOME", "category", 99)
)
