package com.visionai.smartcamera.ui.screens

import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.visionai.smartcamera.domain.model.CameraCalibrationConfig
import com.visionai.smartcamera.domain.model.HazardSeverity
import com.visionai.smartcamera.ui.components.HolographicScannerOverlay
import com.visionai.smartcamera.ui.components.MissingModelBanner
import com.visionai.smartcamera.ui.components.VisionTopBar
import com.visionai.smartcamera.ui.theme.AlertCrimson
import com.visionai.smartcamera.ui.theme.DeepNavy
import com.visionai.smartcamera.ui.theme.HazardAmber
import com.visionai.smartcamera.ui.theme.HologramCyan
import com.visionai.smartcamera.ui.theme.NavySurface
import com.visionai.smartcamera.ui.theme.NeonMint
import com.visionai.smartcamera.ui.theme.ObsidianBlack
import com.visionai.smartcamera.ui.theme.TextPrimary
import com.visionai.smartcamera.ui.theme.TextSecondary
import com.visionai.smartcamera.ui.viewmodel.VisionViewModel

@Composable
fun DashcamScreen(
    viewModel: VisionViewModel,
    onBack: () -> Unit,
    onOpenModels: () -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraState by viewModel.cameraState.collectAsStateWithLifecycle()
    val trackedObjects by viewModel.trackedObjects.collectAsStateWithLifecycle()
    val telemetries by viewModel.vehicleTelemetries.collectAsStateWithLifecycle()
    val hazards by viewModel.dashcamHazards.collectAsStateWithLifecycle()
    val calibration by viewModel.calibrationConfig.collectAsStateWithLifecycle()
    val modelStatus by viewModel.modelStatus.collectAsStateWithLifecycle()
    val appSettings by viewModel.appSettings.collectAsStateWithLifecycle()
    val analysisFrameSize by viewModel.analysisFrameSize.collectAsStateWithLifecycle()

    var showCalibrationDialog by remember { mutableStateOf(false) }
    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    DisposableEffect(lifecycleOwner, previewViewRef) {
        viewModel.setActiveSourceMode("DASHCAM")
        val pv = previewViewRef
        if (pv != null) {
            viewModel.bindCamera(lifecycleOwner, pv, useBackCamera = true)
        }
        onDispose {
            viewModel.setActiveSourceMode("CAMERA")
            viewModel.unbindCamera()
        }
    }

    Scaffold(
        containerColor = ObsidianBlack,
        topBar = {
            VisionTopBar(
                title = "Dashcam Mode",
                subtitle = if (calibration.isCalibrated) "Calibrated Kinematics" else "Uncalibrated (Speed/Dist Unavailable)",
                onBack = onBack,
                actions = {
                    IconButton(
                        onClick = { showCalibrationDialog = true },
                        modifier = Modifier.testTag("dashcam_calibration_button")
                    ) {
                        Icon(Icons.Filled.Tune, contentDescription = "Camera calibration", tint = HologramCyan)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .testTag("dashcam_screen")
        ) {
            // Top Preview + Hazard HUD
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1.2f)
                    .background(ObsidianBlack)
            ) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                        }.also { pv ->
                            previewViewRef = pv
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                val density = androidx.compose.ui.platform.LocalDensity.current
                val safeTop = if (hazards.isNotEmpty()) with(density) { 84.dp.toPx() } else 0f
                val safeBottom = with(density) { 48.dp.toPx() }
                HolographicScannerOverlay(
                    tracks = trackedObjects,
                    isScanning = true,
                    showHudGrid = appSettings.hudGridEnabled,
                    frameWidth = analysisFrameSize.first,
                    frameHeight = analysisFrameSize.second,
                    safeTopPx = safeTop,
                    safeBottomPx = safeBottom
                )

                if (hazards.isNotEmpty()) {
                    val topHazard = hazards.first()
                    val bannerColor = if (topHazard.severity == HazardSeverity.CRITICAL) AlertCrimson else HazardAmber
                    Surface(
                        color = bannerColor.copy(alpha = 0.92f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(12.dp)
                            .fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Warning, contentDescription = "Road hazard", tint = ObsidianBlack)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(topHazard.title, style = MaterialTheme.typography.labelLarge, color = ObsidianBlack)
                                Text(topHazard.description, style = MaterialTheme.typography.bodySmall, color = ObsidianBlack)
                            }
                        }
                    }
                }

                // Dashcam record floating bar
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(ObsidianBlack.copy(alpha = 0.7f))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (cameraState.isRecording) {
                            "RECORDING • ${cameraState.recordingDurationSec}s"
                        } else {
                            "Vehicles Tracked: ${telemetries.size}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (cameraState.isRecording) AlertCrimson else HologramCyan
                    )

                    Button(
                        onClick = { viewModel.toggleVideoRecording() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (cameraState.isRecording) AlertCrimson else HologramCyan,
                            contentColor = ObsidianBlack
                        ),
                        modifier = Modifier.testTag("dashcam_record_button")
                    ) {
                        Icon(
                            imageVector = if (cameraState.isRecording) Icons.Filled.Stop else Icons.Filled.FiberManualRecord,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (cameraState.isRecording) "Stop" else "Record")
                    }
                }
            }

            // Bottom Telemetry Panel
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.9f)
                    .background(DeepNavy)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    MissingModelBanner(
                        modelStatus = modelStatus,
                        onOpenModelManager = onOpenModels
                    )
                }

                if (!calibration.isCalibrated) {
                    item {
                        Surface(
                            color = NavySurface,
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, HazardAmber.copy(alpha = 0.6f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Calibration Required for Speed & Distance",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = HazardAmber
                                    )
                                    Text(
                                        text = "Uncalibrated values are hidden to prevent fabricated km/h or distance readings.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                OutlinedButton(onClick = { showCalibrationDialog = true }) {
                                    Text("Calibrate", color = HologramCyan)
                                }
                            }
                        }
                    }
                }

                if (telemetries.isEmpty()) {
                    item {
                        Text(
                            text = "No vehicles currently detected in dashcam view.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                } else {
                    items(telemetries, key = { it.trackId }) { item ->
                        Surface(
                            color = NavySurface,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, HologramCyan.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "#${item.trackId} ${item.label.uppercase()} (${(item.confidence * 100).toInt()}%)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = item.estimatedSpeedKmh?.let { "${"%.1f".format(it)} km/h (est.)" }
                                            ?: "Speed N/A",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (item.isSpeedAvailable) NeonMint else HazardAmber
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Distance: " + (item.estimatedDistanceMeters?.let {
                                        "~${"%.1f".format(it)} m (estimated)"
                                    } ?: "Unavailable") + " • ${item.speedStatusNote}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCalibrationDialog) {
        CalibrationDialog(
            initial = calibration,
            onDismiss = { showCalibrationDialog = false },
            onSave = { updated ->
                viewModel.updateCalibration(updated)
                showCalibrationDialog = false
            }
        )
    }
}

@Composable
private fun CalibrationDialog(
    initial: CameraCalibrationConfig,
    onDismiss: () -> Unit,
    onSave: (CameraCalibrationConfig) -> Unit
) {
    var calibrated by remember { mutableStateOf(initial.isCalibrated) }
    var focalText by remember {
        mutableStateOf(if (initial.focalLengthPx > 0f) initial.focalLengthPx.toString() else "720")
    }
    var heightText by remember { mutableStateOf(initial.cameraHeightMeters.toString()) }
    var egoSpeedKmhText by remember { mutableStateOf((initial.egoSpeedMetersPerSec * 3.6f).toInt().toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavySurface,
        title = { Text("Dashcam Calibration", color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Enable Calibrated Estimates", color = TextPrimary)
                    Switch(checked = calibrated, onCheckedChange = { calibrated = it })
                }
                OutlinedTextField(
                    value = focalText,
                    onValueChange = { focalText = it },
                    label = { Text("Camera Focal Length (px)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = heightText,
                    onValueChange = { heightText = it },
                    label = { Text("Mount Height (meters)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = egoSpeedKmhText,
                    onValueChange = { egoSpeedKmhText = it },
                    label = { Text("Reference Ego Speed (km/h)") },
                    singleLine = true
                )
                Text(
                    text = "Only enable when you have measured your device lens focal length. Speed & distance remain clearly labeled as estimates.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val focal = focalText.toFloatOrNull() ?: 0f
                    val height = heightText.toFloatOrNull() ?: 1.25f
                    val egoMps = (egoSpeedKmhText.toFloatOrNull() ?: 0f) / 3.6f
                    onSave(
                        initial.copy(
                            isCalibrated = calibrated && focal > 0f,
                            focalLengthPx = focal,
                            cameraHeightMeters = height,
                            egoSpeedMetersPerSec = egoMps
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = HologramCyan, contentColor = ObsidianBlack)
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) }
        }
    )
}
