package com.visionai.smartcamera.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.visionai.smartcamera.domain.model.CameraCalibrationConfig
import com.visionai.smartcamera.ui.theme.HazardAmber
import com.visionai.smartcamera.ui.theme.HologramCyan
import com.visionai.smartcamera.ui.theme.NavySurface
import com.visionai.smartcamera.ui.theme.ObsidianBlack
import com.visionai.smartcamera.ui.theme.TextPrimary
import com.visionai.smartcamera.ui.theme.TextSecondary

/**
 * Shared camera calibration dialog for perspective-aware distance and speed estimation.
 * Clearly distinguishes approximate focal length presets from measured camera calibration.
 */
@Composable
fun SpeedCalibrationDialog(
    initial: CameraCalibrationConfig,
    activeFrameWidth: Int = initial.frameWidthPx,
    onDismiss: () -> Unit,
    onSave: (CameraCalibrationConfig) -> Unit
) {
    val defaultFocal = if (initial.focalLengthPx > 0f) {
        initial.focalLengthPx.toInt().toString()
    } else {
        (activeFrameWidth.coerceAtLeast(640) * 1.12f).toInt().toString()
    }
    var calibrated by remember { mutableStateOf(initial.isCalibrated) }
    var focalText by remember { mutableStateOf(defaultFocal) }
    var heightText by remember { mutableStateOf(initial.cameraHeightMeters.toString()) }
    var horizonText by remember { mutableStateOf("%.2f".format(initial.horizonYRatio)) }
    var egoSpeedKmhText by remember { mutableStateOf((initial.egoSpeedMetersPerSec * 3.6f).toInt().toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavySurface,
        title = { Text("Speed & Distance Calibration", color = TextPrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Enable Calibrated Speed", color = TextPrimary)
                        Text(
                            text = if (calibrated) "ON — Speed estimates enabled" else "OFF — Tap switch or preset to enable",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (calibrated) HologramCyan else HazardAmber
                        )
                    }
                    Switch(
                        checked = calibrated,
                        onCheckedChange = { calibrated = it },
                        modifier = Modifier.testTag("calibration_enable_switch")
                    )
                }

                Text(
                    text = "Quick focal presets (approximate):",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = false,
                        onClick = {
                            focalText = (activeFrameWidth.coerceAtLeast(640) * 0.90f).toInt().toString()
                            calibrated = true
                        },
                        label = { Text("Wide", maxLines = 1, softWrap = false) }
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            focalText = (activeFrameWidth.coerceAtLeast(640) * 1.12f).toInt().toString()
                            calibrated = true
                        },
                        label = { Text("Standard", maxLines = 1, softWrap = false) }
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            focalText = (activeFrameWidth.coerceAtLeast(640) * 1.35f).toInt().toString()
                            calibrated = true
                        },
                        label = { Text("Tele", maxLines = 1, softWrap = false) }
                    )
                }

                OutlinedTextField(
                    value = focalText,
                    onValueChange = { focalText = it },
                    label = { Text("Focal Length (px, @ ${activeFrameWidth.coerceAtLeast(640)}w)") },
                    singleLine = true,
                    modifier = Modifier.testTag("calibration_focal_input")
                )
                OutlinedTextField(
                    value = heightText,
                    onValueChange = { heightText = it },
                    label = { Text("Camera Mount Height (m)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = horizonText,
                    onValueChange = { horizonText = it },
                    label = { Text("Horizon Y Ratio (0.30 - 0.70)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = egoSpeedKmhText,
                    onValueChange = { egoSpeedKmhText = it },
                    label = { Text("Own Vehicle Speed (km/h, 0 if stationary)") },
                    singleLine = true
                )
                Text(
                    text = "Note: Monocular camera speed is always labeled ESTIMATED. For best accuracy, measure your camera focal length at a known object distance (e.g. 10m). Leave disabled if uncalibrated.",
                    style = MaterialTheme.typography.bodySmall,
                    color = HazardAmber
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val focal = focalText.toFloatOrNull() ?: 0f
                    val height = (heightText.toFloatOrNull() ?: 1.25f).coerceIn(0.4f, 4.0f)
                    val horizon = (horizonText.toFloatOrNull() ?: 0.50f).coerceIn(0.30f, 0.70f)
                    val egoMps = (egoSpeedKmhText.toFloatOrNull() ?: 0f).coerceAtLeast(0f) / 3.6f
                    val refWidth = activeFrameWidth.coerceAtLeast(640)
                    onSave(
                        initial.copy(
                            isCalibrated = calibrated && focal > 0f,
                            focalLengthPx = focal.coerceAtLeast(0f),
                            cameraHeightMeters = height,
                            horizonYRatio = horizon,
                            egoSpeedMetersPerSec = egoMps,
                            referenceFrameWidthPx = refWidth
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = HologramCyan, contentColor = ObsidianBlack),
                modifier = Modifier.testTag("calibration_save_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
        }
    )
}
