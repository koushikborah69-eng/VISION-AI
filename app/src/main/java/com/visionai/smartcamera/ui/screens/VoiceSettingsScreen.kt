package com.visionai.smartcamera.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.visionai.smartcamera.data.voice.VoiceGender
import com.visionai.smartcamera.data.voice.VoiceProfile
import com.visionai.smartcamera.ui.components.VisionTopBar
import com.visionai.smartcamera.ui.theme.HazardAmber
import com.visionai.smartcamera.ui.theme.HologramCyan
import com.visionai.smartcamera.ui.theme.NavySurface
import com.visionai.smartcamera.ui.theme.NeonMint
import com.visionai.smartcamera.ui.theme.ObsidianBlack
import com.visionai.smartcamera.ui.theme.TextPrimary
import com.visionai.smartcamera.ui.theme.TextSecondary
import com.visionai.smartcamera.ui.viewmodel.VisionViewModel
import java.util.Locale

@Composable
fun VoiceSettingsScreen(
    viewModel: VisionViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val voiceSettings by viewModel.voiceSettings.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()

    val openInstallVoiceData: () -> Unit = {
        val launched = runCatching {
            context.startActivity(viewModel.createInstallTtsDataIntent())
        }.isSuccess
        if (!launched) {
            runCatching { context.startActivity(viewModel.createTtsSettingsIntent()) }
        }
    }

    val openSystemTtsSettings: () -> Unit = {
        runCatching { context.startActivity(viewModel.createTtsSettingsIntent()) }
    }

    val sampleCommands = listOf(
        "Jarvis system status / GPS status",
        "Jarvis speed batao",
        "Open camera / Capture photo",
        "Start / stop video recording",
        "Describe scene ahead",
        "Count visible vehicles",
        "Switch to Dashcam / OCR mode",
        "Pause / resume detection"
    )

    Scaffold(
        containerColor = ObsidianBlack,
        topBar = {
            VisionTopBar(
                title = "AI Voice Settings",
                subtitle = "JARVIS-Style Male Hindi Assistant & TTS",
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
                // 1. Speech Engine Diagnostics & Test Card
                Surface(
                    color = NavySurface,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(
                        1.dp,
                        if (voiceState.needsVoiceDataInstall) HazardAmber.copy(alpha = 0.7f) else HologramCyan.copy(alpha = 0.45f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = HologramCyan)
                            Text("Speech Engine Diagnostics", style = MaterialTheme.typography.titleMedium, color = HologramCyan)
                        }

                        DiagnosticLine("Engine", voiceState.activeEngineLabel.ifBlank { "Initializing..." })
                        DiagnosticLine(
                            "Voice",
                            voiceState.activeVoiceName.ifBlank { "Default (none reported)" }
                        )
                        DiagnosticLine(
                            "Locale / Gender",
                            "${voiceState.activeVoiceLocale.ifBlank { "--" }} • ${voiceState.activeVoiceGender.label}"
                        )
                        DiagnosticLine(
                            "Tuning",
                            "Pitch ${String.format(Locale.US, "%.2f", voiceState.activePitch)} • Rate ${String.format(Locale.US, "%.2f", voiceState.activeSpeechRate)}x"
                        )
                        DiagnosticLine(
                            "Audio DSP",
                            voiceState.dspStatusNote,
                            valueColor = if (voiceState.dspActive) NeonMint else TextSecondary
                        )

                        if (voiceState.voiceWarningMessage.isNotBlank()) {
                            Surface(
                                color = HazardAmber.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, HazardAmber.copy(alpha = 0.6f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        Icons.Filled.Warning,
                                        contentDescription = "Voice warning",
                                        tint = HazardAmber
                                    )
                                    Text(
                                        text = voiceState.voiceWarningMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { viewModel.testHindiVoice() },
                                colors = ButtonDefaults.buttonColors(containerColor = HologramCyan, contentColor = ObsidianBlack),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("test_hindi_tts_button")
                            ) {
                                Icon(Icons.Filled.RecordVoiceOver, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Test Hindi", maxLines = 1, softWrap = false)
                            }

                            OutlinedButton(
                                onClick = openInstallVoiceData,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("install_tts_data_button")
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, tint = if (voiceState.needsVoiceDataInstall) HazardAmber else HologramCyan)
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Voice Data",
                                    color = if (voiceState.needsVoiceDataInstall) HazardAmber else HologramCyan,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = openSystemTtsSettings,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("open_system_tts_settings_button")
                        ) {
                            Icon(Icons.Filled.Settings, contentDescription = null, tint = TextSecondary)
                            Spacer(Modifier.width(6.dp))
                            Text("System TTS Settings", color = TextPrimary)
                        }
                    }
                }

                // 2. Voice Profile Selection & Tone Tuning
                Surface(color = NavySurface, shape = MaterialTheme.shapes.medium) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Assistant Voice Profile", style = MaterialTheme.typography.titleMedium, color = HologramCyan)
                        Text(
                            text = "Inspired masculine AI vocal character tuned via voice selection, pitch, cadence, and subtle EQ warmth — not an original voice clone.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VoiceProfile.entries.forEach { profile ->
                                FilterChip(
                                    selected = voiceSettings.voiceProfile == profile,
                                    onClick = { viewModel.selectVoiceProfile(profile) },
                                    label = { Text(profile.displayName, maxLines = 1, softWrap = false) },
                                    modifier = Modifier.testTag("voice_profile_${profile.name.lowercase()}")
                                )
                            }
                        }

                        Text(
                            text = voiceSettings.voiceProfile.description,
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonMint
                        )

                        Text(
                            text = "Voice Pitch: ${String.format(Locale.US, "%.2f", voiceSettings.voicePitch)} (Lower = deeper)",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        Slider(
                            value = voiceSettings.voicePitch,
                            onValueChange = { p -> viewModel.updateVoiceSettings { it.copy(voicePitch = p) } },
                            valueRange = 0.60f..1.25f,
                            colors = SliderDefaults.colors(thumbColor = HologramCyan, activeTrackColor = HologramCyan),
                            modifier = Modifier.testTag("voice_pitch_slider")
                        )

                        Text(
                            text = "Speech Speed: ${String.format(Locale.US, "%.2f", voiceSettings.speechRate)}x",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        Slider(
                            value = voiceSettings.speechRate,
                            onValueChange = { r -> viewModel.updateVoiceSettings { it.copy(speechRate = r) } },
                            valueRange = 0.60f..1.50f,
                            colors = SliderDefaults.colors(thumbColor = HologramCyan, activeTrackColor = HologramCyan),
                            modifier = Modifier.testTag("voice_rate_slider")
                        )

                        SettingsSwitchRow(
                            title = "Subtle AI Vocal Warmth (EQ + Bass)",
                            subtitle = "Adds calm baritone depth on supported devices; degrades cleanly to pitch/rate if unavailable",
                            checked = voiceSettings.roboticCharacterEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.updateVoiceSettings { it.copy(roboticCharacterEnabled = enabled) }
                            }
                        )
                    }
                }

                // 3. Engine & Installed Voice Selector
                if (voiceState.availableEngines.isNotEmpty() || voiceState.availableVoices.isNotEmpty()) {
                    Surface(color = NavySurface, shape = MaterialTheme.shapes.medium) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("TTS Engine & Installed Voices", style = MaterialTheme.typography.titleMedium, color = HologramCyan)

                            if (voiceState.availableEngines.size > 1) {
                                Text("Installed Engines", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    voiceState.availableEngines.forEach { engine ->
                                        val selected = voiceState.activeEnginePackage == engine.packageName
                                        FilterChip(
                                            selected = selected,
                                            onClick = { viewModel.selectTtsEngine(engine.packageName) },
                                            label = { Text(engine.label, maxLines = 1, softWrap = false) }
                                        )
                                    }
                                }
                            }

                            Text(
                                text = "Installed Voices (tap to audition & lock a male voice)",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary
                            )

                            VoiceChoiceRow(
                                title = "Auto-Select Best Match",
                                subtitle = "Automatically chooses best installed ${if (voiceSettings.preferHindiLanguage) "Hindi" else "English"} voice for ${voiceSettings.voiceProfile.displayName}",
                                selected = voiceSettings.preferredVoiceName.isBlank(),
                                onClick = { viewModel.selectPreferredTtsVoice("") }
                            )

                            voiceState.availableVoices.take(12).forEach { voice ->
                                val selected = voiceSettings.preferredVoiceName == voice.name ||
                                    (voiceSettings.preferredVoiceName.isBlank() && voiceState.activeVoiceName == voice.name)
                                VoiceChoiceRow(
                                    title = voice.name,
                                    subtitle = voice.displayTitle(),
                                    selected = selected,
                                    accentMale = voice.detectedGender == VoiceGender.MALE,
                                    onClick = {
                                        viewModel.selectPreferredTtsVoice(voice.name)
                                    }
                                )
                            }
                        }
                    }
                }

                // 4. Existing Voice & Alert Cooldown Controls (Preserved)
                Surface(color = NavySurface, shape = MaterialTheme.shapes.medium) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Alerts & Recognition", style = MaterialTheme.typography.titleMedium, color = HologramCyan)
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
                            subtitle = "Use Hindi voice pack when installed; falls back to UK English male for English",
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
                    }
                }

                // 5. Supported Voice Commands
                Surface(color = NavySurface, shape = MaterialTheme.shapes.medium) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Supported Voice Commands", style = MaterialTheme.typography.titleMedium, color = HologramCyan)
                        Text(
                            "Recognizer accepts English and Hindi commands including the Jarvis / जार्विस wake prefix.",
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
private fun DiagnosticLine(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color = TextPrimary
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary,
            modifier = Modifier.padding(end = 12.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = valueColor
        )
    }
}

@Composable
private fun VoiceChoiceRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    accentMale: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) HologramCyan.copy(alpha = 0.14f) else ObsidianBlack.copy(alpha = 0.35f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (selected) HologramCyan else TextSecondary.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) HologramCyan else TextPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (accentMale) NeonMint else TextSecondary
                )
            }
            if (selected) {
                Icon(Icons.Filled.CheckCircle, contentDescription = "Selected voice", tint = HologramCyan)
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
