package com.visionai.smartcamera.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Surface as AndroidSurface
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.NightlightRound
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import com.visionai.smartcamera.domain.logic.CoordinateMapper
import com.visionai.smartcamera.domain.logic.OrientationLockMode
import com.visionai.smartcamera.domain.logic.TrackingLineHelper
import com.visionai.smartcamera.domain.model.HazardSeverity
import com.visionai.smartcamera.domain.model.HudMode
import com.visionai.smartcamera.domain.model.ModelStatus
import com.visionai.smartcamera.sensors.GpsLockStatus
import com.visionai.smartcamera.ui.components.CameraPermissionRationaleCard
import com.visionai.smartcamera.ui.components.HolographicScannerOverlay
import com.visionai.smartcamera.ui.components.Mark85BottomPanel
import com.visionai.smartcamera.ui.components.Mark85LeftPanel
import com.visionai.smartcamera.ui.components.Mark85RightPanel
import com.visionai.smartcamera.ui.components.Mark85TopPanel
import com.visionai.smartcamera.ui.components.MissingModelBanner
import com.visionai.smartcamera.ui.components.SelectedTargetCard
import com.visionai.smartcamera.ui.components.SpeedCalibrationDialog
import com.visionai.smartcamera.ui.theme.AlertCrimson
import com.visionai.smartcamera.ui.theme.DeepNavy
import com.visionai.smartcamera.ui.theme.HazardAmber
import com.visionai.smartcamera.ui.theme.JetBrainsMonoFontFamily
import com.visionai.smartcamera.ui.theme.Mark85BorderCyan
import com.visionai.smartcamera.ui.theme.Mark85Cyan
import com.visionai.smartcamera.ui.theme.Mark85Glass
import com.visionai.smartcamera.ui.theme.Mark85OrangeBright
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
    val snackbarHostState = remember { SnackbarHostState() }
    val uiScope = rememberCoroutineScope()

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        viewModel.refreshLocationPermissionState()
        if (!granted) {
            uiScope.launch {
                val res = snackbarHostState.showSnackbar(
                    message = "Location permission required for real GPS speed. Showing -- km/h.",
                    actionLabel = "Settings",
                    duration = SnackbarDuration.Long
                )
                if (res == SnackbarResult.ActionPerformed) {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null)
                    )
                    context.startActivity(intent)
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasCameraPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                hasMicPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                viewModel.refreshLocationPermissionState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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
    val compassState by viewModel.compassState.collectAsStateWithLifecycle()
    val gpsState by viewModel.gpsState.collectAsStateWithLifecycle()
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
    val speedLimitState by viewModel.speedLimitState.collectAsStateWithLifecycle()
    val nightVisionState by viewModel.nightVisionState.collectAsStateWithLifecycle()
    val orientationLockMode by viewModel.orientationLockMode.collectAsStateWithLifecycle()
    val statusToast by viewModel.statusToast.collectAsStateWithLifecycle()

    // Apply manual orientation lock (AUTO / PORT / LAND) cleanly without restarting CameraX.
    LaunchedEffect(orientationLockMode) {
        val activity = context as? Activity ?: return@LaunchedEffect
        activity.requestedOrientation = when (orientationLockMode) {
            OrientationLockMode.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            OrientationLockMode.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            OrientationLockMode.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    // Keep CameraX target rotation and compass heading synced across Portrait <-> Landscape
    // without recreating the Activity or restarting the camera preview.
    DisposableEffect(context) {
        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val readRotation: () -> Int = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.display?.rotation ?: AndroidSurface.ROTATION_0
            } else {
                @Suppress("DEPRECATION")
                (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)
                    ?.defaultDisplay?.rotation ?: AndroidSurface.ROTATION_0
            }
        }
        viewModel.updateCameraDisplayRotation(readRotation())
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                viewModel.updateCameraDisplayRotation(readRotation())
            }
        }
        displayManager?.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
        onDispose {
            displayManager?.unregisterDisplayListener(listener)
        }
    }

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
    var leftPanelExpanded by remember { mutableStateOf(true) }
    var rightPanelExpanded by remember { mutableStateOf(true) }
    var selectedTrackId by remember { mutableStateOf<Int?>(null) }
    val latestTracks by rememberUpdatedState(trackedObjects)
    val latestFrameSize by rememberUpdatedState(analysisFrameSize)

    // Auto-clear selected target card when the tracked object leaves the scene.
    LaunchedEffect(trackedObjects, selectedTrackId) {
        val sel = selectedTrackId
        if (sel != null && trackedObjects.none { it.trackId == sel }) {
            selectedTrackId = null
        }
    }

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

    // Real device GPS speed ONLY — strictly separate from object-relative speed & never fabricated.
    val gpsSpeedText = gpsState.formattedSpeed()
    val speedSourceLabel = gpsState.status.shortLabel

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("main_camera_screen")
    ) {
        val isLandscape = maxWidth > maxHeight
        val overspeedHazard = hazards.firstOrNull { it.id.startsWith("overspeed_") }

        // Full-Screen Live CameraX Preview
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
                        val vw = size.width.toFloat()
                        val vh = size.height.toFloat()
                        val (fw, fh) = latestFrameSize
                        val hit = latestTracks.mapNotNull { track ->
                            val mapped = CoordinateMapper.mapFillCenterBox(
                                box = track.boundingBox,
                                frameWidth = fw,
                                frameHeight = fh,
                                viewWidth = vw,
                                viewHeight = vh,
                                mirrorHorizontally = false
                            )
                            if (mapped.isVisible &&
                                offset.x in mapped.left..mapped.right &&
                                offset.y in mapped.top..mapped.bottom
                            ) {
                                track to (mapped.width * mapped.height)
                            } else {
                                null
                            }
                        }.minByOrNull { it.second }?.first

                        if (hit != null) {
                            selectedTrackId = if (selectedTrackId == hit.trackId) null else hit.trackId
                        } else {
                            selectedTrackId = null
                            viewModel.tapToFocus(offset.x, offset.y)
                        }
                    }
                }
        )

        // Iron Man Mark 85 Ultimate Holographic Target & Arc-Reactor Radar Overlay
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
            showCalibrationGuides = showCalibrationDialog,
            hudOrangeHighlights = appSettings.hudOrangeHighlights,
            showScanningAnimation = appSettings.scanningAnimationEnabled,
            isModelReady = modelStatus is ModelStatus.Ready,
            selectedTrackId = selectedTrackId,
            minCertaintyForLabel = appSettings.confidenceThreshold,
            activeSpeedLimitKmh = speedLimitState.limitKmh,
            trackingOriginBottomInsetPx = bottomHudHeightPx.toFloat(),
            nightVisionEnabled = nightVisionState.enabled
        )

        // 1. TOP PANEL: Time • GPS • Compass • Camera • AI • Speed Limit • Mode Switch • Settings
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .onSizeChanged { topHudHeightPx = it.height }
                .background(
                    Brush.verticalGradient(
                        colors = listOf(ObsidianBlack.copy(alpha = 0.85f), ObsidianBlack.copy(alpha = 0.25f), Color.Transparent)
                    )
                )
                .statusBarsPadding()
                .padding(
                    horizontal = if (isLandscape) 12.dp else 8.dp,
                    vertical = if (isLandscape) 3.dp else 6.dp
                ),
            verticalArrangement = Arrangement.spacedBy(if (isLandscape) 3.dp else 5.dp)
        ) {
            Mark85TopPanel(
                activeHudMode = activeHudMode,
                gpsState = gpsState,
                compassState = compassState,
                isCameraActive = previewViewRef != null && hasCameraPermission,
                isRecording = cameraState.isRecording,
                recordingSec = cameraState.recordingDurationSec,
                modelStatus = modelStatus,
                isScanning = isScanning,
                onSelectMode = { viewModel.setHudMode(it) },
                onGpsClick = {
                    when (gpsState.status) {
                        GpsLockStatus.NO_PERMISSION -> {
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                        GpsLockStatus.PROVIDER_DISABLED -> {
                            viewModel.refreshLocationPermissionState()
                            uiScope.launch {
                                val res = snackbarHostState.showSnackbar(
                                    message = "Device GPS is OFF. Enable Location services for real GPS speed.",
                                    actionLabel = "Location",
                                    duration = SnackbarDuration.Long
                                )
                                if (res == SnackbarResult.ActionPerformed) {
                                    runCatching {
                                        context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                                    }
                                }
                            }
                        }
                        GpsLockStatus.SEARCHING,
                        GpsLockStatus.LOCKED -> {
                            viewModel.refreshLocationPermissionState()
                            showCalibrationDialog = true
                        }
                    }
                },
                onOpenSettings = onOpenSettings,
                onOpenCalibration = { showCalibrationDialog = true },
                speedLimitState = speedLimitState,
                orientationLockMode = orientationLockMode,
                batteryPercent = deviceHealth.batteryPercent,
                nightVisionEnabled = nightVisionState.enabled,
                onCycleOrientationLock = { viewModel.cycleOrientationLock() },
                isLandscape = isLandscape
            )

            // Auto low-light Night Vision suggestion pill (honest software enhancement, clickable)
            AnimatedVisibility(visible = nightVisionState.showSuggestion) {
                Surface(
                    onClick = { viewModel.toggleNightVision() },
                    color = Mark85Glass.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.2.dp, Mark85OrangeBright),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("low_light_nv_suggestion_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NightlightRound,
                            contentDescription = "Low light night vision suggestion",
                            tint = Mark85OrangeBright,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "LOW LIGHT • ENABLE NIGHT VISION (SW)",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.5.sp
                            ),
                            color = Mark85OrangeBright,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            AnimatedVisibility(visible = overspeedHazard != null) {
                overspeedHazard?.let { hazard ->
                    Surface(
                        color = AlertCrimson.copy(alpha = 0.88f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.85f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("overspeed_warning_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = "Speed limit exceeded warning",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "OVER LIMIT • ${hazard.description}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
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

        // 2 & 3. LEFT & RIGHT FLOATING TELEMETRY RAILS (width-adaptive for Portrait & Landscape)
        if (appSettings.showTelemetryPanels) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.CenterStart)
                    .padding(horizontal = if (isLandscape) 12.dp else 6.dp)
            ) {
                val leftRailMax = if (isLandscape) {
                    (maxWidth * 0.20f).coerceIn(104.dp, 148.dp)
                } else {
                    (maxWidth * 0.31f).coerceIn(104.dp, 130.dp)
                }
                val rightRailMax = if (isLandscape) {
                    (maxWidth * 0.22f).coerceIn(110.dp, 160.dp)
                } else {
                    (maxWidth * 0.33f).coerceIn(110.dp, 140.dp)
                }

                Mark85LeftPanel(
                    health = deviceHealth,
                    gpsState = gpsState,
                    measuredFps = measuredFps,
                    lastInferenceMs = lastInferenceMs,
                    showFps = appSettings.showFpsDisplay,
                    expanded = leftPanelExpanded,
                    onToggleExpand = { leftPanelExpanded = !leftPanelExpanded },
                    maxWidthDp = leftRailMax,
                    modifier = Modifier.align(Alignment.CenterStart)
                )

                Mark85RightPanel(
                    tracks = trackedObjects,
                    telemetries = telemetries,
                    selectedTrackId = selectedTrackId,
                    isCalibrated = calibration.isCalibrated,
                    expanded = rightPanelExpanded,
                    onCycleTarget = {
                        if (trackedObjects.isNotEmpty()) {
                            val idx = trackedObjects.indexOfFirst { it.trackId == selectedTrackId }
                            val nextIdx = (idx + 1) % trackedObjects.size
                            selectedTrackId = trackedObjects[nextIdx].trackId
                        } else {
                            selectedTrackId = null
                        }
                    },
                    onToggleExpand = { rightPanelExpanded = !rightPanelExpanded },
                    maxWidthDp = rightRailMax,
                    modifier = Modifier.align(Alignment.CenterEnd)
                )
            }
        }

        // 4. BOTTOM PANEL: Mode Summary Card + Optics + JARVIS Voice Dock + Controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .onSizeChanged { bottomHudHeightPx = it.height }
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, ObsidianBlack.copy(alpha = 0.82f), ObsidianBlack.copy(alpha = 0.94f))
                    )
                )
                .navigationBarsPadding()
                .padding(
                    horizontal = if (isLandscape) 12.dp else 8.dp,
                    vertical = if (isLandscape) 3.dp else 6.dp
                ),
            verticalArrangement = Arrangement.spacedBy(if (isLandscape) 3.dp else 5.dp)
        ) {
            // Selected object detail card (shown ONLY when user taps/selects a tracked object)
            val selectedTrack = selectedTrackId?.let { id -> trackedObjects.firstOrNull { it.trackId == id } }
            AnimatedVisibility(visible = selectedTrack != null) {
                selectedTrack?.let { track ->
                    val displayNumbers = TrackingLineHelper.assignDisplayNumbers(trackedObjects.map { it.trackId })
                    val num = displayNumbers[track.trackId] ?: track.trackId
                    val tel = telemetries.firstOrNull { it.trackId == track.trackId }
                    SelectedTargetCard(
                        track = track,
                        displayNumber = num,
                        telemetry = tel,
                        isCalibrated = calibration.isCalibrated,
                        onDismiss = { selectedTrackId = null }
                    )
                }
            }

            // Mode-adaptive compact summary strip
            when (activeHudMode) {
                HudMode.DASHBOARD -> {
                    Surface(
                        color = Mark85Glass,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Mark85BorderCyan.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth().testTag("hud_summary_dashboard")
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
                                    text = "LIVE DASHBOARD • GPS SPD: $gpsSpeedText",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp
                                    ),
                                    color = Mark85Cyan,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "People: ${sceneAnalysis.peopleCount} • Vehicles: ${sceneAnalysis.vehicleCount}",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp
                                    ),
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
                                Text("DETAILS", color = Mark85Cyan, fontSize = 10.sp, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
                HudMode.DASHCAM -> {
                    Surface(
                        color = Mark85Glass,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            1.dp,
                            if (hazards.isNotEmpty()) AlertCrimson.copy(alpha = 0.75f) else Mark85BorderCyan.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("hud_summary_dashcam")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val topHazard = hazards.firstOrNull()
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (topHazard != null) {
                                    Icon(
                                        Icons.Filled.Warning,
                                        contentDescription = "Hazard alert",
                                        tint = if (topHazard.severity == HazardSeverity.CRITICAL) AlertCrimson else HazardAmber,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = topHazard?.description ?: run {
                                        val vehCount = trackedObjects.count { it.category.isVehicle }
                                        if (vehCount == 0) "Scanning 50m road view" else "Tracking $vehCount vehicle${if (vehCount == 1) "" else "s"}"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp
                                    ),
                                    color = if (topHazard != null) Mark85OrangeBright else TextPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(
                                onClick = { viewModel.toggleLongRangeRoi() },
                                contentPadding = PaddingValues(horizontal = 6.dp),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("toggle_long_range_button")
                            ) {
                                Icon(
                                    Icons.Filled.CenterFocusStrong,
                                    contentDescription = "Toggle long-range ROI",
                                    tint = if (appSettings.longRangeRoiEnabled) NeonMint else TextSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    text = if (appSettings.longRangeRoiEnabled) "ROI ON" else "ROI",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 9.5.sp),
                                    color = if (appSettings.longRangeRoiEnabled) NeonMint else Mark85Cyan,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            TextButton(
                                onClick = onOpenDashcam,
                                contentPadding = PaddingValues(horizontal = 6.dp),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("open_full_dashcam_button")
                            ) {
                                Text("LOG", color = Mark85Cyan, fontSize = 10.sp, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
                HudMode.OCR_SCAN -> {
                    Surface(
                        color = Mark85Glass,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Mark85BorderCyan.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth().testTag("hud_summary_ocr")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (ocrBusy) "LIVE OCR SCANNING..." else "LIVE OCR SCAN",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp
                                    ),
                                    color = Mark85Cyan,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = ocrResult?.fullText?.replace('\n', ' ')?.ifBlank { "No text detected yet" }
                                        ?: "Point at road sign or text",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp),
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
                                Icon(Icons.Filled.DocumentScanner, contentDescription = "Open full OCR scanner", tint = Mark85Cyan)
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = showOpticsControls) {
                Surface(
                    color = DeepNavy.copy(alpha = 0.90f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Mark85BorderCyan.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Text(
                            text = "Zoom ${"%.1f".format(cameraState.zoomRatio)}x",
                            style = MaterialTheme.typography.labelMedium,
                            color = Mark85Cyan
                        )
                        Slider(
                            value = cameraState.zoomRatio,
                            onValueChange = { viewModel.setZoom(it) },
                            valueRange = cameraState.minZoomRatio..cameraState.maxZoomRatio.coerceAtLeast(1.1f),
                            colors = SliderDefaults.colors(thumbColor = Mark85Cyan, activeTrackColor = Mark85Cyan)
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
                                colors = SliderDefaults.colors(thumbColor = Mark85Cyan, activeTrackColor = Mark85Cyan)
                            )
                        }
                    }
                }
            }

            Mark85BottomPanel(
                voiceState = voiceState,
                ttsEnabled = voiceSettings.ttsEnabled,
                hasMicPermission = hasMicPermission,
                isRecording = cameraState.isRecording,
                liveSpeedText = gpsSpeedText,
                speedSourceLabel = speedSourceLabel,
                showOptics = showOpticsControls,
                nightVisionState = nightVisionState,
                torchEnabled = cameraState.torchEnabled,
                hasFlashUnit = cameraState.hasFlashUnit,
                onToggleNightVision = { viewModel.toggleNightVision() },
                onToggleTorch = { viewModel.toggleTorch() },
                onToggleHindiVoice = { viewModel.toggleHindiVoice() },
                onMicClick = {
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
                onCapture = { viewModel.captureFrameWithMetadata() },
                onRecordToggle = {
                    if (!hasMicPermission && !cameraState.isRecording) {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                    viewModel.toggleVideoRecording()
                },
                onSwitchCamera = { previewViewRef?.let { viewModel.switchCamera(lifecycleOwner, it) } },
                onOpenGallery = onOpenGallery,
                onOpenMemory = onOpenMemory,
                onToggleOptics = { showOpticsControls = !showOpticsControls }
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (isLandscape) 140.dp else 220.dp)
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
