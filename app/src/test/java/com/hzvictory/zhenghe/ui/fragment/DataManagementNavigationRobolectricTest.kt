package com.hzvictory.zhenghe.ui.fragment

import android.view.View
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.hzvictory.zhenghe.R
import com.hzvictory.zhenghe.app.FinanceApplication
import com.hzvictory.zhenghe.ui.data.DataManagementFragment
import com.hzvictory.zhenghe.ui.main.MainActivity
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = FinanceApplication::class)
class DataManagementNavigationRobolectricTest {
    @Test
    fun bottomNavigation_shouldOpenDataManagementFragment() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        activity.findViewById<BottomNavigationView>(R.id.bottom_navigation).selectedItemId = R.id.dataManagementFragment
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        val currentFragment = activity.supportFragmentManager
            .primaryNavigationFragment
            ?.childFragmentManager
            ?.fragments
            ?.firstOrNull()

        assertTrue(currentFragment is DataManagementFragment)
        assertNotNull(activity.findViewById<View>(R.id.recycler_transactions))
    }
}
