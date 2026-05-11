package com.hzvictory.zhenghe.ui.profile

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.hzvictory.zhenghe.R
import com.hzvictory.zhenghe.app.FinanceApplication
import com.hzvictory.zhenghe.databinding.FragmentProfileBinding
import com.hzvictory.zhenghe.ui.common.appContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStreamWriter

class ProfileFragment : Fragment(R.layout.fragment_profile) {
    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ProfileViewModel by viewModels {
        ProfileViewModel.factory(appContainer.settingsRepository)
    }

    private val exportCsvLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri == null) return@registerForActivityResult
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching {
                val symbol = appContainer.settingsRepository.observeSettings().first().currencySymbol
                requireContext().contentResolver.openOutputStream(uri)?.use { output ->
                    withContext(Dispatchers.IO) {
                        OutputStreamWriter(output, Charsets.UTF_8).use { writer ->
                            appContainer.transactionExportService.exportAll(writer, symbol)
                        }
                    }
                } ?: error("Unable to open output stream")
            }.onSuccess {
                toast(R.string.export_success)
            }.onFailure {
                toast("${getString(R.string.operation_failed)}: ${it.message}")
            }
        }
    }

    private val backupLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@registerForActivityResult
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching {
                requireContext().contentResolver.openOutputStream(uri)?.use { output ->
                    appContainer.databaseBackupManager.backupTo(output)
                } ?: error("Unable to open output stream")
            }.onSuccess {
                resetApplicationState()
                toast(R.string.backup_success)
            }.onFailure {
                toast("${getString(R.string.operation_failed)}: ${it.message}")
            }
        }
    }

    private val restoreLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching {
                requireContext().contentResolver.openInputStream(uri)?.use { input ->
                    appContainer.databaseBackupManager.restoreFrom(input)
                } ?: error("Unable to open input stream")
            }.onSuccess {
                resetApplicationState()
                toast(R.string.restore_success)
            }.onFailure {
                toast("${getString(R.string.operation_failed)}: ${it.message}")
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentProfileBinding.bind(view)

        binding.buttonExportCsv.setOnClickListener { exportCsvLauncher.launch("transactions.csv") }
        binding.buttonBackupDb.setOnClickListener { backupLauncher.launch("finance_assistant_backup.zip") }
        binding.buttonRestoreDb.setOnClickListener {
            AlertDialog.Builder(requireContext())
                .setMessage(getString(R.string.restore_database_confirm))
                .setPositiveButton(R.string.confirm) { _, _ ->
                    restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
        binding.buttonBudget.setOnClickListener { findNavController().navigate(R.id.action_profile_to_budget) }
        binding.buttonCategory.setOnClickListener { findNavController().navigate(R.id.action_profile_to_category) }
        binding.buttonSettings.setOnClickListener { findNavController().navigate(R.id.action_profile_to_settings) }
        binding.buttonAbout.setOnClickListener { findNavController().navigate(R.id.action_profile_to_about) }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.settingsSummary.collect {
                    binding.textSettingsSummary.text = it
                }
            }
        }
    }

    private fun resetApplicationState() {
        (requireActivity().application as FinanceApplication).resetAppContainer()
        requireActivity().recreate()
    }

    private fun toast(message: Int) {
        Toast.makeText(requireContext(), getString(message), Toast.LENGTH_SHORT).show()
    }

    private fun toast(message: String) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
