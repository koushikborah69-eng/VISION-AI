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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.visionai.smartcamera.domain.model.HazardSeverity
import com.visionai.smartcamera.domain.model.HudMode
import com.visionai.smartcamera.domain.model.ModelStatus
import com.visionai.smartcamera.ui.components.CameraPermissionRationaleCard
import com.visionai.smartcamera.ui.components.HolographicScannerOverlay
import com.visionai.smartcamera.ui.components.MissingModelBanner
import com.visionai.smartcamera.ui.components.SpeedCalibrationDialog
import com.visionai.smartcamera.ui.theme.AlertCrimson
import com.visionai.smartcamera.ui.theme.DeepNavy
import com.visionai.smartcamera.ui.theme.ElectricBlue
import com.visionai.smartcamera.ui.theme.HazardAmber
import com.visionai.smartcamera.ui.theme.HologramCyan
import com.visionai.smartcamera.ui.theme.JetBrainsMonoFontFamily
import com.visionai.smartcamera.ui.theme.NavySurface
import com.visionai.smartcamera.ui.theme.NeonMint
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
    val hazards = liveFrame.hazards
    val sceneAnalysis by viewModel.sceneAnalysis.collectAsStateWithLifecycle()
    val calibration by viewModel.calibrationConfig.collectAsStateWithLifecycle()
    val horizonState by viewModel.horizonState.collectAsStateWithLifecycle()
    val deviceHealth by viewModel.deviceHealth.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanningEnabled.collectAsStateWithLifecycle()
    val appSettings by viewModel.appSettings.collectAsStateWithLifecycle()
    val voiceSettings by viewModel.voiceSettings.collectAsStateWithLifecycle()
    val activeHudMode by viewModel.activeHudMode.collectAsStateWithLifecycle()
    val ocrResult by viewModel.ocrResult.collectAsStateWithLifecycle()
    val ocrBusy by viewModel.ocrBusy.collectAsStateWithLifecycle()
    val measuredFps by viewModel.measuredFps.collectAsStateWithLifecycle()
    val analysisFrameSize = liveFrame.frameWidth to liveFrame.frameHeight
    val lastInferenceError by viewModel.lastInferenceError.collectAsStateWithLifecycle()
    val lastInferenceMs by viewModel.lastInferenceMs.collectAsStateWithLifecycle()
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
        viewModel.setActiveSourceMode(
            when (activeHudMode) {
                HudMode.DASHBOARD -> "DASHBOARD"
                HudMode.DASHCAM -> "DASHCAM"
                HudMode.OCR_SCAN -> "OCR"
            }
        )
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
            telemetries = telemetries,
            horizonState = horizonState,
            isCalibrated = calibration.isCalibrated,
            showLaneGuides = appSettings.laneGuidesEnabled,
            hoodMaskRatio = calibration.hoodMaskRatio,
            showCalibrationGuides = showCalibrationDialog
        )

        // Top Compact HUD Bar (Mode Switcher + Status Strip)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .onSizeChanged { topHudHeightPx = it.height }
                .background(
                    Brush.verticalGradient(
                        colors = listOf(ObsidianBlack.copy(alpha = 0.88f), ObsidianBlack.copy(alpha = 0.35f), Color.Transparent)
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Row 1: Unified Mode Switcher + Quick Utility Icons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = DeepNavy.copy(alpha = 0.90f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, HologramCyan.copy(alpha = 0.35f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        HudMode.entries.forEach { mode ->
                            val selected = activeHudMode == mode
                            Surface(
                                onClick = { viewModel.setHudMode(mode) },
                                color = if (selected) HologramCyan else Color.Transparent,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("hud_mode_${mode.name.lowercase()}")
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                    Text(
                                        text = mode.displayLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 10.sp
                                        ),
                                        color = if (selected) ObsidianBlack else TextPrimary,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                IconButton(
                    onClick = onOpenMemory,
                    modifier = Modifier.testTag("memory_button")
                ) {
                    Icon(Icons.Filled.History, contentDescription = "Visual memory", tint = HologramCyan)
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
            }

            // Row 2: Compact Status Strip (Delegate • FPS • Speed • Objects • Throttle)
            val vehicleSpeedText = if (calibration.egoSpeedMetersPerSec > 0f) {
                "${(calibration.egoSpeedMetersPerSec * 3.6f).toInt()} km/h"
            } else {
                "0 km/h"
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val delegateText = when (val s = modelStatus) {
                    is ModelStatus.Ready -> s.accelerator
                    ModelStatus.Loading -> "LOADING"
                    ModelStatus.NotInstalled -> "NO MODEL"
                    is ModelStatus.Error -> "ERROR"
                }
                StatusPill(
                    text = delegateText,
                    accent = if (modelStatus is ModelStatus.Ready) NeonMint else HazardAmber
                )
                StatusPill(
                    text = "${measuredFps.toInt()} FPS • $vehicleSpeedText • ${trackedObjects.size} obj",
                    accent = HologramCyan,
                    onClick = { showCalibrationDialog = true },
                    testTag = "top_status_chip"
                )
                if (horizonState.isLocked) {
                    StatusPill(
                        text = "HORIZON LOCKED",
                        accent = NeonMint,
                        onClick = { showCalibrationDialog = true },
                        testTag = "top_calibrate_chip"
                    )
                }
                StatusPill(
                    text = "ALL MODES ACTIVE",
                    accent = ElectricBlue
                )
                if (deviceHealth.isThrottled && appSettings.thermalAutoThrottle) {
                    StatusPill(
                        text = deviceHealth.throttleReason.ifBlank { "THROTTLED" },
                        accent = AlertCrimson
                    )
                }
                if (cameraState.isRecording) {
                    StatusPill(
                        text = "REC ${cameraState.recordingDurationSec}s",
                        accent = AlertCrimson
                    )
                }
            }

            MissingModelBanner(
                modelStatus = modelStatus,
                onOpenModelManager = onOpenModels
            )

            lastInferenceError?.let { err ->
                Surface(
                    color = AlertCrimson.copy(alpha = 0.28f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AlertCrimson),
                    modifier = Modifier.testTag("inference_error_banner")
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Bottom Compact HUD Deck (Mode-adaptive summary card + Controls Bar)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .onSizeChanged { bottomHudHeightPx = it.height }
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, ObsidianBlack.copy(alpha = 0.88f), ObsidianBlack.copy(alpha = 0.96f))
                    )
                )
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Mode-adaptive compact summary card
            when (activeHudMode) {
                HudMode.DASHBOARD -> {
                    val dashboardSpeedText = if (calibration.egoSpeedMetersPerSec > 0f) {
                        "${(calibration.egoSpeedMetersPerSec * 3.6f).toInt()} km/h"
                    } else {
                        "0 km/h"
                    }
                    Surface(
                        color = DeepNavy.copy(alpha = 0.90f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, HologramCyan.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth().testTag("hud_summary_dashboard")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "LIVE DASHBOARD • Spd: $dashboardSpeedText",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = HologramCyan,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "People: ${sceneAnalysis.peopleCount} • Vehicles: ${sceneAnalysis.vehicleCount}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = TextPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(
                                onClick = onOpenDashboard,
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("open_full_dashboard_button")
                            ) {
                                Text("DETAILS", color = HologramCyan, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
                HudMode.DASHCAM -> {
                    Surface(
                        color = DeepNavy.copy(alpha = 0.90f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            if (hazards.isNotEmpty()) AlertCrimson.copy(alpha = 0.7f) else HologramCyan.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("hud_summary_dashcam")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val topHazard = hazards.firstOrNull()
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (topHazard != null) {
                                    Icon(
                                        Icons.Filled.Warning,
                                        contentDescription = "Hazard alert",
                                        tint = if (topHazard.severity == HazardSeverity.CRITICAL) AlertCrimson else HazardAmber,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text(
                                    text = topHazard?.description ?: if (trackedObjects.isEmpty()) {
                                        "No object detected"
                                    } else {
                                        "Tracking ${telemetries.size} road • ${trackedObjects.size} total"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = if (topHazard != null) HazardAmber else TextPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(
                                onClick = { viewModel.toggleLongRangeRoi() },
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("toggle_long_range_button")
                            ) {
                                Icon(
                                    Icons.Filled.CenterFocusStrong,
                                    contentDescription = "Toggle long-range ROI",
                                    tint = if (appSettings.longRangeRoiEnabled) NeonMint else TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (appSettings.longRangeRoiEnabled) "ROI ON" else "LONG-RANGE",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (appSettings.longRangeRoiEnabled) NeonMint else HologramCyan,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            TextButton(
                                onClick = onOpenDashcam,
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("open_full_dashcam_button")
                            ) {
                                Text("LOG", color = HologramCyan, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
                HudMode.OCR_SCAN -> {
                    Surface(
                        color = DeepNavy.copy(alpha = 0.90f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, HologramCyan.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth().testTag("hud_summary_ocr")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (ocrBusy) "LIVE OCR SCANNING..." else "LIVE OCR SCAN",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = HologramCyan,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = ocrResult?.fullText?.replace('\n', ' ')?.ifBlank { "No text detected yet" }
                                        ?: "Point at road sign or text",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { viewModel.speakOcrResult() },
                                modifier = Modifier.testTag("hud_ocr_speak_button")
                            ) {
                                Icon(Icons.Filled.RecordVoiceOver, contentDescription = "Speak OCR text in Hindi", tint = NeonMint)
                            }
                            IconButton(
                                onClick = onOpenOcr,
                                modifier = Modifier.testTag("open_full_ocr_button")
                            ) {
                                Icon(Icons.Filled.DocumentScanner, contentDescription = "Open full OCR scanner", tint = HologramCyan)
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = showOpticsControls) {
                Surface(
                    color = DeepNavy.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, HologramCyan.copy(alpha = 0.3f))
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                        Text(
                            text = "Zoom ${"%.1f".format(cameraState.zoomRatio)}x",
                            style = MaterialTheme.typography.labelMedium,
                            color = HologramCyan
                        )
                        Slider(
                            value = cameraState.zoomRatio,
                            onValueChange = { viewModel.setZoom(it) },
                            valueRange = cameraState.minZoomRatio..cameraState.maxZoomRatio.coerceAtLeast(1.1f),
                            colors = SliderDefaults.colors(thumbColor = HologramCyan, activeTrackColor = ElectricBlue)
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
                                colors = SliderDefaults.colors(thumbColor = HologramCyan, activeTrackColor = HologramCyan)
                            )
                        }
                    }
                }
            }

            // Primary Bottom Action Bar: HINDI VOICE | CAPTURE | SETTINGS
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = { viewModel.toggleHindiVoice() },
                    color = if (voiceSettings.ttsEnabled) NeonMint.copy(alpha = 0.18f) else DeepNavy.copy(alpha = 0.90f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (voiceSettings.ttsEnabled) NeonMint else NavyOutlineFallback
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("hindi_voice_toggle_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (voiceSettings.ttsEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = "Toggle Hindi voice alerts",
                            tint = if (voiceSettings.ttsEnabled) NeonMint else TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (voiceSettings.ttsEnabled) "HINDI: ON" else "HINDI: OFF",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = if (voiceSettings.ttsEnabled) NeonMint else TextSecondary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                // Shutter CAPTURE (saves frame + metadata JSON)
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .border(3.dp, HologramCyan, CircleShape)
                        .padding(5.dp)
                        .clip(CircleShape)
                        .background(TextPrimary)
                        .clickable { viewModel.captureFrameWithMetadata() }
                        .testTag("capture_photo_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "CAP",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 9.sp),
                        color = ObsidianBlack,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Surface(
                    onClick = onOpenSettings,
                    color = DeepNavy.copy(alpha = 0.90f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, HologramCyan.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("settings_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Settings,
                            contentDescription = "Open settings",
                            tint = HologramCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "SETTINGS",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = TextPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Secondary Icon Row (Gallery, Optics, Voice Mic, Video, Switch Camera)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onOpenGallery, modifier = Modifier.testTag("gallery_button")) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = "Open gallery", tint = TextSecondary)
                }
                IconButton(
                    onClick = { showOpticsControls = !showOpticsControls },
                    modifier = Modifier.testTag("optics_button")
                ) {
                    Icon(
                        Icons.Filled.Tune,
                        contentDescription = "Zoom and exposure",
                        tint = if (showOpticsControls) HologramCyan else TextSecondary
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
                        Icons.Filled.Mic,
                        contentDescription = "Voice command",
                        tint = if (voiceState.isListening) AlertCrimson else HologramCyan
                    )
                }
                IconButton(
                    onClick = {
                        if (!hasMicPermission && !cameraState.isRecording) {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                        viewModel.toggleVideoRecording()
                    },
                    modifier = Modifier.testTag("record_video_button")
                ) {
                    Icon(
                        if (cameraState.isRecording) Icons.Filled.Stop else Icons.Filled.Videocam,
                        contentDescription = if (cameraState.isRecording) "Stop recording" else "Record video",
                        tint = if (cameraState.isRecording) AlertCrimson else TextSecondary
                    )
                }
                IconButton(
                    onClick = { previewViewRef?.let { viewModel.switchCamera(lifecycleOwner, it) } },
                    modifier = Modifier.testTag("switch_camera_button")
                ) {
                    Icon(Icons.Filled.Cameraswitch, contentDescription = "Switch camera", tint = HologramCyan)
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 190.dp)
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
            },
            onAutoHorizon = { viewModel.autoCalibrateHorizon() },
            onReset = {
                viewModel.resetHorizonCalibration()
                showCalibrationDialog = false
            }
        )
    }
}

private val NavyOutlineFallback = Color(0xFF28425E)

@Composable
private fun StatusPill(
    text: String,
    accent: Color,
    onClick: (() -> Unit)? = null,
    testTag: String? = null
) {
    val baseModifier = Modifier
        .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
        .then(if (onClick != null) Modifier.heightIn(min = 48.dp) else Modifier)

    if (onClick != null) {
        Surface(
            onClick = onClick,
            color = DeepNavy.copy(alpha = 0.88f),
            shape = RoundedCornerShape(50),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
            modifier = baseModifier
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    ),
                    color = accent,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    } else {
        Surface(
            color = DeepNavy.copy(alpha = 0.85f),
            shape = RoundedCornerShape(50),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
            modifier = baseModifier
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    ),
                    color = accent,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
