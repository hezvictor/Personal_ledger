package com.hzvictory.zhenghe.data.local.converter

import androidx.room.TypeConverter
import com.hzvictory.zhenghe.domain.model.CategoryType
import com.hzvictory.zhenghe.domain.model.TransactionType

class EnumConverter {
    @TypeConverter
    fun fromTransactionType(value: TransactionType): String = value.name

    @TypeConverter
    fun toTransactionType(value: String): TransactionType = TransactionType.valueOf(value)

    @TypeConverter
    fun fromCategoryType(value: CategoryType): String = value.name

    @TypeConverter
    fun toCategoryType(value: String): CategoryType = CategoryType.valueOf(value)
}
