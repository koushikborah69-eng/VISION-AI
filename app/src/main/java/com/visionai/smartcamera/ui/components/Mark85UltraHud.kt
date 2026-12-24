package com.visionai.smartcamera.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NightlightRound
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.ScreenLockLandscape
import androidx.compose.material.icons.filled.ScreenLockPortrait
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.visionai.smartcamera.camera.CameraHardwareState
import com.visionai.smartcamera.data.voice.VoiceAssistantState
import com.visionai.smartcamera.domain.logic.HorizonState
import com.visionai.smartcamera.domain.logic.NightVisionState
import com.visionai.smartcamera.domain.logic.OrientationLockMode
import com.visionai.smartcamera.domain.model.HudMode
import com.visionai.smartcamera.sensors.CompassState
import com.visionai.smartcamera.sensors.DeviceHealthState
import com.visionai.smartcamera.sensors.GpsLockStatus
import com.visionai.smartcamera.sensors.GpsTelemetryState
import com.visionai.smartcamera.ui.theme.AlertCrimson
import com.visionai.smartcamera.ui.theme.DeepNavy
import com.visionai.smartcamera.ui.theme.JetBrainsMonoFontFamily
import com.visionai.smartcamera.ui.theme.Mark85Blue
import com.visionai.smartcamera.ui.theme.Mark85BorderCyan
import com.visionai.smartcamera.ui.theme.Mark85Cyan
import com.visionai.smartcamera.ui.theme.Mark85Glass
import com.visionai.smartcamera.ui.theme.Mark85Orange
import com.visionai.smartcamera.ui.theme.Mark85OrangeBright
import com.visionai.smartcamera.ui.theme.NeonMint
import com.visionai.smartcamera.ui.theme.ObsidianBlack
import com.visionai.smartcamera.ui.theme.SpaceGroteskFontFamily
import com.visionai.smartcamera.ui.theme.TextPrimary
import com.visionai.smartcamera.ui.theme.TextSecondary
import java.util.Locale

private fun ultraMono(sizeSp: Float, weight: FontWeight = FontWeight.Bold) = TextStyle(
    fontFamily = JetBrainsMonoFontFamily,
    fontWeight = weight,
    fontSize = sizeSp.sp,
    letterSpacing = 0.45.sp
)

/**
 * Clean single-row Mark 85 Ultra TOP BAR:
 * VISION AI branding • GPS status • Battery status • 0–50M scan range • AUTO rotation status.
 */
@Composable
fun Mark85UltraTopBar(
    gpsState: GpsTelemetryState,
    batteryPercent: Int,
    isCharging: Boolean,
    nightVisionEnabled: Boolean,
    orientationLockMode: OrientationLockMode,
    isRecording: Boolean,
    recordingSec: Long,
    onGpsClick: () -> Unit,
    onCycleOrientationLock: () -> Unit,
    modifier: Modifier = Modifier
) {
    val gpsAccent = when (gpsState.status) {
        GpsLockStatus.LOCKED -> NeonMint
        GpsLockStatus.SEARCHING -> Mark85OrangeBright
        GpsLockStatus.PROVIDER_DISABLED,
        GpsLockStatus.NO_PERMISSION -> TextSecondary
    }
    val gpsText = when (gpsState.status) {
        GpsLockStatus.LOCKED -> "GPS"
        GpsLockStatus.SEARCHING -> "SEARCH"
        GpsLockStatus.PROVIDER_DISABLED -> "GPS OFF"
        GpsLockStatus.NO_PERMISSION -> "NO GPS"
    }
    val batAccent = when {
        batteryPercent <= 15 && !isCharging -> AlertCrimson
        isCharging -> Mark85Cyan
        else -> NeonMint
    }
    val rotAccent = if (orientationLockMode == OrientationLockMode.AUTO) Mark85Cyan else Mark85OrangeBright

    Surface(
        color = Mark85Glass.copy(alpha = 0.78f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, Mark85BorderCyan.copy(alpha = 0.42f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("mark85_ultra_top_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // VISION AI branding
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(if (isRecording) AlertCrimson else Mark85Cyan, CircleShape)
                )
                Text(
                    text = if (isRecording) "REC ${recordingSec}s" else "VISION AI",
                    style = TextStyle(
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        letterSpacing = 0.9.sp
                    ),
                    color = if (isRecording) AlertCrimson else TextPrimary,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            // Horizontally scrollable compact status pills for narrow portrait phones
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                // GPS status (48.dp touch target)
                Surface(
                    onClick = onGpsClick,
                    color = Color.Transparent,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("top_gps_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = if (gpsState.status == GpsLockStatus.LOCKED) Icons.Filled.GpsFixed else Icons.Filled.GpsOff,
                            contentDescription = "GPS status",
                            tint = gpsAccent,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = gpsText,
                            style = ultraMono(9f),
                            color = gpsAccent,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                // Battery status
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .testTag("top_battery_chip")
                ) {
                    Icon(
                        imageVector = if (isCharging) Icons.Filled.BatteryChargingFull else Icons.Filled.BatteryStd,
                        contentDescription = "Battery level",
                        tint = batAccent,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "$batteryPercent%",
                        style = ultraMono(9f),
                        color = TextPrimary,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                // Scan range 0–50M
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (nightVisionEnabled) NeonMint.copy(alpha = 0.16f) else Mark85Cyan.copy(alpha = 0.12f)
                        )
                        .border(
                            0.8.dp,
                            if (nightVisionEnabled) NeonMint.copy(alpha = 0.65f) else Mark85Cyan.copy(alpha = 0.45f),
                            RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                        .testTag("top_range_chip")
                ) {
                    Text(
                        text = if (nightVisionEnabled) "0-50M NV" else "0-50M",
                        style = ultraMono(8.5f),
                        color = if (nightVisionEnabled) NeonMint else Mark85Cyan,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                // AUTO / PORT / LAND rotation lock (48.dp touch target)
                Surface(
                    onClick = onCycleOrientationLock,
                    color = Color.Transparent,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("orientation_lock_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = when (orientationLockMode) {
                                OrientationLockMode.AUTO -> Icons.Filled.ScreenRotation
                                OrientationLockMode.PORTRAIT -> Icons.Filled.ScreenLockPortrait
                                OrientationLockMode.LANDSCAPE -> Icons.Filled.ScreenLockLandscape
                            },
                            contentDescription = "Cycle rotation lock",
                            tint = rotAccent,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = orientationLockMode.shortLabel,
                            style = ultraMono(8.8f),
                            color = rotAccent,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

/**
 * Clean Mark 85 Ultra BOTTOM BAR — strictly 5 compact, accessible controls:
 * 1. Night Vision  2. Memory  3. JARVIS Voice (central glowing highlight)  4. Capture  5. Settings
 */
@Composable
fun Mark85UltraBottomBar(
    nightVisionState: NightVisionState,
    voiceState: VoiceAssistantState,
    hasMicPermission: Boolean,
    onToggleNightVision: () -> Unit,
    onOpenMemory: () -> Unit,
    onJarvisClick: () -> Unit,
    onCapture: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pulseTransition = rememberInfiniteTransition(label = "jarvis_orb")
    val orbScale by pulseTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orb_scale"
    )

    val nvTint = when {
        nightVisionState.enabled -> NeonMint
        nightVisionState.isLowLightDetected -> Mark85OrangeBright
        else -> TextSecondary
    }

    Surface(
        color = Mark85Glass.copy(alpha = 0.84f),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, Mark85BorderCyan.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("mark85_ultra_bottom_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            UltraNavButton(
                icon = Icons.Filled.NightlightRound,
                label = if (nightVisionState.enabled) "NV ON" else "NIGHT",
                tint = nvTint,
                active = nightVisionState.enabled,
                onClick = onToggleNightVision,
                testTag = "night_vision_toggle_button",
                modifier = Modifier.weight(1f)
            )

            UltraNavButton(
                icon = Icons.Filled.History,
                label = "MEMORY",
                tint = TextPrimary,
                active = false,
                onClick = onOpenMemory,
                testTag = "memory_button",
                modifier = Modifier.weight(1f)
            )

            // 3. Central highlighted JARVIS Voice Assistant control
            val isListening = voiceState.isListening
            val orbAccent = when {
                isListening -> AlertCrimson
                !hasMicPermission -> Mark85OrangeBright
                else -> Mark85Cyan
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1.18f)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onJarvisClick)
                    .padding(vertical = 2.dp)
                    .testTag("voice_mic_button")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(54.dp)
                        .scale(if (isListening) orbScale else 1f)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    orbAccent.copy(alpha = if (isListening) 0.45f else 0.28f),
                                    Mark85Blue.copy(alpha = 0.14f),
                                    Color.Transparent
                                )
                            ),
                            CircleShape
                        )
                        .border(2.dp, orbAccent, CircleShape)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .background(ObsidianBlack.copy(alpha = 0.85f), CircleShape)
                            .border(1.dp, if (isListening) AlertCrimson else Mark85Blue.copy(alpha = 0.75f), CircleShape)
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Filled.GraphicEq else Icons.Filled.Mic,
                            contentDescription = if (isListening) "Stop JARVIS voice" else "Start JARVIS voice",
                            tint = orbAccent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Text(
                    text = if (isListening) "LISTENING" else "JARVIS",
                    style = ultraMono(8.2f),
                    color = orbAccent,
                    maxLines = 1,
                    softWrap = false
                )
            }

            UltraNavButton(
                icon = Icons.Filled.CameraAlt,
                label = "CAPTURE",
                tint = TextPrimary,
                active = false,
                onClick = onCapture,
                testTag = "capture_photo_button",
                modifier = Modifier.weight(1f)
            )

            UltraNavButton(
                icon = Icons.Filled.Settings,
                label = "SETTINGS",
                tint = TextPrimary,
                active = false,
                onClick = onOpenSettings,
                testTag = "settings_button",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun UltraNavButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) tint.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = ultraMono(8f),
            color = tint,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Clean modal Quick Command Sheet giving full access to ALL preserved advanced features
 * (Dashboard, Dashcam, OCR Scan, Hindi Voice toggle, Torch, Video Recording, Switch Camera,
 * Gallery, Optics Zoom/EV, Calibration, Models, Live System Diagnostics) without crowding the camera.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Mark85UltraQuickSheet(
    activeHudMode: HudMode,
    ttsEnabled: Boolean,
    longRangeRoiEnabled: Boolean,
    cameraState: CameraHardwareState,
    gpsState: GpsTelemetryState,
    compassState: CompassState,
    health: DeviceHealthState,
    horizonState: HorizonState,
    measuredFps: Float,
    lastInferenceMs: Long,
    isCalibrated: Boolean,
    ocrSummaryText: String,
    onDismiss: () -> Unit,
    onSelectMode: (HudMode) -> Unit,
    onOpenDashboard: () -> Unit,
    onOpenDashcam: () -> Unit,
    onOpenOcr: () -> Unit,
    onSpeakOcr: () -> Unit,
    onToggleLongRangeRoi: () -> Unit,
    onToggleHindiVoice: () -> Unit,
    onToggleTorch: () -> Unit,
    onToggleRecord: () -> Unit,
    onSwitchCamera: () -> Unit,
    onOpenGallery: () -> Unit,
    onOpenCalibration: () -> Unit,
    onOpenModels: () -> Unit,
    onZoomChange: (Float) -> Unit,
    onExposureChange: (Int) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DeepNavy,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "MARK 85 COMMAND TOOLS",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = SpaceGroteskFontFamily,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                ),
                color = Mark85Cyan
            )

            // Mode switcher (Dashboard / Dashcam / OCR Scan)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ModePill("DASHBOARD", Icons.Filled.Dashboard, activeHudMode == HudMode.DASHBOARD, Modifier.weight(1f), "hud_mode_dashboard") {
                    onSelectMode(HudMode.DASHBOARD)
                }
                ModePill("DASHCAM", Icons.Filled.DirectionsCar, activeHudMode == HudMode.DASHCAM, Modifier.weight(1f), "hud_mode_dashcam") {
                    onSelectMode(HudMode.DASHCAM)
                }
                ModePill("OCR SCAN", Icons.Filled.DocumentScanner, activeHudMode == HudMode.OCR_SCAN, Modifier.weight(1f), "hud_mode_ocr_scan") {
                    onSelectMode(HudMode.OCR_SCAN)
                }
            }

            // Quick hardware & AI toggles grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SheetActionTile(
                    icon = if (ttsEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    label = if (ttsEnabled) "HINDI ON" else "HINDI OFF",
                    accent = if (ttsEnabled) NeonMint else TextSecondary,
                    onClick = onToggleHindiVoice,
                    testTag = "hindi_voice_toggle_button",
                    modifier = Modifier.weight(1f)
                )
                SheetActionTile(
                    icon = if (cameraState.torchEnabled) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff,
                    label = if (cameraState.torchEnabled) "TORCH ON" else "TORCH",
                    accent = if (cameraState.torchEnabled) Mark85OrangeBright else if (cameraState.hasFlashUnit) TextPrimary else TextSecondary.copy(alpha = 0.45f),
                    onClick = onToggleTorch,
                    testTag = "torch_toggle_button",
                    modifier = Modifier.weight(1f)
                )
                SheetActionTile(
                    icon = if (cameraState.isRecording) Icons.Filled.Stop else Icons.Filled.Videocam,
                    label = if (cameraState.isRecording) "STOP REC" else "RECORD",
                    accent = if (cameraState.isRecording) AlertCrimson else TextPrimary,
                    onClick = onToggleRecord,
                    testTag = "record_video_button",
                    modifier = Modifier.weight(1f)
                )
                SheetActionTile(
                    icon = Icons.Filled.Cameraswitch,
                    label = "FLIP CAM",
                    accent = Mark85Cyan,
                    onClick = onSwitchCamera,
                    testTag = "switch_camera_button",
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SheetActionTile(
                    icon = Icons.Filled.CenterFocusStrong,
                    label = if (longRangeRoiEnabled) "50M ROI ON" else "50M ROI",
                    accent = if (longRangeRoiEnabled) NeonMint else TextSecondary,
                    onClick = onToggleLongRangeRoi,
                    testTag = "toggle_long_range_button",
                    modifier = Modifier.weight(1f)
                )
                SheetActionTile(
                    icon = Icons.Filled.Tune,
                    label = if (isCalibrated) "CAL OK" else "CALIBRATE",
                    accent = if (isCalibrated) NeonMint else Mark85OrangeBright,
                    onClick = { onDismiss(); onOpenCalibration() },
                    testTag = "panel_calibrate_button",
                    modifier = Modifier.weight(1f)
                )
                SheetActionTile(
                    icon = Icons.Filled.PhotoLibrary,
                    label = "GALLERY",
                    accent = TextPrimary,
                    onClick = { onDismiss(); onOpenGallery() },
                    testTag = "gallery_button",
                    modifier = Modifier.weight(1f)
                )
                SheetActionTile(
                    icon = Icons.Filled.Memory,
                    label = "MODELS",
                    accent = Mark85Cyan,
                    onClick = { onDismiss(); onOpenModels() },
                    testTag = "sheet_models_button",
                    modifier = Modifier.weight(1f)
                )
            }

            // Direct feature screens
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SheetLinkButton("DASHBOARD VIEW", Modifier.weight(1f)) { onDismiss(); onOpenDashboard() }
                SheetLinkButton("DASHCAM LOG", Modifier.weight(1f)) { onDismiss(); onOpenDashcam() }
                SheetLinkButton("OCR FULL", Modifier.weight(1f)) { onDismiss(); onOpenOcr() }
            }

            if (activeHudMode == HudMode.OCR_SCAN) {
                Surface(
                    color = ObsidianBlack.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Mark85BorderCyan.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = ocrSummaryText,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            onClick = onSpeakOcr,
                            color = NeonMint.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, NeonMint),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                Icon(Icons.Filled.RecordVoiceOver, contentDescription = "Speak OCR in Hindi", tint = NeonMint, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Optics Zoom & EV sliders
            Surface(
                color = ObsidianBlack.copy(alpha = 0.45f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Mark85BorderCyan.copy(alpha = 0.3f))
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(
                        text = "ZOOM ${String.format(Locale.US, "%.1f", cameraState.zoomRatio)}x",
                        style = ultraMono(9.5f),
                        color = Mark85Cyan
                    )
                    Slider(
                        value = cameraState.zoomRatio,
                        onValueChange = onZoomChange,
                        valueRange = cameraState.minZoomRatio..cameraState.maxZoomRatio.coerceAtLeast(1.1f),
                        colors = SliderDefaults.colors(thumbColor = Mark85Cyan, activeTrackColor = Mark85Cyan)
                    )
                    if (cameraState.exposureRange.last > cameraState.exposureRange.first) {
                        Text(
                            text = "EXPOSURE EV ${cameraState.exposureIndex}",
                            style = ultraMono(9.5f),
                            color = TextSecondary
                        )
                        Slider(
                            value = cameraState.exposureIndex.toFloat(),
                            onValueChange = { onExposureChange(it.toInt()) },
                            valueRange = cameraState.exposureRange.first.toFloat()..cameraState.exposureRange.last.toFloat(),
                            colors = SliderDefaults.colors(thumbColor = Mark85Cyan, activeTrackColor = Mark85Cyan)
                        )
                    }
                }
            }

            // Compact live diagnostics summary (separate from vehicle speed!)
            Surface(
                color = ObsidianBlack.copy(alpha = 0.45f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Mark85BorderCyan.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("DEVICE DIAGNOSTICS", style = ultraMono(9f), color = Mark85Cyan)
                    DiagRow("OWN GPS SPEED", "${gpsState.formattedSpeed()} (${gpsState.status.shortLabel})")
                    DiagRow("COMPASS", compassState.formattedShort())
                    DiagRow("AI FPS / INF", "${if (measuredFps > 0f) String.format(Locale.US, "%.1f", measuredFps) else "--"} FPS • ${if (lastInferenceMs > 0L) "${lastInferenceMs}ms" else "--"}")
                    DiagRow("CPU / RAM", "${health.appCpuPercent?.let { "$it%" } ?: "--"} (${health.cpuCores}c) • ${health.ramPercent}%")
                    DiagRow("HORIZON", if (horizonState.isLocked) "LOCKED (${String.format(Locale.US, "%.1f", horizonState.rollDeg)}°)" else "ACTIVE (${String.format(Locale.US, "%.1f", horizonState.rollDeg)}°)")
                }
            }
        }
    }
}

@Composable
private fun ModePill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (selected) Mark85Cyan else ObsidianBlack.copy(alpha = 0.55f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (selected) Mark85Cyan else Mark85BorderCyan.copy(alpha = 0.4f)),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = label, tint = if (selected) ObsidianBlack else TextPrimary, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, style = ultraMono(8.5f), color = if (selected) ObsidianBlack else TextPrimary, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun SheetActionTile(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = ObsidianBlack.copy(alpha = 0.5f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
        modifier = modifier
            .heightIn(min = 60.dp)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(19.dp))
            Spacer(Modifier.height(4.dp))
            Text(label, style = ultraMono(7.6f), color = accent, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SheetLinkButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = Mark85Blue.copy(alpha = 0.14f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Mark85BorderCyan.copy(alpha = 0.4f)),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
            Text(label, style = ultraMono(8f), color = Mark85Cyan, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun DiagRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = ultraMono(8.2f), color = TextSecondary)
        Text(value, style = ultraMono(8.2f), color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
