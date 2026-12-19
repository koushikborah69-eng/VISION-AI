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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.visionai.smartcamera.domain.model.HazardSeverity
import com.visionai.smartcamera.ui.components.HolographicScannerOverlay
import com.visionai.smartcamera.ui.components.MissingModelBanner
import com.visionai.smartcamera.ui.components.SpeedCalibrationDialog
import com.visionai.smartcamera.ui.components.VisionTopBar
import com.visionai.smartcamera.ui.theme.AlertCrimson
import com.visionai.smartcamera.ui.theme.DeepNavy
import com.visionai.smartcamera.ui.theme.HazardAmber
import com.visionai.smartcamera.ui.theme.HologramCyan
import com.visionai.smartcamera.ui.theme.NavySurface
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
    val liveFrame by viewModel.liveFrame.collectAsStateWithLifecycle()
    val trackedObjects = liveFrame.tracks
    val telemetries = liveFrame.telemetries
    val hazards = liveFrame.hazards
    val calibration by viewModel.calibrationConfig.collectAsStateWithLifecycle()
    val horizonState by viewModel.horizonState.collectAsStateWithLifecycle()
    val modelStatus by viewModel.modelStatus.collectAsStateWithLifecycle()
    val appSettings by viewModel.appSettings.collectAsStateWithLifecycle()
    val analysisFrameSize = liveFrame.frameWidth to liveFrame.frameHeight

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
                    safeBottomPx = safeBottom,
                    telemetries = telemetries,
                    horizonState = horizonState,
                    isCalibrated = calibration.isCalibrated,
                    showLaneGuides = appSettings.laneGuidesEnabled,
                    hoodMaskRatio = calibration.hoodMaskRatio,
                    showCalibrationGuides = showCalibrationDialog,
                    hudOrangeHighlights = appSettings.hudOrangeHighlights,
                    showScanningAnimation = appSettings.scanningAnimationEnabled,
                    isModelReady = modelStatus is com.visionai.smartcamera.domain.model.ModelStatus.Ready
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
                            "Objects Tracked: ${telemetries.size}"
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
                            text = "No vehicles or pedestrians currently detected in dashcam view.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                } else {
                    items(telemetries, key = { it.trackId }) { item ->
                        val accent = com.visionai.smartcamera.ui.components.detectionOverlayColor(item.category)
                        Surface(
                            color = NavySurface,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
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
                                        text = "#${item.trackId} ${item.label.uppercase()} (${(item.confidence * 100).toInt()}%)",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "Dist: " + (item.estimatedDistanceMeters?.let {
                                            "~${"%.1f".format(it)}m (${item.distanceMethod})"
                                        } ?: "N/A"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                    Text(
                                        text = item.speedStatusNote,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (item.isSpeedAvailable) accent else HazardAmber
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = item.estimatedSpeedKmh?.let { "${it.toInt()} km/h" } ?: "--",
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = if (item.isSpeedAvailable) accent else HazardAmber
                                    )
                                    Text(
                                        text = item.speedReliability.badgeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCalibrationDialog) {
        SpeedCalibrationDialog(
            initial = calibration,
            activeFrameWidth = analysisFrameSize.first.takeIf { it > 0 } ?: calibration.frameWidthPx,
            onDismiss = { showCalibrationDialog = false },
            onSave = { updated ->
                viewModel.updateCalibration(updated)
                showCalibrationDialog = false
            },
            onAutoHorizon = { viewModel.autoCalibrateHorizon() },
            onReset = {
                viewModel.resetHorizonCalibration()
                showCalibrationDialog = false
            }
        )
    }
}
