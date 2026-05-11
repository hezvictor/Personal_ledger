package com.hzvictory.zhenghe.ui.main

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.navOptions
import com.hzvictory.zhenghe.R
import com.hzvictory.zhenghe.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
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
    }
}
