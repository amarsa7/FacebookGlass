package com.example.ui

import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import com.example.config.GlassCatalog
import com.example.config.GlassConfig
import com.example.config.GlassConfigStore
import com.example.glass.LiquidGlassShader
import com.example.xposed.ModuleStatusBridge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class SettingsUiState(
    val config: GlassConfig = GlassConfig(),
    val activePresetId: String? = null,
    val isModuleActive: Boolean = false,
    val xposedVersion: Int = -1,
    val isWorldReadable: Boolean = false,
    val installedFacebookVersion: String? = null,
    val supportsFullAgsl: Boolean = false,
    val supportsHardwareBlur: Boolean = false,
    val selectedPreviewTab: Int = 0,
    val showCompatibilityDialog: Boolean = false,
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val store = GlassConfigStore(application.applicationContext)

    private val _uiState = MutableStateFlow(loadInitialState(application))
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private fun loadInitialState(app: Application): SettingsUiState {
        val loadedConfig = store.load()
        store.save(loadedConfig)
        return SettingsUiState(
            config = loadedConfig,
            activePresetId = matchPresetId(loadedConfig),
            isModuleActive = ModuleStatusBridge.isModuleActive(),
            xposedVersion = ModuleStatusBridge.hookedFrameworkVersion(),
            isWorldReadable = store.isWorldReadable,
            installedFacebookVersion = queryFacebookVersion(app),
            supportsFullAgsl = LiquidGlassShader.supportsFullAgsl(),
            supportsHardwareBlur = LiquidGlassShader.supportsHardwareBlur(),
        )
    }

    fun updateConfig(transform: (GlassConfig) -> GlassConfig) {
        val next = transform(_uiState.value.config).sanitized()
        store.save(next)
        _uiState.update { state ->
            state.copy(
                config = next,
                activePresetId = matchPresetId(next),
            )
        }
    }

    fun applyPreset(presetId: String) {
        val preset = GlassCatalog.presets.firstOrNull { it.id == presetId } ?: return
        val next = preset.config.sanitized()
        store.save(next)
        _uiState.update { state ->
            state.copy(
                config = next,
                activePresetId = preset.id,
            )
        }
    }

    fun resetDefaults() {
        val defaults = store.reset()
        _uiState.update { state ->
            state.copy(
                config = defaults,
                activePresetId = matchPresetId(defaults),
            )
        }
    }

    fun selectPreviewTab(index: Int) {
        _uiState.update { it.copy(selectedPreviewTab = index.coerceIn(0, 4)) }
    }

    fun setCompatibilityDialogVisible(visible: Boolean) {
        _uiState.update { it.copy(showCompatibilityDialog = visible) }
    }

    fun refreshEnvironment() {
        val app = getApplication<Application>()
        _uiState.update { state ->
            state.copy(
                isModuleActive = ModuleStatusBridge.isModuleActive(),
                xposedVersion = ModuleStatusBridge.hookedFrameworkVersion(),
                isWorldReadable = store.isWorldReadable,
                installedFacebookVersion = queryFacebookVersion(app),
            )
        }
    }

    private fun matchPresetId(config: GlassConfig): String? {
        return GlassCatalog.presets.firstOrNull { it.config == config }?.id
    }

    private fun queryFacebookVersion(app: Application): String? {
        return runCatching {
            val pm = app.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    GlassConfig.TARGET_PACKAGE,
                    PackageManager.PackageInfoFlags.of(0),
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(GlassConfig.TARGET_PACKAGE, 0)
            }
            info.versionName ?: info.longVersionCode.toString()
        }.getOrNull()
    }
}
