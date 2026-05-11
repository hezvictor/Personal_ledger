package com.hzvictory.zhenghe.ui.fragment

import androidx.test.core.app.ApplicationProvider
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.hzvictory.zhenghe.R
import com.hzvictory.zhenghe.app.FinanceApplication
import com.hzvictory.zhenghe.domain.model.CategoryItem
import com.hzvictory.zhenghe.domain.model.CategoryType
import com.hzvictory.zhenghe.domain.model.TransactionItem
import com.hzvictory.zhenghe.domain.model.TransactionType
import com.hzvictory.zhenghe.ui.category.CategoryManageFragment
import com.hzvictory.zhenghe.ui.main.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = FinanceApplication::class)
class CategoryManageFragmentRobolectricTest {
    @Test
    fun categoryManageFragment_shouldRenderCoreViews() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<FinanceApplication>()
        application.resetAppContainer()
        val suffix = System.nanoTime()
        val sourceName = "测试餐饮$suffix"

        val sourceCategoryId = application.appContainer.categoryRepository.save(
            CategoryItem(0L, sourceName, CategoryType.EXPENSE, "restaurant", false, true, 0)
        )
        application.appContainer.categoryRepository.save(
            CategoryItem(0L, "测试其他支出$suffix", CategoryType.EXPENSE, "category", false, true, 2)
        )
        application.appContainer.transactionRepository.insertOrUpdate(
            TransactionItem(
                id = 0L,
                type = TransactionType.EXPENSE,
                amountInCent = 2_500L,
                categoryId = sourceCategoryId,
                categoryName = sourceName,
                dateMillis = 1_700_000_000_000L,
                note = "测试删除分类"
            )
        )

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.nav_host_fragment, CategoryManageFragment())
            .commitNow()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        val recyclerView = activity.findViewById<RecyclerView>(R.id.recycler_categories)
        assertNotNull(recyclerView)
        assertNotNull(activity.findViewById<MaterialButton>(R.id.button_close_category_manage))
    }

    @Test
    fun closeButton_shouldReturnToProfilePage() {
        val application = ApplicationProvider.getApplicationContext<FinanceApplication>()
        application.resetAppContainer()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        activity.findViewById<BottomNavigationView>(R.id.bottom_navigation).selectedItemId = R.id.profileFragment
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        activity.findViewById<MaterialButton>(R.id.button_category).performClick()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        activity.findViewById<MaterialButton>(R.id.button_close_category_manage).performClick()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        assertEquals(R.id.profileFragment, activity.findViewById<BottomNavigationView>(R.id.bottom_navigation).selectedItemId)
        assertNotNull(activity.findViewById<MaterialButton>(R.id.button_category))
    }
}
