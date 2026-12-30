package com.appletv.clone

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import com.appletv.clone.ui.AppleTvViewModel
import com.appletv.clone.ui.screens.AppleTvApp
import com.appletv.clone.ui.theme.AppleTVTheme
import dev.liquiddroid.compose.GlassSettings
import dev.liquiddroid.compose.LiquidDroidApp

class MainActivity : ComponentActivity() {
    private val notifPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* granted or denied */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.appletv.clone.data.WatchProgressStore.load(this)
        com.appletv.clone.data.ParallelDownloader.restore(this)
        com.appletv.clone.data.ParallelDownloader.resumeInterrupted(this)
        lifecycleScope.launch {
            com.appletv.clone.data.WatchProgressStore.syncFromServer(
                applicationContext,
                com.appletv.clone.data.ApiConfig(applicationContext),
            )
        }
        runCatching {
            val imageLoader = coil.ImageLoader.Builder(this)
                .memoryCache {
                    coil.memory.MemoryCache.Builder(this)
                        .maxSizePercent(0.25)
                        .build()
                }
                .diskCache {
                    coil.disk.DiskCache.Builder()
                        .directory(cacheDir.resolve("image_cache"))
                        .maxSizeBytes(100L * 1024L * 1024L)
                        .build()
                }
                .crossfade(true)
                .build()
            coil.Coil.setImageLoader(imageLoader)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !android.os.Environment.isExternalStorageManager()) {
            runCatching {
                val intent = android.content.Intent(
                    android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    android.net.Uri.parse("package:$packageName"),
                )
                startActivity(intent)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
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

    override fun onResume() {
        super.onResume()
        com.appletv.clone.data.ParallelDownloader.restore(this)
    }
}
