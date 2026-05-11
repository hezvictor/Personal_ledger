package com.hzvictory.zhenghe.ui.category

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.hzvictory.zhenghe.data.repository.CategoryRepository
import com.hzvictory.zhenghe.data.repository.CategoryRepositoryImpl
import com.hzvictory.zhenghe.domain.model.CategoryItem
import com.hzvictory.zhenghe.domain.model.CategoryType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface CategoryManageEvent {
    data class Message(val value: String) : CategoryManageEvent
    data class ConfirmDeleteUnused(val item: CategoryItem) : CategoryManageEvent
    data class ConfirmDeleteInUse(
        val item: CategoryItem,
        val usageCount: Int,
        val migrationTargets: List<CategoryItem>
    ) : CategoryManageEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class CategoryManageViewModel(
    private val categoryRepository: CategoryRepository
) : ViewModel() {
    private val _events = MutableSharedFlow<CategoryManageEvent>()
    val events = _events.asSharedFlow()

    val uiItems: StateFlow<List<CategoryManageUiItem>> = categoryRepository.observeAllCategories()
        .mapLatest { categories ->
            categories.map { item ->
                val sameType = categories.filter { it.type == item.type }
                val index = sameType.indexOfFirst { it.id == item.id }
                CategoryManageUiItem(
                    item = item,
                    usageCount = categoryRepository.countLinkedTransactions(item.id),
                    canMoveUp = index > 0,
                    canMoveDown = index >= 0 && index < sameType.lastIndex
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun saveCategory(
        id: Long,
        name: String,
        type: CategoryType,
        icon: String,
        sortOrder: Int
    ) {
        viewModelScope.launch {
            val trimmedName = name.trim()
            if (trimmedName.isBlank()) {
                _events.emit(CategoryManageEvent.Message("类别名称不能为空"))
                return@launch
            }
            if (!categoryRepository.isNameAvailable(trimmedName, id)) {
                _events.emit(CategoryManageEvent.Message("类别名称已存在"))
                return@launch
            }

            val existing = if (id == 0L) null else categoryRepository.getById(id)
            runCatching {
                categoryRepository.save(
                    CategoryItem(
                        id = id,
                        name = trimmedName,
                        type = type,
                        icon = icon,
                        isDefault = existing?.isDefault ?: false,
                        isActive = existing?.isActive ?: true,
                        sortOrder = sortOrder
                    )
                )
            }.onSuccess {
                _events.emit(CategoryManageEvent.Message(if (id == 0L) "类别已新增" else "类别已保存"))
            }.onFailure { throwable ->
                val message = if (throwable is IllegalArgumentException &&
                    throwable.message == CategoryRepositoryImpl.DUPLICATE_CATEGORY_NAME
                ) {
                    "类别名称已存在"
                } else {
                    "保存类别失败，请稍后重试"
                }
                _events.emit(CategoryManageEvent.Message(message))
            }
        }
    }

    fun toggleCategoryActive(item: CategoryItem) {
        viewModelScope.launch {
            if (item.isDefault) {
                _events.emit(CategoryManageEvent.Message("默认分类不能停用"))
                return@launch
            }
            categoryRepository.save(item.copy(isActive = !item.isActive))
            _events.emit(
                CategoryManageEvent.Message(
                    if (item.isActive) "已停用类别“${item.name}”" else "已启用类别“${item.name}”"
                )
            )
        }
    }

    fun moveCategory(item: CategoryItem, moveUp: Boolean) {
        viewModelScope.launch {
            val sameType = uiItems.value.map { it.item }.filter { it.type == item.type }
            val currentIndex = sameType.indexOfFirst { it.id == item.id }
            if (currentIndex == -1) return@launch
            val targetIndex = if (moveUp) currentIndex - 1 else currentIndex + 1
            if (targetIndex !in sameType.indices) return@launch

            val reordered = sameType.toMutableList()
            val current = reordered.removeAt(currentIndex)
            reordered.add(targetIndex, current)
            reordered.forEachIndexed { index, category ->
                categoryRepository.save(category.copy(sortOrder = index + 1))
            }
            _events.emit(CategoryManageEvent.Message("已更新类别排序"))
        }
    }

    fun requestDelete(item: CategoryItem) {
        viewModelScope.launch {
            if (item.isDefault) {
                _events.emit(CategoryManageEvent.Message("默认分类不能删除"))
                return@launch
            }
            val usageCount = categoryRepository.countLinkedTransactions(item.id)
            if (usageCount == 0) {
                _events.emit(CategoryManageEvent.ConfirmDeleteUnused(item))
                return@launch
            }

            val candidates = uiItems.value.map { it.item }.filter { candidate ->
                candidate.type == item.type && candidate.id != item.id && candidate.isActive
            }
            _events.emit(
                CategoryManageEvent.ConfirmDeleteInUse(
                    item = item,
                    usageCount = usageCount,
                    migrationTargets = candidates
                )
            )
        }
    }

    fun deleteUnused(item: CategoryItem) {
        viewModelScope.launch {
            categoryRepository.delete(item.id)
            _events.emit(CategoryManageEvent.Message("已删除类别“${item.name}”"))
        }
    }

    fun deleteWithTransactions(item: CategoryItem) {
        viewModelScope.launch {
            categoryRepository.deleteWithTransactions(item.id)
            _events.emit(CategoryManageEvent.Message("已删除类别“${item.name}”及关联记录"))
        }
    }

    fun migrateAndDelete(item: CategoryItem, targetCategoryId: Long?) {
        viewModelScope.launch {
            val targetId = targetCategoryId
            if (targetId == null) {
                _events.emit(CategoryManageEvent.Message("请选择迁移目标类别"))
                return@launch
            }
            if (targetId == item.id) {
                _events.emit(CategoryManageEvent.Message("迁移目标不能是当前类别"))
                return@launch
            }

            val targetCategory = categoryRepository.getById(targetId)
            if (targetCategory == null) {
                _events.emit(CategoryManageEvent.Message("迁移目标类别不存在"))
                return@launch
            }
            if (targetCategory.type != item.type) {
                _events.emit(CategoryManageEvent.Message("只能迁移到同类型类别"))
                return@launch
            }

            categoryRepository.migrateTransactionsAndDelete(item.id, targetId)
            _events.emit(CategoryManageEvent.Message("已将“${item.name}”的数据迁移到“${targetCategory.name}”并删除原类别"))
        }
    }

    companion object {
        fun factory(categoryRepository: CategoryRepository): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return CategoryManageViewModel(categoryRepository) as T
                }
            }
        }
    }
}
