package com.hyperchart.dev

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hyperchart.dev.ui.MainViewModel
import com.hyperchart.dev.ui.navigation.HyperChartRoot
import com.hyperchart.dev.ui.theme.HyperChartTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestMaxDisplayRefreshRate()
        enableEdgeToEdge()
        val app = application as HyperChartApp

        setContent {
            val vm: MainViewModel = viewModel(
                factory = object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T {
                        return MainViewModel(app.container.repository, app.container.preferences) as T
                    }
                }
            )
            val settings by vm.settings.collectAsState()
            HyperChartTheme(
                themeMode = settings.themeMode,
                candlePalette = settings.candlePalette
            ) {
                HyperChartRoot(vm = vm)
            }
        }
    }

    /**
     * Opts the window into the device's highest native refresh rate (90Hz / 120Hz / 144Hz)
     * so LazyColumn flings and Canvas chart panning render at full display refresh rate.
     */
    private fun requestMaxDisplayRefreshRate() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val modes = display?.supportedModes ?: return
                val current = display?.mode ?: return
                val fastestSameRes = modes
                    .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
                    .maxByOrNull { it.refreshRate }
                    ?: modes.maxByOrNull { it.refreshRate }
                if (fastestSameRes != null) {
                    val params = window.attributes
                    params.preferredDisplayModeId = fastestSameRes.modeId
                    params.preferredRefreshRate = fastestSameRes.refreshRate
                    window.attributes = params
                }
            }
        }
    }
}
