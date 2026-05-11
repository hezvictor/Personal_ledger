package com.hzvictory.zhenghe.ui.fragment

import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.hzvictory.zhenghe.R
import com.hzvictory.zhenghe.app.FinanceApplication
import com.hzvictory.zhenghe.ui.about.AboutFragment
import com.hzvictory.zhenghe.ui.main.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = FinanceApplication::class)
class AboutFragmentRobolectricTest {
    @Test
    fun aboutFragment_shouldShowPrivacyDescription() {
        ApplicationProvider.getApplicationContext<FinanceApplication>().resetAppContainer()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.nav_host_fragment, AboutFragment())
            .commitNow()

        val description = activity.findViewById<TextView>(R.id.text_about_description)

        assertEquals(activity.getString(R.string.about_desc), description.text.toString())
    }
}
