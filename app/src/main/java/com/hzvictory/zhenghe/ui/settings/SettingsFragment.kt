package com.hzvictory.zhenghe.ui.settings

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.hzvictory.zhenghe.R
import com.hzvictory.zhenghe.databinding.FragmentSettingsBinding
import com.hzvictory.zhenghe.domain.model.Sensitivity
import com.hzvictory.zhenghe.domain.model.ThemeMode
import com.hzvictory.zhenghe.ui.common.appContainer
import com.hzvictory.zhenghe.ui.common.navigateUpInApp
import com.hzvictory.zhenghe.ui.common.setupDetailToolbar
import kotlinx.coroutines.launch

class SettingsFragment : Fragment(R.layout.fragment_settings) {
    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: SettingsViewModel by viewModels {
        SettingsViewModel.factory(appContainer.settingsRepository)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentSettingsBinding.bind(view)
        setupDetailToolbar(binding.toolbarSettings)
        binding.buttonCloseSettings.setOnClickListener { navigateUpInApp() }
        binding.buttonSaveSettings.setOnClickListener {
            val sensitivity = when {
                binding.radioLoose.isChecked -> Sensitivity.LOOSE
                binding.radioStrict.isChecked -> Sensitivity.STRICT
                else -> Sensitivity.NORMAL
            }
            val themeMode = when {
                binding.radioThemeLight.isChecked -> ThemeMode.LIGHT
                binding.radioThemeDark.isChecked -> ThemeMode.DARK
                else -> ThemeMode.SYSTEM
            }
            viewModel.save(
                currency = binding.editCurrency.text?.toString().orEmpty(),
                themeMode = themeMode,
                aiRecommendationEnabled = binding.switchAi.isChecked,
                aiLedgerParsingEnabled = binding.switchAiLedger.isChecked,
                aiMonthlyInsightEnabled = binding.switchAiMonthly.isChecked,
                sensitivity = sensitivity
            )
            Toast.makeText(requireContext(), getString(R.string.save_success), Toast.LENGTH_SHORT).show()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.settings.collect { settings ->
                    if (binding.editCurrency.text?.toString() != settings.currencySymbol) {
                        binding.editCurrency.setText(settings.currencySymbol)
                    }
                    binding.switchAi.isChecked = settings.aiRecommendationEnabled
                    binding.switchAiLedger.isChecked = settings.aiLedgerParsingEnabled
                    binding.switchAiMonthly.isChecked = settings.aiMonthlyInsightEnabled
                    when (settings.themeMode) {
                        ThemeMode.SYSTEM -> binding.radioThemeSystem.isChecked = true
                        ThemeMode.LIGHT -> binding.radioThemeLight.isChecked = true
                        ThemeMode.DARK -> binding.radioThemeDark.isChecked = true
                    }
                    when (settings.sensitivity) {
                        Sensitivity.LOOSE -> binding.radioLoose.isChecked = true
                        Sensitivity.NORMAL -> binding.radioNormal.isChecked = true
                        Sensitivity.STRICT -> binding.radioStrict.isChecked = true
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
