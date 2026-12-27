package com.appletv.clone

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.appletv.clone.ui.AppleTvViewModel
import com.appletv.clone.ui.screens.AppleTvApp
import com.appletv.clone.ui.theme.AppleTVTheme
import dev.liquiddroid.compose.GlassSettings
import dev.liquiddroid.compose.LiquidDroidApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: AppleTvViewModel = viewModel()
            val state by vm.uiState.collectAsStateWithLifecycle()
            AppleTVTheme(darkTheme = state.darkTheme) {
                LiquidDroidApp(
                    settings = GlassSettings(
                        adaptiveColor = false,
                        haptics = true,
                    ),
                    strongHaptics = true,
                    preserveMaterialTheme = true,
                ) {
                    AppleTvApp(viewModel = vm)
                }
            }
        }
    }
}
