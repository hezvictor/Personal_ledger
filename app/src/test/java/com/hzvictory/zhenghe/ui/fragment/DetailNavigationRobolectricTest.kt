package com.hzvictory.zhenghe.ui.fragment

import android.view.View
import android.widget.ImageButton
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.hzvictory.zhenghe.R
import com.hzvictory.zhenghe.app.FinanceApplication
import com.hzvictory.zhenghe.ui.main.MainActivity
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
class DetailNavigationRobolectricTest {
    @Test
    fun toolbarBack_shouldReturnFromSettingsToProfile() {
        ApplicationProvider.getApplicationContext<FinanceApplication>().resetAppContainer()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        activity.findViewById<BottomNavigationView>(R.id.bottom_navigation).selectedItemId = R.id.profileFragment
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        activity.findViewById<MaterialButton>(R.id.button_settings).performClick()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        val toolbar = activity.findViewById<MaterialToolbar>(R.id.toolbar_settings)
        assertNotNull(toolbar)
        findNavigationButton(toolbar).performClick()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        assertEquals(R.id.profileFragment, activity.findViewById<BottomNavigationView>(R.id.bottom_navigation).selectedItemId)
        assertNotNull(activity.findViewById<View>(R.id.button_settings))
    }

    @Test
    fun explicitCloseButton_shouldReturnFromAboutToProfile() {
        ApplicationProvider.getApplicationContext<FinanceApplication>().resetAppContainer()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        activity.findViewById<BottomNavigationView>(R.id.bottom_navigation).selectedItemId = R.id.profileFragment
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        activity.findViewById<MaterialButton>(R.id.button_about).performClick()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        activity.findViewById<MaterialButton>(R.id.button_close_about).performClick()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        assertEquals(R.id.profileFragment, activity.findViewById<BottomNavigationView>(R.id.bottom_navigation).selectedItemId)
        assertNotNull(activity.findViewById<View>(R.id.button_about))
    }

    private fun findNavigationButton(toolbar: MaterialToolbar): ImageButton {
        for (index in 0 until toolbar.childCount) {
            val child = toolbar.getChildAt(index)
            if (child is ImageButton) {
                return child
            }
        }
        error("Navigation button not found")
    }
}
