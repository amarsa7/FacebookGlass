package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.SettingsScreen
import com.example.ui.SettingsViewModel
import com.example.ui.theme.FacebookGlassTheme

class MainActivity : ComponentActivity() {

    private val viewModel: SettingsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FacebookGlassTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                SettingsScreen(
                    state = state,
                    onUpdateConfig = viewModel::updateConfig,
                    onApplyPreset = viewModel::applyPreset,
                    onResetDefaults = viewModel::resetDefaults,
                    onSelectPreviewTab = viewModel::selectPreviewTab,
                    onShowCompatibilityDialog = viewModel::setCompatibilityDialogVisible,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshEnvironment()
    }
}
