package com.example

import android.app.Activity
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.ThemeMode
import com.example.ui.SuiShiScreen
import com.example.ui.TimeViewModel
import com.example.ui.theme.SuiShiTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: TimeViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner, viewModel) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        viewModel.syncNotification()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }
            val systemDark = isSystemInDarkTheme()
            val isDark = when (uiState.preferences.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            val view = LocalView.current
            if (!view.isInEditMode) {
                SideEffect {
                    val window = (view.context as Activity).window
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !isDark
                    controller.isAppearanceLightNavigationBars = !isDark
                    if (uiState.preferences.keepScreenOn) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
            }

            SuiShiTheme(darkTheme = isDark) {
                SuiShiScreen(
                    uiState = uiState,
                    onSelectMode = viewModel::selectMode,
                    onSelectScope = viewModel::selectScope,
                    onSelectDensity = viewModel::selectDensity,
                    onSetShowScaleLabels = viewModel::setShowScaleLabels,
                    onSelectSegment = viewModel::setInspectedSegment,
                    onToggleControls = viewModel::toggleControlsExpanded,
                    onOpenLifeSettings = viewModel::openLifeDialog,
                    onCloseLifeSettings = viewModel::closeLifeDialog,
                    onSetThemeMode = viewModel::setThemeMode,
                    onSetWeekStartDay = viewModel::setWeekStartDay,
                    onSetPercentDecimals = viewModel::setPercentDecimals,
                    onSetPercentDisplayMode = viewModel::setPercentDisplayMode,
                    onSetShowElapsedRemaining = viewModel::setShowElapsedRemaining,
                    onSetKeepScreenOn = viewModel::setKeepScreenOn,
                    onSetPersistentNotificationEnabled = viewModel::setPersistentNotificationEnabled,
                    onUpdateCustomDuration = viewModel::updateCustomDuration,
                    onResetCustomStartToNow = viewModel::resetCustomStartToNow,
                    onUpdateLifeConfig = viewModel::updateLifeConfig
                )
            }
        }
    }
}
