package com.hzvictory.zhenghe.ui.about

import android.os.Bundle
import android.view.View
import android.widget.Button
import androidx.fragment.app.Fragment
import com.google.android.material.appbar.MaterialToolbar
import com.hzvictory.zhenghe.R
import com.hzvictory.zhenghe.ui.common.navigateUpInApp
import com.hzvictory.zhenghe.ui.common.setupDetailToolbar

class AboutFragment : Fragment(R.layout.fragment_about) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupDetailToolbar(view.findViewById<MaterialToolbar>(R.id.toolbarAbout))
        view.findViewById<Button>(R.id.button_close_about).setOnClickListener {
            navigateUpInApp()
        }
    }
}
