package com.visionai.smartcamera.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.visionai.smartcamera.domain.model.PerformancePreset
import com.visionai.smartcamera.ui.components.VisionTopBar
import com.visionai.smartcamera.ui.theme.HazardAmber
import com.visionai.smartcamera.ui.theme.HologramCyan
import com.visionai.smartcamera.ui.theme.NavySurface
import com.visionai.smartcamera.ui.theme.NeonMint
import com.visionai.smartcamera.ui.theme.ObsidianBlack
import com.visionai.smartcamera.ui.theme.TextPrimary
import com.visionai.smartcamera.ui.theme.TextSecondary
import com.visionai.smartcamera.ui.viewmodel.VisionViewModel

@Composable
fun AppSettingsScreen(
    viewModel: VisionViewModel,
    onBack: () -> Unit,
    onOpenVoiceSettings: () -> Unit,
    onOpenModelManagement: () -> Unit,
    onOpenPrivacySettings: () -> Unit,
    onOpenAbout: () -> Unit
) {
    val settings by viewModel.appSettings.collectAsStateWithLifecycle()
    val health by viewModel.deviceHealth.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = ObsidianBlack,
        topBar = {
            VisionTopBar(
                title = "App Settings",
                subtitle = "Performance, Battery & Modules",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
                    .testTag("app_settings_screen"),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(color = NavySurface, shape = MaterialTheme.shapes.medium) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Performance Presets", style = MaterialTheme.typography.titleMedium, color = HologramCyan)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PerformancePreset.entries.forEach { preset ->
                                val label = if (preset == PerformancePreset.CUSTOM) {
                                    "Custom"
                                } else {
                                    "${preset.displayName} ${preset.fps} FPS"
                                }
                                FilterChip(
                                    selected = settings.performancePreset == preset,
                                    onClick = { viewModel.applyPerformancePreset(preset) },
                                    label = { Text(label, maxLines = 1, softWrap = false) },
                                    modifier = Modifier.testTag("preset_${preset.name.lowercase()}")
                                )
                            }
                        }

                        Text(
                            text = "Device Health: ${health.thermalStatusName} • Battery ${health.batteryPercent}%${if (health.isCharging) " (Charging)" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (health.isThrottled) HazardAmber else NeonMint
                        )

                        Text(
                            text = "Target Inference Frame Rate: ${settings.inferenceFps} FPS",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        Slider(
                            value = settings.inferenceFps.toFloat(),
                            onValueChange = { fps ->
                                viewModel.updateAppSettings {
                                    it.copy(
                                        inferenceFps = fps.toInt(),
                                        performancePreset = PerformancePreset.CUSTOM
                                    )
                                }
                            },
                            valueRange = 1f..15f,
                            colors = SliderDefaults.colors(thumbColor = HologramCyan, activeTrackColor = HologramCyan)
                        )

                        Text(
                            text = "Confidence Threshold: ${(settings.confidenceThreshold * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        Slider(
                            value = settings.confidenceThreshold.coerceIn(0.35f, 0.95f),
                            onValueChange = { th -> viewModel.updateAppSettings { it.copy(confidenceThreshold = th) } },
                            valueRange = 0.35f..0.95f,
                            colors = SliderDefaults.colors(thumbColor = HologramCyan, activeTrackColor = HologramCyan)
                        )

                        SettingsSwitchRow(
                            title = "GPU Delegate Acceleration",
                            subtitle = "Attempt LiteRT GPU delegate with automatic XNNPACK CPU fallback",
                            checked = settings.useGpuAcceleration,
                            onCheckedChange = { gpu -> viewModel.updateAppSettings { it.copy(useGpuAcceleration = gpu) } }
                        )

                        SettingsSwitchRow(
                            title = "Thermal Auto-Throttle",
                            subtitle = "Step down FPS or switch to CPU XNNPACK when warm or low battery",
                            checked = settings.thermalAutoThrottle,
                            onCheckedChange = { enabled -> viewModel.updateAppSettings { it.copy(thermalAutoThrottle = enabled) } }
                        )

                        SettingsSwitchRow(
                            title = "HUD Viewfinder Grid",
                            subtitle = "Rule-of-thirds overlay shown only when calibrated",
                            checked = settings.hudGridEnabled,
                            onCheckedChange = { grid -> viewModel.updateAppSettings { it.copy(hudGridEnabled = grid) } }
                        )

                        SettingsSwitchRow(
                            title = "Lane Perspective Guides",
                            subtitle = "Projected lane lines shown only when calibrated",
                            checked = settings.laneGuidesEnabled,
                            onCheckedChange = { lane -> viewModel.updateAppSettings { it.copy(laneGuidesEnabled = lane) } }
                        )

                        Text(
                            text = "Detection Sensitivity: ${(settings.detectionSensitivity * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        Slider(
                            value = settings.detectionSensitivity,
                            onValueChange = { sens -> viewModel.updateAppSettings { it.copy(detectionSensitivity = sens) } },
                            valueRange = 0.10f..1.00f,
                            colors = SliderDefaults.colors(thumbColor = HologramCyan, activeTrackColor = HologramCyan),
                            modifier = Modifier.testTag("detection_sensitivity_slider")
                        )

                        SettingsSwitchRow(
                            title = "Mark 85 Orange Highlights",
                            subtitle = "Use futuristic orange target boxes and corner brackets on live HUD",
                            checked = settings.hudOrangeHighlights,
                            onCheckedChange = { enabled -> viewModel.updateAppSettings { it.copy(hudOrangeHighlights = enabled) } }
                        )

                        SettingsSwitchRow(
                            title = "Arc-Reactor Scanning Animation",
                            subtitle = "Animated circular reticle while AI scanning and model are active",
                            checked = settings.scanningAnimationEnabled,
                            onCheckedChange = { enabled -> viewModel.updateAppSettings { it.copy(scanningAnimationEnabled = enabled) } }
                        )

                        SettingsSwitchRow(
                            title = "HUD Telemetry Panels",
                            subtitle = "Show collapsible left system rail and right target intel rail",
                            checked = settings.showTelemetryPanels,
                            onCheckedChange = { enabled -> viewModel.updateAppSettings { it.copy(showTelemetryPanels = enabled) } }
                        )

                        SettingsSwitchRow(
                            title = "Show FPS Display",
                            subtitle = "Display live camera/inference frame rate inside system panel",
                            checked = settings.showFpsDisplay,
                            onCheckedChange = { enabled -> viewModel.updateAppSettings { it.copy(showFpsDisplay = enabled) } }
                        )

                        SettingsSwitchRow(
                            title = "Object Tracking",
                            subtitle = "Maintain persistent tracking IDs, direction, and speed across frames",
                            checked = settings.objectTrackingEnabled,
                            onCheckedChange = { enabled -> viewModel.updateAppSettings { it.copy(objectTrackingEnabled = enabled) } }
                        )

                        SettingsSwitchRow(
                            title = "Long-Range ROI Zoom Pass",
                            subtitle = "Extra center-crop detection pass for distant vehicles and signs",
                            checked = settings.longRangeRoiEnabled,
                            onCheckedChange = { roi -> viewModel.updateAppSettings { it.copy(longRangeRoiEnabled = roi) } }
                        )
                    }
                }

                Surface(color = NavySurface, shape = MaterialTheme.shapes.medium) {
                    Column {
                        SettingsNavRow(
                            title = "AI Voice Settings",
                            subtitle = "Deep JARVIS Male, Hindi TTS, engine & commands",
                            icon = Icons.Filled.RecordVoiceOver,
                            onClick = onOpenVoiceSettings,
                            testTag = "nav_voice_settings"
                        )
                        SettingsNavRow(
                            title = "Model Management",
                            subtitle = "Import and activate LiteRT .tflite models",
                            icon = Icons.Filled.Memory,
                            onClick = onOpenModelManagement,
                            testTag = "nav_model_management"
                        )
                        SettingsNavRow(
                            title = "Privacy Settings",
                            subtitle = "On-device guarantees, mic, and optional Cloud AI",
                            icon = Icons.Filled.Security,
                            onClick = onOpenPrivacySettings,
                            testTag = "nav_privacy_settings"
                        )
                        SettingsNavRow(
                            title = "About VISION AI",
                            subtitle = "Architecture, calibration notes & credits",
                            icon = Icons.Filled.Info,
                            onClick = onOpenAbout,
                            testTag = "nav_about_vision"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsNavRow(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(16.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(icon, contentDescription = null, tint = HologramCyan)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextSecondary)
    }
}
