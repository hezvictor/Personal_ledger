package com.hzvictory.zhenghe.ui.settings

import com.hzvictory.zhenghe.MainDispatcherRule
import com.hzvictory.zhenghe.data.repository.SettingsRepository
import com.hzvictory.zhenghe.domain.model.AppSettings
import com.hzvictory.zhenghe.domain.model.Sensitivity
import com.hzvictory.zhenghe.domain.model.ThemeMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @get:Rule
    val dispatcherRule = MainDispatcherRule()

    @Test
    fun save_shouldPersistThemeAiAndSensitivity() = runTest {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository)

        viewModel.save("$", ThemeMode.DARK, aiEnabled = false, sensitivity = Sensitivity.STRICT)
        advanceUntilIdle()

        val saved = repository.state.value
        assertEquals("$", saved.currencySymbol)
        assertEquals(ThemeMode.DARK, saved.themeMode)
        assertEquals(false, saved.aiRecommendationEnabled)
        assertEquals(Sensitivity.STRICT, saved.sensitivity)
    }

    private class FakeSettingsRepository : SettingsRepository {
        val state = MutableStateFlow(AppSettings())
        override fun observeSettings(): Flow<AppSettings> = state
        override suspend fun update(settings: AppSettings) {
            state.value = settings
        }
    }
}
