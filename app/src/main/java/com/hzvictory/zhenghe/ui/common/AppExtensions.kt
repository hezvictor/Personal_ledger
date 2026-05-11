package com.hzvictory.zhenghe.ui.common

import androidx.fragment.app.Fragment
import androidx.navigation.fragment.NavHostFragment
import com.google.android.material.appbar.MaterialToolbar
import com.hzvictory.zhenghe.R
import com.hzvictory.zhenghe.app.AppContainer
import com.hzvictory.zhenghe.app.FinanceApplication

val Fragment.appContainer: AppContainer
    get() = (requireActivity().application as FinanceApplication).appContainer

fun Fragment.navigateUpInApp() {
    val navHostFragment = requireActivity()
        .supportFragmentManager
        .findFragmentById(R.id.nav_host_fragment) as? NavHostFragment
    val navigated = navHostFragment?.navController?.navigateUp() == true
    if (!navigated && !parentFragmentManager.popBackStackImmediate()) {
        requireActivity().onBackPressedDispatcher.onBackPressed()
    }
}

fun Fragment.setupDetailToolbar(toolbar: MaterialToolbar, title: CharSequence? = null) {
    if (title != null) {
        toolbar.title = title
    }
    toolbar.setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
    toolbar.setNavigationOnClickListener {
        navigateUpInApp()
    }
}
