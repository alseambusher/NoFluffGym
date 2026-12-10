package com.nofluffgym.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nofluffgym.wear.ui.NoFluffWearRoot
import com.nofluffgym.wear.ui.NoFluffWearTheme
import com.nofluffgym.wear.ui.WearViewModel

class WearMainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as NoFluffWearApp).container
        setContent {
            NoFluffWearTheme {
                val vm: WearViewModel = viewModel(factory = WearViewModel.factory(container))
                NoFluffWearRoot(viewModel = vm)
            }
        }
    }
}
