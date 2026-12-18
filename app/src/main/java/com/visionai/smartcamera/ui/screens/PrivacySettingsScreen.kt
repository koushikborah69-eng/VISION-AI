package com.visionai.smartcamera.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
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
fun PrivacySettingsScreen(
    viewModel: VisionViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val privacy by viewModel.privacySettings.collectAsStateWithLifecycle()

    val cameraGranted = ContextCompat.checkSelfPermission(
        context, Manifest.permission.CAMERA
    ) == PackageManager.PERMISSION_GRANTED
    val micGranted = ContextCompat.checkSelfPermission(
        context, Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED

    Scaffold(
        containerColor = ObsidianBlack,
        topBar = {
            VisionTopBar(
                title = "Privacy Settings",
                subtitle = "Zero-Upload On-Device Defaults",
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
                    .testTag("privacy_settings_screen"),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    color = NavySurface,
                    shape = MaterialTheme.shapes.medium,
                    border = androidx.compose.foundation.BorderStroke(1.dp, NeonMint.copy(alpha = 0.4f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = NeonMint)
                        Text("On-Device Processing Guarantee", style = MaterialTheme.typography.titleMedium, color = NeonMint)
                        Text(
                            "Live CameraX frames, LiteRT object detections, ML Kit OCR scans, and Hindi TTS run locally on your phone. No camera frames or videos are uploaded without explicit opt-in and configured Cloud AI.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }

                Surface(color = NavySurface, shape = MaterialTheme.shapes.medium) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsSwitchRow(
                            title = "Allow Optional Cloud AI Upload",
                            subtitle = "Disabled by default; requires configured Cloud AI backend",
                            checked = privacy.cloudAiOptIn,
                            onCheckedChange = { optIn -> viewModel.updatePrivacySettings { it.copy(cloudAiOptIn = optIn) } }
                        )
                        SettingsSwitchRow(
                            title = "Record Audio in Video",
                            subtitle = "Include microphone audio when recording dashcam or camera video",
                            checked = privacy.recordAudioInVideo,
                            onCheckedChange = { rec -> viewModel.updatePrivacySettings { it.copy(recordAudioInVideo = rec) } }
                        )
                        SettingsSwitchRow(
                            title = "Retain Local Diagnostic Logs",
                            subtitle = "Keep local runtime diagnostics for troubleshooting",
                            checked = privacy.retainDebugLogs,
                            onCheckedChange = { logs -> viewModel.updatePrivacySettings { it.copy(retainDebugLogs = logs) } }
                        )
                    }
                }

                Surface(color = NavySurface, shape = MaterialTheme.shapes.medium) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Permission Status", style = MaterialTheme.typography.titleMedium, color = HologramCyan)
                        Text("• Camera: ${if (cameraGranted) "Granted" else "Not Granted"}", color = TextPrimary)
                        Text("• Microphone (Optional): ${if (micGranted) "Granted" else "Not Granted"}", color = TextPrimary)
                        Text("• Broad Storage Permissions: Not Requested (Uses MediaStore & Android Photo Picker)", color = TextSecondary)
                    }
                }
            }
        }
    }
}
