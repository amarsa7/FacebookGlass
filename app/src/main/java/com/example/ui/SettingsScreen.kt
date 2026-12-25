package com.example.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.config.GlassCatalog
import com.example.config.GlassConfig
import com.example.ui.components.CompatibilityBullet
import com.example.ui.components.GlassSectionCard
import com.example.ui.components.GlassSliderRow
import com.example.ui.components.GlassToggleRow
import com.example.ui.components.LiveGlassPreviewCard
import com.example.ui.components.ModuleStatusCard
import com.example.ui.components.PresetChipsRow
import com.example.ui.components.TintSwatchRow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onUpdateConfig: ((GlassConfig) -> GlassConfig) -> Unit,
    onApplyPreset: (String) -> Unit,
    onResetDefaults: () -> Unit,
    onSelectPreviewTab: (Int) -> Unit,
    onShowCompatibilityDialog: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val resetMessage = stringResource(R.string.toast_reset)
    val missingFbMessage = stringResource(R.string.toast_fb_missing)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
                    ),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(R.drawable.ic_app_logo_1798169146874),
                                contentDescription = stringResource(R.string.app_name),
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(11.dp)),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Text(
                                    text = stringResource(R.string.subtitle_target),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                onResetDefaults()
                                scope.launch { snackbarHostState.showSnackbar(resetMessage) }
                            },
                            modifier = Modifier.testTag("reset_defaults_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = stringResource(R.string.btn_reset),
                            )
                        }
                        IconButton(
                            onClick = { onShowCompatibilityDialog(true) },
                            modifier = Modifier.testTag("compatibility_info_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = stringResource(R.string.btn_info),
                            )
                        }
                    },
                )
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.background,
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.14f),
                                MaterialTheme.colorScheme.background,
                            ),
                        ),
                    )
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter,
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 640.dp)
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item {
                        ModuleStatusCard(
                            isModuleActive = state.isModuleActive,
                            xposedVersion = state.xposedVersion,
                            isWorldReadable = state.isWorldReadable,
                            installedFacebookVersion = state.installedFacebookVersion,
                            onLaunchFacebook = {
                                val launched = launchFacebook(context)
                                if (!launched) {
                                    scope.launch { snackbarHostState.showSnackbar(missingFbMessage) }
                                }
                            },
                            onOpenFacebookInfo = {
                                val opened = openFacebookAppInfo(context)
                                if (!opened) {
                                    scope.launch { snackbarHostState.showSnackbar(missingFbMessage) }
                                }
                            },
                        )
                    }

                    item {
                        LiveGlassPreviewCard(
                            config = state.config,
                            selectedTab = state.selectedPreviewTab,
                            onSelectTab = onSelectPreviewTab,
                            modifier = Modifier.testTag("live_glass_preview_card"),
                        )
                    }

                    item {
                        GlassSectionCard(
                            title = stringResource(R.string.section_master),
                            icon = Icons.Rounded.Layers,
                        ) {
                            GlassToggleRow(
                                title = stringResource(R.string.toggle_enable_title),
                                description = stringResource(R.string.toggle_enable_desc),
                                checked = state.config.enabled,
                                onCheckedChange = { enabled ->
                                    onUpdateConfig { it.copy(enabled = enabled) }
                                },
                                testTag = "master_enable_switch",
                            )
                        }
                    }

                    item {
                        GlassSectionCard(
                            title = stringResource(R.string.section_presets),
                            icon = Icons.Rounded.AutoFixHigh,
                        ) {
                            PresetChipsRow(
                                selectedPresetId = state.activePresetId,
                                presets = GlassCatalog.presets,
                                onSelectPreset = onApplyPreset,
                                enabled = state.config.enabled,
                            )
                        }
                    }

                    item {
                        GlassSectionCard(
                            title = stringResource(R.string.section_material),
                            icon = Icons.Rounded.BlurOn,
                        ) {
                            val enabled = state.config.enabled
                            GlassSliderRow(
                                label = stringResource(R.string.slider_blur),
                                valueText = "${state.config.blurRadius.roundToInt()} px",
                                value = state.config.blurRadius,
                                valueRange = GlassConfig.MIN_BLUR..GlassConfig.MAX_BLUR,
                                onValueChange = { v -> onUpdateConfig { it.copy(blurRadius = v) } },
                                testTag = "slider_blur",
                                enabled = enabled,
                            )
                            Spacer(Modifier.height(6.dp))
                            GlassSliderRow(
                                label = stringResource(R.string.slider_opacity),
                                valueText = "${(state.config.opacity * 100f).roundToInt()}%",
                                value = state.config.opacity,
                                valueRange = GlassConfig.MIN_OPACITY..GlassConfig.MAX_OPACITY,
                                onValueChange = { v -> onUpdateConfig { it.copy(opacity = v) } },
                                testTag = "slider_opacity",
                                enabled = enabled,
                            )
                            Spacer(Modifier.height(6.dp))
                            GlassSliderRow(
                                label = stringResource(R.string.slider_refraction),
                                valueText = "${(state.config.refractionStrength * 100f).roundToInt()}%",
                                value = state.config.refractionStrength,
                                valueRange = 0f..1f,
                                onValueChange = { v ->
                                    onUpdateConfig { it.copy(refractionStrength = v) }
                                },
                                testTag = "slider_refraction",
                                enabled = enabled,
                            )
                            Spacer(Modifier.height(6.dp))
                            GlassSliderRow(
                                label = stringResource(R.string.slider_dispersion),
                                valueText = "${(state.config.chromaticDispersion * 100f).roundToInt()}%",
                                value = state.config.chromaticDispersion,
                                valueRange = 0f..1f,
                                onValueChange = { v ->
                                    onUpdateConfig { it.copy(chromaticDispersion = v) }
                                },
                                testTag = "slider_dispersion",
                                enabled = enabled,
                            )
                            Spacer(Modifier.height(6.dp))
                            GlassSliderRow(
                                label = stringResource(R.string.slider_rim),
                                valueText = "${(state.config.rimHighlightStrength * 100f).roundToInt()}%",
                                value = state.config.rimHighlightStrength,
                                valueRange = 0f..1f,
                                onValueChange = { v ->
                                    onUpdateConfig { it.copy(rimHighlightStrength = v) }
                                },
                                testTag = "slider_rim",
                                enabled = enabled,
                            )
                        }
                    }

                    item {
                        GlassSectionCard(
                            title = stringResource(R.string.section_tint),
                            icon = Icons.Rounded.ColorLens,
                        ) {
                            TintSwatchRow(
                                swatches = GlassCatalog.tintSwatches,
                                selectedHex = state.config.tintColorHex,
                                onSelect = { hex -> onUpdateConfig { it.copy(tintColorHex = hex) } },
                                enabled = state.config.enabled,
                            )
                        }
                    }

                    item {
                        GlassSectionCard(
                            title = stringResource(R.string.section_motion),
                            icon = Icons.Rounded.Speed,
                        ) {
                            val enabled = state.config.enabled
                            GlassSliderRow(
                                label = stringResource(R.string.slider_speed),
                                valueText = "${((state.config.animationSpeed * 100f).roundToInt() / 100f)}×",
                                value = state.config.animationSpeed,
                                valueRange = GlassConfig.MIN_SPEED..GlassConfig.MAX_SPEED,
                                onValueChange = { v ->
                                    onUpdateConfig { it.copy(animationSpeed = v) }
                                },
                                testTag = "slider_speed",
                                enabled = enabled,
                            )
                            Spacer(Modifier.height(6.dp))
                            GlassSliderRow(
                                label = stringResource(R.string.slider_scale),
                                valueText = "${(state.config.capsuleScale * 100f).roundToInt()}%",
                                value = state.config.capsuleScale,
                                valueRange = GlassConfig.MIN_SCALE..GlassConfig.MAX_SCALE,
                                onValueChange = { v ->
                                    onUpdateConfig { it.copy(capsuleScale = v) }
                                },
                                testTag = "slider_scale",
                                enabled = enabled,
                            )
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 8.dp),
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                            GlassToggleRow(
                                title = stringResource(R.string.toggle_indicator_title),
                                description = stringResource(R.string.toggle_indicator_desc),
                                checked = state.config.showIndicator,
                                onCheckedChange = { v ->
                                    onUpdateConfig { it.copy(showIndicator = v) }
                                },
                                testTag = "indicator_switch",
                                enabled = enabled,
                            )
                            Spacer(Modifier.height(4.dp))
                            GlassToggleRow(
                                title = stringResource(R.string.toggle_autohide_title),
                                description = stringResource(R.string.toggle_autohide_desc),
                                checked = state.config.hideOnScroll,
                                onCheckedChange = { v ->
                                    onUpdateConfig { it.copy(hideOnScroll = v) }
                                },
                                testTag = "autohide_switch",
                                enabled = enabled,
                            )
                        }
                    }

                    item {
                        GlassSectionCard(
                            title = stringResource(R.string.section_compat),
                            icon = Icons.Rounded.Tune,
                        ) {
                            CompatibilityBullet(
                                title = "محرك AGSL + RenderNode Blur",
                                detail = "منفذ فعلياً عبر RuntimeShader و RenderEffect.createBlurEffect (Android 13–14+).",
                                verified = state.supportsFullAgsl,
                            )
                            CompatibilityBullet(
                                title = "خطافات LSPosed و XSharedPreferences",
                                detail = "نطاق حصري لتطبيق com.facebook.katana مع فحص ذاتي لتفعيل الإضافة.",
                                verified = true,
                            )
                            CompatibilityBullet(
                                title = "اكتشاف شريط التنقل داخل Facebook الحقيقي",
                                detail = "يعتمد على التحليل الديناميكي بدون IDs ثابتة، ويحتاج اختباراً ميدانياً على إصدار ${GlassConfig.TARGET_VERSION_HINT} و HyperOS 2.",
                                verified = false,
                            )
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "شكر وتقدير للمشاريع المفتوحة المصدر: maciasdav/InstaGlass (MIT) · sandip_mods/whatsappglass (MIT) · Kyant0/backdrop (Apache 2.0).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }

                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, bottom = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                                modifier = Modifier.testTag("author_signature_badge"),
                            ) {
                                Text(
                                    text = stringResource(R.string.author_signature),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (state.showCompatibilityDialog) {
            AlertDialog(
                onDismissRequest = { onShowCompatibilityDialog(false) },
                title = {
                    Text(
                        text = "حول Facebook Glass",
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "المطوّر: Ammar Sahloul\nإصدار الإضافة: 1.0.0\nالبيئة المستهدفة: Android 14 · Xiaomi HyperOS 2\nالحزمة المستهدفة: com.facebook.katana (${GlassConfig.TARGET_VERSION_HINT})",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = "طريقة التفعيل:\n1) ثبّت الـ APK على جهاز مروّت بـ Magisk + LSPosed.\n2) فعّل Facebook Glass داخل LSPosed.\n3) حدد نطاق تطبيق Facebook فقط (com.facebook.katana).\n4) أعد تشغيل Facebook بالكامل.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "التراخيص: MIT للإضافة، مع الاستفادة المعمارية والرياضية من InstaGlass (MIT) و WhatsApp Glass (MIT) و Kyant0/backdrop (Apache 2.0).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { onShowCompatibilityDialog(false) }) {
                        Text("إغلاق")
                    }
                },
            )
        }
    }
}

private fun launchFacebook(context: Context): Boolean {
    return runCatching {
        val intent = context.packageManager.getLaunchIntentForPackage(GlassConfig.TARGET_PACKAGE)
            ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}

private fun openFacebookAppInfo(context: Context): Boolean {
    return runCatching {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", GlassConfig.TARGET_PACKAGE, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}
