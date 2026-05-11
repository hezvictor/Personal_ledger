package com.hzvictory.zhenghe.ui.main

import android.os.Bundle
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.navOptions
import com.hzvictory.zhenghe.R
import com.hzvictory.zhenghe.app.FinanceApplication
import com.hzvictory.zhenghe.databinding.ActivityMainBinding
import com.hzvictory.zhenghe.domain.model.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        applyTheme(
            runBlocking {
                (application as FinanceApplication)
                    .appContainer
                    .settingsRepository
                    .observeSettings()
                    .first()
                    .themeMode
            }
        )
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val navHostFragment = supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHostFragment.navController

        val topLevelDestinations = setOf(
            R.id.ledgerHomeFragment,
            R.id.dataManagementFragment,
            R.id.statsFragment,
            R.id.profileFragment
        )

        binding.bottomNavigation.setOnItemSelectedListener { item ->
            val targetId = item.itemId
            if (navController.currentDestination?.id == targetId) {
                return@setOnItemSelectedListener true
            }

            navController.navigate(
                targetId,
                null,
                navOptions {
                    launchSingleTop = true
                    restoreState = true
                    popUpTo(navController.graph.startDestinationId) {
                        saveState = true
                    }
                }
            )
            true
        }

        navController.addOnDestinationChangedListener { _, destination, _ ->
            binding.bottomNavigation.isVisible = destination.id in topLevelDestinations
            if (destination.id in topLevelDestinations &&
                binding.bottomNavigation.selectedItemId != destination.id
            ) {
                binding.bottomNavigation.selectedItemId = destination.id
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                (application as FinanceApplication).appContainer.settingsRepository.observeSettings().collect { settings ->
                    applyTheme(settings.themeMode)
                }
            }
        }
    }

    private fun applyTheme(themeMode: ThemeMode) {
        AppCompatDelegate.setDefaultNightMode(
            when (themeMode) {
                ThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                ThemeMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
            }
        )
    }
}
