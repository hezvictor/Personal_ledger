package com.hzvictory.zhenghe.utils

import com.hzvictory.zhenghe.data.repository.CategoryRepository
import com.hzvictory.zhenghe.data.repository.FeedbackRepository
import com.hzvictory.zhenghe.domain.model.CategorySuggestion
import com.hzvictory.zhenghe.domain.model.CategoryType

class CategoryRecommender(
    private val categoryRepository: CategoryRepository,
    private val feedbackRepository: FeedbackRepository
) {
    private val keywordMap = mapOf(
        "早餐" to "餐饮",
        "早饭" to "餐饮",
        "午餐" to "餐饮",
        "午饭" to "餐饮",
        "晚餐" to "餐饮",
        "晚饭" to "餐饮",
        "咖啡" to "餐饮",
        "奶茶" to "餐饮",
        "外卖" to "餐饮",
        "买菜" to "餐饮",
        "打车" to "交通",
        "地铁" to "交通",
        "公交" to "交通",
        "高铁" to "交通",
        "车费" to "交通",
        "油费" to "交通",
        "房租" to "居住",
        "水电" to "居住",
        "物业" to "居住",
        "超市" to "购物",
        "淘宝" to "购物",
        "京东" to "购物",
        "拼多多" to "购物",
        "电影" to "娱乐",
        "游戏" to "娱乐",
        "药店" to "医疗",
        "医院" to "医疗",
        "学费" to "教育",
        "培训" to "教育",
        "红包" to "人情",
        "工资" to "工资",
        "奖金" to "奖金",
        "报销" to "其他收入",
        "退款" to "其他收入"
    )

    suspend fun recommend(note: String, type: CategoryType): List<CategorySuggestion> {
        val normalized = normalize(note)
        if (normalized.isBlank()) return emptyList()

        val categories = categoryRepository.getByType(type)
        val feedbackScores = feedbackRepository.getFeedbackCounts(normalized)
        return categories
            .map { category ->
                var score = 0
                keywordMap.forEach { (keyword, targetName) ->
                    if (normalized.contains(keyword) && category.name.contains(targetName)) {
                        score += 60
                    }
                }
                score += feedbackScores[category.id]?.times(15) ?: 0
                if (category.name.contains("其他")) score -= 10
                CategorySuggestion(category.id, category.name, score)
            }
            .filter { it.score > 0 }
            .sortedByDescending { it.score }
            .take(3)
    }

    fun normalize(note: String): String = note.trim().lowercase()
}
