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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.NightlightRound
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.visionai.smartcamera.domain.logic.CoordinateMapper
import com.visionai.smartcamera.domain.logic.OrientationLockMode
import com.visionai.smartcamera.domain.logic.TrackingLineHelper
import com.visionai.smartcamera.domain.model.HazardSeverity
import com.visionai.smartcamera.domain.model.HudMode
import com.visionai.smartcamera.domain.model.ModelStatus
import com.visionai.smartcamera.sensors.GpsLockStatus
import com.visionai.smartcamera.ui.components.CameraPermissionRationaleCard
import com.visionai.smartcamera.ui.components.HolographicScannerOverlay
import com.visionai.smartcamera.ui.components.Mark85UltraBottomBar
import com.visionai.smartcamera.ui.components.Mark85UltraQuickSheet
import com.visionai.smartcamera.ui.components.Mark85UltraTopBar
import com.visionai.smartcamera.ui.components.MissingModelBanner
import com.visionai.smartcamera.ui.components.RoadSpeedLimitBadge
import com.visionai.smartcamera.ui.components.SelectedTargetCard
import com.visionai.smartcamera.ui.components.SpeedCalibrationDialog
import com.visionai.smartcamera.ui.theme.AlertCrimson
import com.visionai.smartcamera.ui.theme.HazardAmber
import com.visionai.smartcamera.ui.theme.JetBrainsMonoFontFamily
import com.visionai.smartcamera.ui.theme.Mark85BorderCyan
import com.visionai.smartcamera.ui.theme.Mark85Cyan
import com.visionai.smartcamera.ui.theme.Mark85Glass
import com.visionai.smartcamera.ui.theme.Mark85OrangeBright
import com.visionai.smartcamera.ui.theme.ObsidianBlack
import com.visionai.smartcamera.ui.theme.TextPrimary
import com.visionai.smartcamera.ui.viewmodel.NavigationCommand
import com.visionai.smartcamera.ui.viewmodel.VisionViewModel
import kotlinx.coroutines.launch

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
    ) { granted -> hasCameraPermission = granted }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasMicPermission = granted }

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
                    message = "Location permission required for real GPS speed.",
                    actionLabel = "Settings",
                    duration = SnackbarDuration.Long
                )
                if (res == SnackbarResult.ActionPerformed) {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null)
                        )
                    )
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasCameraPermission = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                hasMicPermission = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.RECORD_AUDIO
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

    // Keep CameraX target rotation and compass heading synced across Portrait <-> Landscape.
    DisposableEffect(context) {
        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val readRotation: () -> Int = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                runCatching { context.display?.rotation }.getOrNull() ?: AndroidSurface.ROTATION_0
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
        onDispose { displayManager?.unregisterDisplayListener(listener) }
    }

    LaunchedEffect(statusToast) {
        statusToast?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearToast()
        }
    }

    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var showQuickSheet by remember { mutableStateOf(false) }
    var showCalibrationDialog by remember { mutableStateOf(false) }
    var topHudHeightPx by remember { mutableIntStateOf(0) }
    var bottomHudHeightPx by remember { mutableIntStateOf(0) }
    var selectedTrackId by remember { mutableStateOf<Int?>(null) }
    val latestTracks by rememberUpdatedState(trackedObjects)
    val latestFrameSize by rememberUpdatedState(analysisFrameSize)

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
                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null)
                    )
                )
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
        onDispose { viewModel.unbindCamera() }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .testTag("main_camera_screen")
    ) {
        val isLandscape = maxWidth > maxHeight
        val primaryHazard = hazards.firstOrNull { it.severity == HazardSeverity.CRITICAL } ?: hazards.firstOrNull()

        // 1. Full-Screen Live CameraX Preview (tap object to inspect, tap empty space to focus)
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }.also { pv -> previewViewRef = pv }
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
                            } else null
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

        // 2. Clean Mark 85 Ultra Overlay: crossing-free individual tracking lines, boxes,
        //    minimal #ID labels, and large moving-vehicle KM/H speed readouts.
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

        // 3. TOP BAR: single sleek bar (VISION AI • GPS • Battery • 0–50M • AUTO)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .onSizeChanged { topHudHeightPx = it.height }
                .background(
                    Brush.verticalGradient(
                        colors = listOf(ObsidianBlack.copy(alpha = 0.72f), Color.Transparent)
                    )
                )
                .statusBarsPadding()
                .padding(
                    horizontal = if (isLandscape) 16.dp else 10.dp,
                    vertical = if (isLandscape) 4.dp else 8.dp
                ),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Mark85UltraTopBar(
                gpsState = gpsState,
                batteryPercent = deviceHealth.batteryPercent,
                isCharging = deviceHealth.isCharging,
                nightVisionEnabled = nightVisionState.enabled,
                orientationLockMode = orientationLockMode,
                isRecording = cameraState.isRecording,
                recordingSec = cameraState.recordingDurationSec,
                onGpsClick = {
                    when (gpsState.status) {
                        GpsLockStatus.NO_PERMISSION -> locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                        GpsLockStatus.PROVIDER_DISABLED -> {
                            viewModel.refreshLocationPermissionState()
                            uiScope.launch {
                                val res = snackbarHostState.showSnackbar(
                                    message = "Device GPS is OFF. Enable Location for real GPS speed.",
                                    actionLabel = "Location",
                                    duration = SnackbarDuration.Long
                                )
                                if (res == SnackbarResult.ActionPerformed) {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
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
                onCycleOrientationLock = { viewModel.cycleOrientationLock() }
            )

            // Secondary subtle row shown strictly when a real sign, low-light hint, or hazard exists
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedVisibility(visible = nightVisionState.showSuggestion) {
                    Surface(
                        onClick = { viewModel.toggleNightVision() },
                        color = Mark85Glass.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Mark85OrangeBright),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("low_light_nv_suggestion_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Filled.NightlightRound, contentDescription = null, tint = Mark85OrangeBright, modifier = Modifier.size(15.dp))
                            Text(
                                text = "LOW LIGHT • NV",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp
                                ),
                                color = Mark85OrangeBright,
                                maxLines = 1
                            )
                        }
                    }
                }

                if (speedLimitState.isKnown) {
                    RoadSpeedLimitBadge(speedLimitState = speedLimitState)
                }
            }

            AnimatedVisibility(visible = primaryHazard != null) {
                primaryHazard?.let { hazard ->
                    val isCrit = hazard.severity == HazardSeverity.CRITICAL
                    val accent = if (isCrit) AlertCrimson else HazardAmber
                    Surface(
                        color = accent.copy(alpha = 0.86f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.72f)),
                        modifier = Modifier
                            .widthIn(max = 520.dp)
                            .fillMaxWidth()
                            .testTag("overspeed_warning_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Filled.Warning, contentDescription = "Hazard warning", tint = Color.White, modifier = Modifier.size(16.dp))
                            Text(
                                text = "${hazard.title.uppercase()} • ${hazard.description}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.5.sp
                                ),
                                color = Color.White,
                                maxLines = 1,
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

        // 4. BOTTOM DOCK: optional selected-object card, sleek TOOLS handle, & exact 5-button bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .onSizeChanged { bottomHudHeightPx = it.height }
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, ObsidianBlack.copy(alpha = 0.72f))
                    )
                )
                .navigationBarsPadding()
                .padding(
                    horizontal = if (isLandscape) 20.dp else 10.dp,
                    vertical = if (isLandscape) 4.dp else 8.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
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
                        onDismiss = { selectedTrackId = null },
                        modifier = Modifier.widthIn(max = 560.dp)
                    )
                }
            }

            // Minimal translucent TOOLS handle opening all preserved modes/optics/diagnostics
            Surface(
                onClick = { showQuickSheet = true },
                color = Mark85Glass.copy(alpha = 0.72f),
                shape = RoundedCornerShape(50),
                border = BorderStroke(0.9.dp, Mark85BorderCyan.copy(alpha = 0.42f)),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("open_tools_sheet_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowUp,
                        contentDescription = "Open Mark 85 tools",
                        tint = Mark85Cyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (voiceState.isListening) "LISTENING" else activeHudMode.displayLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.8.sp,
                            letterSpacing = 0.6.sp
                        ),
                        color = if (voiceState.isListening) AlertCrimson else Mark85Cyan,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Mark85UltraBottomBar(
                nightVisionState = nightVisionState,
                voiceState = voiceState,
                hasMicPermission = hasMicPermission,
                onToggleNightVision = { viewModel.toggleNightVision() },
                onOpenMemory = onOpenMemory,
                onJarvisClick = {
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
                onOpenSettings = onOpenSettings,
                modifier = Modifier.widthIn(max = 580.dp)
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (isLandscape) 128.dp else 148.dp)
        )
    }

    if (showQuickSheet) {
        Mark85UltraQuickSheet(
            activeHudMode = activeHudMode,
            ttsEnabled = voiceSettings.ttsEnabled,
            longRangeRoiEnabled = appSettings.longRangeRoiEnabled,
            cameraState = cameraState,
            gpsState = gpsState,
            compassState = compassState,
            health = deviceHealth,
            horizonState = horizonState,
            measuredFps = measuredFps,
            lastInferenceMs = lastInferenceMs,
            isCalibrated = calibration.isCalibrated,
            ocrSummaryText = ocrResult?.fullText?.replace('\n', ' ')?.ifBlank { "No text detected yet" }
                ?: "Point camera at sign or text",
            onDismiss = { showQuickSheet = false },
            onSelectMode = { viewModel.setHudMode(it) },
            onOpenDashboard = onOpenDashboard,
            onOpenDashcam = onOpenDashcam,
            onOpenOcr = onOpenOcr,
            onSpeakOcr = { viewModel.speakOcrResult() },
            onToggleLongRangeRoi = { viewModel.toggleLongRangeRoi() },
            onToggleHindiVoice = { viewModel.toggleHindiVoice() },
            onToggleTorch = { viewModel.toggleTorch() },
            onToggleRecord = {
                if (!hasMicPermission && !cameraState.isRecording) {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
                viewModel.toggleVideoRecording()
            },
            onSwitchCamera = { previewViewRef?.let { viewModel.switchCamera(lifecycleOwner, it) } },
            onOpenGallery = onOpenGallery,
            onOpenCalibration = { showCalibrationDialog = true },
            onOpenModels = onOpenModels,
            onZoomChange = { viewModel.setZoom(it) },
            onExposureChange = { viewModel.setExposure(it) }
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
