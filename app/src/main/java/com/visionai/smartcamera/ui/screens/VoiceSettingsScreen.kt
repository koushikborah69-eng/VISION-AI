package com.visionai.smartcamera.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import com.visionai.smartcamera.ui.theme.NeonMint
import com.visionai.smartcamera.ui.theme.ObsidianBlack
import com.visionai.smartcamera.ui.theme.TextPrimary
import com.visionai.smartcamera.ui.theme.TextSecondary
import com.visionai.smartcamera.ui.viewmodel.VisionViewModel

@Composable
fun VoiceSettingsScreen(
    viewModel: VisionViewModel,
    onBack: () -> Unit
) {
    val voiceSettings by viewModel.voiceSettings.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()

    val sampleCommands = listOf(
        "Open camera",
        "Capture photo and metadata",
        "Start / stop video recording",
        "Describe scene ahead",
        "Count visible vehicles",
        "Switch to Dashcam mode",
        "Pause / resume detection"
    )

    Scaffold(
        containerColor = ObsidianBlack,
        topBar = {
            VisionTopBar(
                title = "AI Voice Settings",
                subtitle = "Offline Hindi Assistant & TTS",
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
                    .testTag("voice_settings_screen"),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    color = NavySurface,
                    shape = MaterialTheme.shapes.medium,
                    border = androidx.compose.foundation.BorderStroke(1.dp, HologramCyan.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Speech Engine Status", style = MaterialTheme.typography.titleMedium, color = HologramCyan)
                        Text(
                            text = voiceState.statusNote,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (voiceState.hindiTtsSupported) NeonMint else TextPrimary
                        )
                        Button(
                            onClick = { viewModel.testHindiVoice() },
                            colors = ButtonDefaults.buttonColors(containerColor = HologramCyan, contentColor = ObsidianBlack),
                            modifier = Modifier.testTag("test_hindi_tts_button")
                        ) {
                            Icon(Icons.Filled.RecordVoiceOver, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Test Hindi Voice")
                        }
                    }
                }

                Surface(color = NavySurface, shape = MaterialTheme.shapes.medium) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsSwitchRow(
                            title = "Enable Hindi TTS",
                            subtitle = "Speak confirmations and answers aloud",
                            checked = voiceSettings.ttsEnabled,
                            onCheckedChange = { enabled -> viewModel.updateVoiceSettings { it.copy(ttsEnabled = enabled) } }
                        )
                        SettingsSwitchRow(
                            title = "Auto-Announce Detected Scene",
                            subtitle = "Automatically announces new tracked objects with cooldown",
                            checked = voiceSettings.autoAnnounceScene,
                            onCheckedChange = { enabled -> viewModel.updateVoiceSettings { it.copy(autoAnnounceScene = enabled) } }
                        )
                        SettingsSwitchRow(
                            title = "Prefer Hindi (hi-IN)",
                            subtitle = "Use offline Hindi voice pack when installed",
                            checked = voiceSettings.preferHindiLanguage,
                            onCheckedChange = { enabled -> viewModel.updateVoiceSettings { it.copy(preferHindiLanguage = enabled) } }
                        )
                        SettingsSwitchRow(
                            title = "Voice Command Listening",
                            subtitle = "Allow microphone speech commands via SpeechRecognizer",
                            checked = voiceSettings.voiceCommandsEnabled,
                            onCheckedChange = { enabled -> viewModel.updateVoiceSettings { it.copy(voiceCommandsEnabled = enabled) } }
                        )

                        SettingsSwitchRow(
                            title = "Urgent Road Alerts Interrupt OCR",
                            subtitle = "Near vehicles & pedestrians preempt OCR speech immediately",
                            checked = voiceSettings.urgentRoadInterruptsOcr,
                            onCheckedChange = { enabled ->
                                viewModel.updateVoiceSettings { it.copy(urgentRoadInterruptsOcr = enabled) }
                            }
                        )

                        Text(
                            text = "Vehicle Alert Cooldown: ${voiceSettings.vehicleCooldownSec}s",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        Slider(
                            value = voiceSettings.vehicleCooldownSec.toFloat(),
                            onValueChange = { v -> viewModel.updateVoiceSettings { it.copy(vehicleCooldownSec = v.toInt()) } },
                            valueRange = 2f..30f,
                            colors = SliderDefaults.colors(thumbColor = HologramCyan, activeTrackColor = HologramCyan)
                        )

                        Text(
                            text = "Pedestrian Alert Cooldown: ${voiceSettings.pedestrianCooldownSec}s",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        Slider(
                            value = voiceSettings.pedestrianCooldownSec.toFloat(),
                            onValueChange = { v -> viewModel.updateVoiceSettings { it.copy(pedestrianCooldownSec = v.toInt()) } },
                            valueRange = 2f..30f,
                            colors = SliderDefaults.colors(thumbColor = HologramCyan, activeTrackColor = HologramCyan)
                        )

                        Text(
                            text = "Traffic Sign Alert Cooldown: ${voiceSettings.signCooldownSec}s",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        Slider(
                            value = voiceSettings.signCooldownSec.toFloat(),
                            onValueChange = { v -> viewModel.updateVoiceSettings { it.copy(signCooldownSec = v.toInt()) } },
                            valueRange = 3f..60f,
                            colors = SliderDefaults.colors(thumbColor = HologramCyan, activeTrackColor = HologramCyan)
                        )

                        Text(
                            text = "General Scene Cooldown: ${voiceSettings.announcementCooldownSec}s",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        Slider(
                            value = voiceSettings.announcementCooldownSec.toFloat(),
                            onValueChange = { v -> viewModel.updateVoiceSettings { it.copy(announcementCooldownSec = v.toInt()) } },
                            valueRange = 3f..60f,
                            colors = SliderDefaults.colors(thumbColor = HologramCyan, activeTrackColor = HologramCyan)
                        )

                        Text(
                            text = "Speech Speed: ${"%.1f".format(voiceSettings.speechRate)}x",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        Slider(
                            value = voiceSettings.speechRate,
                            onValueChange = { r -> viewModel.updateVoiceSettings { it.copy(speechRate = r) } },
                            valueRange = 0.6f..1.5f,
                            colors = SliderDefaults.colors(thumbColor = HologramCyan, activeTrackColor = HologramCyan)
                        )
                    }
                }

                Surface(color = NavySurface, shape = MaterialTheme.shapes.medium) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Supported Voice Commands", style = MaterialTheme.typography.titleMedium, color = HologramCyan)
                        Text(
                            "Spoken responses always use Hindi (hi-IN) Text-to-Speech. Recognizer accepts English and Hindi commands.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        sampleCommands.forEach { cmd ->
                            Text("• $cmd", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
