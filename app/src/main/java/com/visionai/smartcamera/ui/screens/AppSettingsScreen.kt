package com.visionai.smartcamera.ui.screens

import androidx.compose.foundation.clickable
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
import com.visionai.smartcamera.ui.components.VisionTopBar
import com.visionai.smartcamera.ui.theme.HologramCyan
import com.visionai.smartcamera.ui.theme.NavySurface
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
                        Text("Inference & Battery Tuning", style = MaterialTheme.typography.titleMedium, color = HologramCyan)

                        Text(
                            text = "Target Inference Frame Rate: ${settings.inferenceFps} FPS",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        Slider(
                            value = settings.inferenceFps.toFloat(),
                            onValueChange = { fps -> viewModel.updateAppSettings { it.copy(inferenceFps = fps.toInt()) } },
                            valueRange = 1f..15f,
                            colors = SliderDefaults.colors(thumbColor = HologramCyan, activeTrackColor = HologramCyan)
                        )

                        Text(
                            text = "Confidence Threshold: ${(settings.confidenceThreshold * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        Slider(
                            value = settings.confidenceThreshold,
                            onValueChange = { th -> viewModel.updateAppSettings { it.copy(confidenceThreshold = th) } },
                            valueRange = 0.20f..0.90f,
                            colors = SliderDefaults.colors(thumbColor = HologramCyan, activeTrackColor = HologramCyan)
                        )

                        SettingsSwitchRow(
                            title = "GPU Delegate Acceleration",
                            subtitle = "Use LiteRT GPU with automatic CPU fallback",
                            checked = settings.useGpuAcceleration,
                            onCheckedChange = { gpu -> viewModel.updateAppSettings { it.copy(useGpuAcceleration = gpu) } }
                        )

                        SettingsSwitchRow(
                            title = "HUD Viewfinder Grid",
                            subtitle = "Show subtle holographic rule-of-thirds overlay",
                            checked = settings.hudGridEnabled,
                            onCheckedChange = { grid -> viewModel.updateAppSettings { it.copy(hudGridEnabled = grid) } }
                        )
                    }
                }

                Surface(color = NavySurface, shape = MaterialTheme.shapes.medium) {
                    Column {
                        SettingsNavRow(
                            title = "AI Voice Settings",
                            subtitle = "Hindi TTS, cooldowns, and voice commands",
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
