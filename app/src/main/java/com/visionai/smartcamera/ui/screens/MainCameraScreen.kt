package com.visionai.smartcamera.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.visionai.smartcamera.ui.components.CameraPermissionRationaleCard
import com.visionai.smartcamera.ui.components.HolographicScannerOverlay
import com.visionai.smartcamera.ui.components.LiveDetectionPanel
import com.visionai.smartcamera.ui.components.MissingModelBanner
import com.visionai.smartcamera.ui.components.ModelStatusBadge
import com.visionai.smartcamera.ui.components.SpeedCalibrationDialog
import com.visionai.smartcamera.ui.theme.AlertCrimson
import com.visionai.smartcamera.ui.theme.DeepNavy
import com.visionai.smartcamera.ui.theme.ElectricBlue
import com.visionai.smartcamera.ui.theme.HologramCyan
import com.visionai.smartcamera.ui.theme.NavySurface
import com.visionai.smartcamera.ui.theme.ObsidianBlack
import com.visionai.smartcamera.ui.theme.TextPrimary
import com.visionai.smartcamera.ui.theme.TextSecondary
import com.visionai.smartcamera.ui.viewmodel.NavigationCommand
import com.visionai.smartcamera.ui.viewmodel.VisionViewModel

@Composable
fun MainCameraScreen(
    viewModel: VisionViewModel,
    onOpenDashboard: () -> Unit,
    onOpenDashcam: () -> Unit,
    onOpenOcr: () -> Unit,
    onOpenGallery: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val cameraState by viewModel.cameraState.collectAsStateWithLifecycle()
    val modelStatus by viewModel.modelStatus.collectAsStateWithLifecycle()
    val liveFrame by viewModel.liveFrame.collectAsStateWithLifecycle()
    val trackedObjects = liveFrame.tracks
    val telemetries = liveFrame.telemetries
    val calibration by viewModel.calibrationConfig.collectAsStateWithLifecycle()
    val sceneConditions by viewModel.sceneConditions.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanningEnabled.collectAsStateWithLifecycle()
    val appSettings by viewModel.appSettings.collectAsStateWithLifecycle()
    val measuredFps by viewModel.measuredFps.collectAsStateWithLifecycle()
    val analysisFrameSize = liveFrame.frameWidth to liveFrame.frameHeight
    val lastInferenceError by viewModel.lastInferenceError.collectAsStateWithLifecycle()
    val lastInferenceMs by viewModel.lastInferenceMs.collectAsStateWithLifecycle()
    val framesAnalyzed by viewModel.framesAnalyzed.collectAsStateWithLifecycle()
    val topRawScore by viewModel.topRawScore.collectAsStateWithLifecycle()
    val topRawLabel by viewModel.topRawLabel.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val statusToast by viewModel.statusToast.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusToast) {
        statusToast?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearToast()
        }
    }

    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var showOpticsControls by remember { mutableStateOf(false) }
    var showCalibrationDialog by remember { mutableStateOf(false) }
    var topHudHeightPx by remember { mutableIntStateOf(0) }
    var bottomHudHeightPx by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        viewModel.navCommands.collect { cmd ->
            when (cmd) {
                NavigationCommand.OpenDashcam -> onOpenDashcam()
                NavigationCommand.OpenOcr -> onOpenOcr()
                NavigationCommand.OpenMemory -> onOpenMemory()
                NavigationCommand.OpenCamera -> Unit
            }
        }
    }

    if (!hasCameraPermission) {
        CameraPermissionRationaleCard(
            onRequestPermission = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
            onOpenSystemSettings = {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null)
                )
                context.startActivity(intent)
            }
        )
        return
    }

    DisposableEffect(lifecycleOwner, previewViewRef) {
        viewModel.setActiveSourceMode("CAMERA")
        val pv = previewViewRef
        if (pv != null) {
            viewModel.bindCamera(lifecycleOwner, pv)
        }
        onDispose {
            viewModel.unbindCamera()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("main_camera_screen")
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
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        viewModel.tapToFocus(offset.x, offset.y)
                    }
                }
        )

        HolographicScannerOverlay(
            tracks = trackedObjects,
            isScanning = isScanning,
            showHudGrid = appSettings.hudGridEnabled,
            frameWidth = analysisFrameSize.first,
            frameHeight = analysisFrameSize.second,
            safeTopPx = topHudHeightPx.toFloat(),
            safeBottomPx = bottomHudHeightPx.toFloat(),
            telemetries = telemetries
        )

        // Top HUD Controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .onSizeChanged { topHudHeightPx = it.height }
                .background(
                    Brush.verticalGradient(
                        colors = listOf(ObsidianBlack.copy(alpha = 0.85f), Color.Transparent)
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ModelStatusBadge(
                    status = modelStatus,
                    fps = measuredFps,
                    objectCount = trackedObjects.size,
                    modifier = Modifier.weight(1f, fill = false)
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (cameraState.isRecording) {
                        Surface(
                            color = AlertCrimson.copy(alpha = 0.9f),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.padding(end = 6.dp)
                        ) {
                            Text(
                                text = "REC ${cameraState.recordingDurationSec}s",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = { viewModel.cycleFlash() },
                        modifier = Modifier.testTag("flash_button")
                    ) {
                        Icon(
                            imageVector = when (cameraState.flashMode) {
                                ImageCapture.FLASH_MODE_ON -> Icons.Filled.FlashOn
                                ImageCapture.FLASH_MODE_AUTO -> Icons.Filled.FlashAuto
                                else -> Icons.Filled.FlashOff
                            },
                            contentDescription = "Cycle flash mode",
                            tint = if (cameraState.flashMode == ImageCapture.FLASH_MODE_OFF) TextSecondary else HologramCyan
                        )
                    }

                    IconButton(
                        onClick = {
                            if (!hasMicPermission) {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else if (voiceState.isListening) {
                                viewModel.stopVoiceCommandListening()
                            } else {
                                viewModel.startVoiceCommandListening {
                                    previewViewRef?.let { viewModel.switchCamera(lifecycleOwner, it) }
                                }
                            }
                        },
                        modifier = Modifier.testTag("voice_mic_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = "Hindi voice command",
                            tint = if (voiceState.isListening) AlertCrimson else HologramCyan
                        )
                    }

                    IconButton(
                        onClick = onOpenMemory,
                        modifier = Modifier.testTag("memory_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.History,
                            contentDescription = "Visual memory and history",
                            tint = HologramCyan
                        )
                    }

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "App settings",
                            tint = TextPrimary
                        )
                    }
                }
            }

            MissingModelBanner(
                modelStatus = modelStatus,
                onOpenModelManager = onOpenModels
            )

            lastInferenceError?.let { err ->
                Surface(
                    color = AlertCrimson.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, AlertCrimson),
                    modifier = Modifier.testTag("inference_error_banner")
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (modelStatus is com.visionai.smartcamera.domain.model.ModelStatus.Ready && lastInferenceError == null) {
                val ready = modelStatus as com.visionai.smartcamera.domain.model.ModelStatus.Ready
                val topText = if (topRawLabel.isNotBlank() && topRawScore > 0f) {
                    "Top: $topRawLabel ${(topRawScore * 100).toInt()}%"
                } else {
                    "No detections yet"
                }
                val condFlags = buildList {
                    if (sceneConditions.isLowLight) add("LOW LIGHT")
                    if (sceneConditions.isMotionBlurred) add("BLUR")
                }
                val condSuffix = if (condFlags.isNotEmpty()) " • ${condFlags.joinToString("/")}" else ""
                val diagLine = if (!isScanning) {
                    "Detection paused • ${ready.inputWidth}x${ready.inputHeight} ${ready.inputType}"
                } else if (framesAnalyzed == 0L) {
                    "Waiting for camera frames... (rx=${cameraState.analysisFramesReceived})"
                } else {
                    "${analysisFrameSize.first}x${analysisFrameSize.second}→${ready.inputWidth} • ${framesAnalyzed}f • ${lastInferenceMs}ms • $topText$condSuffix"
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = DeepNavy.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(10.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, HologramCyan.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .testTag("inference_diagnostics_strip")
                    ) {
                        Text(
                            text = diagLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = HologramCyan,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    if (!calibration.isCalibrated) {
                        Surface(
                            onClick = { showCalibrationDialog = true },
                            color = com.visionai.smartcamera.ui.theme.HazardAmber.copy(alpha = 0.92f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("top_calibrate_chip")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = "CALIBRATE",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold
                                    ),
                                    color = ObsidianBlack,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            cameraState.errorMessage?.let { err ->
                Surface(
                    color = AlertCrimson.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, AlertCrimson)
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }

        // Bottom Holographic Deck
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .onSizeChanged { bottomHudHeightPx = it.height }
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, ObsidianBlack.copy(alpha = 0.92f))
                    )
                )
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LiveDetectionPanel(
                tracks = trackedObjects,
                isScanning = isScanning,
                isModelReady = modelStatus is com.visionai.smartcamera.domain.model.ModelStatus.Ready,
                confidenceThreshold = appSettings.confidenceThreshold,
                telemetries = telemetries,
                isCalibrated = calibration.isCalibrated,
                onOpenCalibration = { showCalibrationDialog = true }
            )

            AnimatedVisibility(visible = showOpticsControls) {
                Surface(
                    color = DeepNavy.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(16.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, HologramCyan.copy(alpha = 0.3f))
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text(
                            text = "Zoom ${"%.1f".format(cameraState.zoomRatio)}x",
                            style = MaterialTheme.typography.labelMedium,
                            color = HologramCyan
                        )
                        Slider(
                            value = cameraState.zoomRatio,
                            onValueChange = { viewModel.setZoom(it) },
                            valueRange = cameraState.minZoomRatio..cameraState.maxZoomRatio.coerceAtLeast(1.1f),
                            colors = SliderDefaults.colors(
                                thumbColor = HologramCyan,
                                activeTrackColor = ElectricBlue
                            )
                        )
                        if (cameraState.exposureRange.last > cameraState.exposureRange.first) {
                            Text(
                                text = "Exposure EV ${cameraState.exposureIndex}",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                            Slider(
                                value = cameraState.exposureIndex.toFloat(),
                                onValueChange = { viewModel.setExposure(it.toInt()) },
                                valueRange = cameraState.exposureRange.first.toFloat()..cameraState.exposureRange.last.toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = HologramCyan,
                                    activeTrackColor = HologramCyan
                                )
                            )
                        }
                    }
                }
            }

            // Mode Switcher Pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                ModeChip(
                    label = "DASHBOARD",
                    icon = Icons.Filled.Analytics,
                    onClick = onOpenDashboard,
                    testTag = "mode_dashboard"
                )
                ModeChip(
                    label = "DASHCAM",
                    icon = Icons.Filled.DirectionsCar,
                    onClick = onOpenDashcam,
                    testTag = "mode_dashcam"
                )
                ModeChip(
                    label = "OCR SCAN",
                    icon = Icons.Filled.DocumentScanner,
                    onClick = onOpenOcr,
                    testTag = "mode_ocr"
                )
                ModeChip(
                    label = if (isScanning) "STOP AI" else "START AI",
                    icon = if (isScanning) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                    onClick = { viewModel.toggleScanning() },
                    testTag = "mode_toggle_scan"
                )
            }

            // Primary Camera Controls Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onOpenGallery,
                    modifier = Modifier
                        .size(52.dp)
                        .background(NavySurface.copy(alpha = 0.88f), CircleShape)
                        .border(1.dp, HologramCyan.copy(alpha = 0.45f), CircleShape)
                        .testTag("gallery_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PhotoLibrary,
                        contentDescription = "Open gallery",
                        tint = TextPrimary
                    )
                }

                IconButton(
                    onClick = { showOpticsControls = !showOpticsControls },
                    modifier = Modifier
                        .size(48.dp)
                        .background(NavySurface.copy(alpha = 0.88f), CircleShape)
                        .testTag("optics_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = "Zoom and exposure controls",
                        tint = if (showOpticsControls) HologramCyan else TextSecondary
                    )
                }

                // Photo Shutter Button
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .border(3.dp, HologramCyan, CircleShape)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(TextPrimary)
                        .clickable { viewModel.capturePhoto() }
                        .testTag("capture_photo_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .border(1.5.dp, ObsidianBlack.copy(alpha = 0.35f), CircleShape)
                    )
                }

                // Video Record Toggle
                IconButton(
                    onClick = {
                        if (!hasMicPermission && !cameraState.isRecording) {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                        viewModel.toggleVideoRecording()
                    },
                    modifier = Modifier
                        .size(52.dp)
                        .background(
                            if (cameraState.isRecording) AlertCrimson else NavySurface.copy(alpha = 0.88f),
                            CircleShape
                        )
                        .border(
                            1.dp,
                            if (cameraState.isRecording) AlertCrimson else ElectricBlue,
                            CircleShape
                        )
                        .testTag("record_video_button")
                ) {
                    Icon(
                        imageVector = if (cameraState.isRecording) Icons.Filled.Stop else Icons.Filled.Videocam,
                        contentDescription = if (cameraState.isRecording) "Stop recording" else "Start video recording",
                        tint = TextPrimary
                    )
                }

                // Switch Camera
                IconButton(
                    onClick = {
                        previewViewRef?.let { viewModel.switchCamera(lifecycleOwner, it) }
                    },
                    modifier = Modifier
                        .size(52.dp)
                        .background(NavySurface.copy(alpha = 0.88f), CircleShape)
                        .border(1.dp, HologramCyan.copy(alpha = 0.45f), CircleShape)
                        .testTag("switch_camera_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Cameraswitch,
                        contentDescription = "Switch front or rear camera",
                        tint = HologramCyan
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 172.dp)
        )
    }

    if (showCalibrationDialog) {
        SpeedCalibrationDialog(
            initial = calibration,
            activeFrameWidth = analysisFrameSize.first.takeIf { it > 0 } ?: calibration.frameWidthPx,
            onDismiss = { showCalibrationDialog = false },
            onSave = { updated ->
                viewModel.updateCalibration(updated)
                showCalibrationDialog = false
            }
        )
    }
}

@Composable
private fun ModeChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        color = DeepNavy.copy(alpha = 0.88f),
        shape = RoundedCornerShape(50),
        border = androidx.compose.foundation.BorderStroke(1.dp, HologramCyan.copy(alpha = 0.4f)),
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = HologramCyan,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimary
            )
        }
    }
}
