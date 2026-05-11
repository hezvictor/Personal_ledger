package com.hzvictory.zhenghe.ui.fragment

import com.google.android.material.button.MaterialButton
import com.hzvictory.zhenghe.R
import com.hzvictory.zhenghe.app.FinanceApplication
import com.hzvictory.zhenghe.ui.data.DataManagementFragment
import com.hzvictory.zhenghe.ui.main.MainActivity
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = FinanceApplication::class)
class LedgerHomeNavigationRobolectricTest {
    @Test
    fun clickViewAll_shouldNavigateToDataManagement() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        activity.findViewById<MaterialButton>(R.id.button_view_all).performClick()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        val currentFragment = activity.supportFragmentManager
            .primaryNavigationFragment
            ?.childFragmentManager
            ?.fragments
            ?.firstOrNull()

        assertTrue(currentFragment is DataManagementFragment)
    }
}
