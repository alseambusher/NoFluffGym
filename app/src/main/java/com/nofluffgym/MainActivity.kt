package com.nofluffgym

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nofluffgym.ui.MainViewModel
import com.nofluffgym.ui.NoFluffGymRoot
import com.nofluffgym.ui.theme.NoFluffGymTheme

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as NoFluffGymApp).container
        setContent {
            NoFluffGymTheme {
                val windowSizeClass = calculateWindowSizeClass(this)
                val vm: MainViewModel = viewModel(factory = MainViewModel.factory(container))
                NoFluffGymRoot(
                    viewModel = vm,
                    widthSizeClass = windowSizeClass.widthSizeClass
                )
            }
        }
    }
}
