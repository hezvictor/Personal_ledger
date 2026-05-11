package com.hzvictory.zhenghe.ui.fragment

import android.widget.RadioButton
import androidx.test.core.app.ApplicationProvider
import com.google.android.material.button.MaterialButton
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.textfield.TextInputEditText
import com.hzvictory.zhenghe.R
import com.hzvictory.zhenghe.app.FinanceApplication
import com.hzvictory.zhenghe.domain.model.AppSettings
import com.hzvictory.zhenghe.domain.model.Sensitivity
import com.hzvictory.zhenghe.domain.model.ThemeMode
import com.hzvictory.zhenghe.ui.main.MainActivity
import com.hzvictory.zhenghe.ui.settings.SettingsFragment
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = FinanceApplication::class)
class SettingsFragmentRobolectricTest {
    @Test
    fun settingsFragment_shouldBindCurrentSettings() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<FinanceApplication>()
        application.resetAppContainer()
        application.appContainer.settingsRepository.update(
            AppSettings(
                currencySymbol = "$",
                themeMode = ThemeMode.SYSTEM,
                aiRecommendationEnabled = false,
                aiLedgerParsingEnabled = false,
                aiMonthlyInsightEnabled = true,
                sensitivity = Sensitivity.STRICT
            )
        )

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.nav_host_fragment, SettingsFragment())
            .commitNow()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        val currencyInput = activity.findViewById<TextInputEditText>(R.id.edit_currency)
        val aiSwitch = activity.findViewById<SwitchMaterial>(R.id.switch_ai)
        val aiLedgerSwitch = activity.findViewById<SwitchMaterial>(R.id.switch_ai_ledger)
        val aiMonthlySwitch = activity.findViewById<SwitchMaterial>(R.id.switch_ai_monthly)
        val strict = activity.findViewById<RadioButton>(R.id.radio_strict)
        val saveButton = activity.findViewById<MaterialButton>(R.id.button_save_settings)

        assertEquals("$", currencyInput.text?.toString())
        assertFalse(aiSwitch.isChecked)
        assertFalse(aiLedgerSwitch.isChecked)
        assertTrue(aiMonthlySwitch.isChecked)
        assertTrue(strict.isChecked)

        saveButton.performClick()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
    }
}
