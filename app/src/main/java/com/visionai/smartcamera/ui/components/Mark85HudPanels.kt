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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.NightlightRound
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.ScreenLockLandscape
import androidx.compose.material.icons.filled.ScreenLockPortrait
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.visionai.smartcamera.data.voice.VoiceAssistantState
import com.visionai.smartcamera.domain.logic.NightVisionState
import com.visionai.smartcamera.domain.logic.OrientationLockMode
import com.visionai.smartcamera.domain.logic.SpeedLimitState
import com.visionai.smartcamera.domain.logic.TrackingLineHelper
import com.visionai.smartcamera.domain.model.HudMode
import com.visionai.smartcamera.domain.model.ModelStatus
import com.visionai.smartcamera.domain.model.MotionDirection
import com.visionai.smartcamera.domain.model.TrackedObject
import com.visionai.smartcamera.domain.model.VehicleTelemetry
import com.visionai.smartcamera.sensors.CompassState
import com.visionai.smartcamera.sensors.DeviceHealthState
import com.visionai.smartcamera.sensors.GpsLockStatus
import com.visionai.smartcamera.sensors.GpsTelemetryState
import com.visionai.smartcamera.ui.theme.AlertCrimson
import com.visionai.smartcamera.ui.theme.HazardAmber
import com.visionai.smartcamera.ui.theme.JetBrainsMonoFontFamily
import com.visionai.smartcamera.ui.theme.Mark85Blue
import com.visionai.smartcamera.ui.theme.Mark85BorderCyan
import com.visionai.smartcamera.ui.theme.Mark85BorderOrange
import com.visionai.smartcamera.ui.theme.Mark85Cyan
import com.visionai.smartcamera.ui.theme.Mark85Glass
import com.visionai.smartcamera.ui.theme.Mark85GlassLight
import com.visionai.smartcamera.ui.theme.Mark85Orange
import com.visionai.smartcamera.ui.theme.Mark85OrangeBright
import com.visionai.smartcamera.ui.theme.NeonMint
import com.visionai.smartcamera.ui.theme.ObsidianBlack
import com.visionai.smartcamera.ui.theme.TextPrimary
import com.visionai.smartcamera.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Mark 85 TOP HUD PANEL:
 * Real Time • GPS Status • Compass Heading • Camera Status • AI Status • Mode Switch • Settings
 */
@Composable
fun Mark85TopPanel(
    activeHudMode: HudMode,
    gpsState: GpsTelemetryState,
    compassState: CompassState,
    isCameraActive: Boolean,
    isRecording: Boolean,
    recordingSec: Long,
    modelStatus: ModelStatus,
    isScanning: Boolean,
    onSelectMode: (HudMode) -> Unit,
    onGpsClick: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCalibration: () -> Unit,
    speedLimitState: SpeedLimitState = SpeedLimitState(),
    orientationLockMode: OrientationLockMode = OrientationLockMode.AUTO,
    batteryPercent: Int? = null,
    nightVisionEnabled: Boolean = false,
    onCycleOrientationLock: () -> Unit = {},
    isLandscape: Boolean = false,
    modifier: Modifier = Modifier
) {
    var clockText by remember {
        mutableStateOf(SimpleDateFormat("HH:mm:ss", Locale.US).format(Date()))
    }
    LaunchedEffect(Unit) {
        val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
        while (true) {
            clockText = fmt.format(Date())
            delay(1000L)
        }
    }

    val gpsAccent = when (gpsState.status) {
        GpsLockStatus.LOCKED -> NeonMint
        GpsLockStatus.SEARCHING -> Mark85OrangeBright
        GpsLockStatus.PROVIDER_DISABLED,
        GpsLockStatus.NO_PERMISSION -> TextSecondary
    }
    val gpsLabel = when (gpsState.status) {
        GpsLockStatus.LOCKED -> {
            val acc = gpsState.accuracyMeters?.let { " ±${it.toInt()}m" }.orEmpty()
            "${GpsLockStatus.LOCKED.statusLabel}$acc"
        }
        GpsLockStatus.SEARCHING -> "GPS: ${GpsLockStatus.SEARCHING.statusLabel}"
        GpsLockStatus.PROVIDER_DISABLED -> "GPS: ${GpsLockStatus.PROVIDER_DISABLED.statusLabel}"
        GpsLockStatus.NO_PERMISSION -> "GPS: ${GpsLockStatus.NO_PERMISSION.statusLabel}"
    }

    val aiAccent = when {
        modelStatus is ModelStatus.Error -> AlertCrimson
        modelStatus is ModelStatus.NotInstalled -> HazardAmber
        modelStatus is ModelStatus.Loading -> Mark85OrangeBright
        !isScanning -> TextSecondary
        else -> Mark85Cyan
    }
    val aiLabel = when {
        modelStatus is ModelStatus.Error -> "AI ERR"
        modelStatus is ModelStatus.NotInstalled -> "NO MODEL"
        modelStatus is ModelStatus.Loading -> "AI LOAD"
        !isScanning -> "AI PAUSE"
        else -> "AI LIVE"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("mark85_top_panel"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Row 1: Prominent SPEED LIMIT display + compact status chips + Orientation Lock + Settings
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isLandscape) 6.dp else 5.dp)
        ) {
            RoadSpeedLimitBadge(speedLimitState = speedLimitState)

            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HudStatusBadge(
                    text = if (nightVisionEnabled) "50M • NV ON" else "50M SCAN",
                    accent = if (nightVisionEnabled) NeonMint else Mark85Cyan
                )

                HudStatusBadge(text = clockText, accent = Mark85Cyan)

                Surface(
                    onClick = onGpsClick,
                    color = Mark85Glass,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, gpsAccent.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("top_gps_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (gpsState.status == GpsLockStatus.LOCKED) Icons.Filled.GpsFixed else Icons.Filled.GpsOff,
                            contentDescription = "GPS status",
                            tint = gpsAccent,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = gpsLabel,
                            style = hudMonoStyle(9.5f),
                            color = gpsAccent,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Surface(
                    color = Mark85Glass,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, Mark85Cyan.copy(alpha = 0.45f)),
                    modifier = Modifier.testTag("top_compass_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Explore,
                            contentDescription = "Compass heading",
                            tint = if (compassState.isAvailable) Mark85Cyan else TextSecondary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = compassState.formattedShort(),
                            style = hudMonoStyle(9.5f),
                            color = if (compassState.isAvailable) TextPrimary else TextSecondary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                if (batteryPercent != null) {
                    HudStatusBadge(
                        text = "BAT $batteryPercent%",
                        accent = if (batteryPercent <= 15) AlertCrimson else NeonMint
                    )
                }

                HudStatusBadge(
                    text = when {
                        isRecording -> "REC ${recordingSec}s"
                        isCameraActive -> "CAM LIVE"
                        else -> "CAM IDLE"
                    },
                    accent = if (isRecording) AlertCrimson else if (isCameraActive) NeonMint else TextSecondary
                )

                HudStatusBadge(
                    text = aiLabel,
                    accent = aiAccent,
                    onClick = onOpenCalibration,
                    testTag = "top_ai_chip"
                )
            }
        }

        // Row 2: Compact Mark 85 Mode Switch + Orientation Lock (AUTO/PORT/LAND) + Settings gear
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isLandscape) 4.dp else 6.dp)
        ) {
            Surface(
                color = Mark85GlassLight,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Mark85BorderCyan.copy(alpha = 0.55f)),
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
                            onClick = { onSelectMode(mode) },
                            color = if (selected) Mark85Cyan else Color.Transparent,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("hud_mode_${mode.name.lowercase()}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = mode.displayLabel,
                                    style = hudMonoStyle(9.5f),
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

            Surface(
                onClick = onCycleOrientationLock,
                color = Mark85Glass,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    1.dp,
                    if (orientationLockMode == OrientationLockMode.AUTO) Mark85BorderCyan.copy(alpha = 0.55f) else Mark85OrangeBright
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("orientation_lock_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = when (orientationLockMode) {
                            OrientationLockMode.AUTO -> Icons.Filled.ScreenRotation
                            OrientationLockMode.PORTRAIT -> Icons.Filled.ScreenLockPortrait
                            OrientationLockMode.LANDSCAPE -> Icons.Filled.ScreenLockLandscape
                        },
                        contentDescription = "Cycle orientation lock mode",
                        tint = if (orientationLockMode == OrientationLockMode.AUTO) Mark85Cyan else Mark85OrangeBright,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = orientationLockMode.shortLabel,
                        style = hudMonoStyle(9f),
                        color = if (orientationLockMode == OrientationLockMode.AUTO) Mark85Cyan else Mark85OrangeBright,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .background(Mark85Glass, CircleShape)
                    .border(1.dp, Mark85BorderCyan.copy(alpha = 0.6f), CircleShape)
                    .testTag("settings_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = "Open HUD settings",
                    tint = Mark85Cyan,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * Mark 85 LEFT TELEMETRY RAIL (collapsible):
 * Battery % • App CPU % & cores • RAM • Camera/AI FPS • Inference ms • System Diagnostics
 */
@Composable
fun Mark85LeftPanel(
    health: DeviceHealthState,
    gpsState: GpsTelemetryState,
    measuredFps: Float,
    lastInferenceMs: Long,
    showFps: Boolean,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    maxWidthDp: Dp = 124.dp,
    modifier: Modifier = Modifier
) {
    if (!expanded) {
        Surface(
            onClick = onToggleExpand,
            color = Mark85GlassLight,
            shape = RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp),
            border = BorderStroke(1.dp, Mark85BorderCyan.copy(alpha = 0.55f)),
            modifier = modifier
                .heightIn(min = 48.dp)
                .testTag("mark85_left_expand")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Show system telemetry panel",
                    tint = Mark85Cyan,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        return
    }

    val cpuLabel = health.appCpuPercent?.let { "$it% (${health.cpuCores}c)" } ?: "${health.cpuCores}c"
    val ramLabel = if (health.ramTotalMb > 0L) {
        "${health.ramPercent}% (${String.format(Locale.US, "%.1f", health.ramUsedMb / 1024f)}G)"
    } else {
        "--"
    }
    val diagColor = when {
        health.isThrottled -> AlertCrimson
        health.thermalLevel >= 1 -> HazardAmber
        else -> NeonMint
    }

    Surface(
        color = Mark85Glass,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Mark85BorderCyan.copy(alpha = 0.6f)),
        modifier = modifier
            .widthIn(min = 104.dp, max = maxWidthDp)
            .testTag("mark85_left_panel")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "SYS",
                    style = hudMonoStyle(9.5f),
                    color = Mark85Cyan
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Collapse system panel",
                    tint = Mark85Cyan,
                    modifier = Modifier.size(16.dp)
                )
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Mark85Cyan.copy(alpha = 0.25f))
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = if (health.isCharging) Icons.Filled.BatteryChargingFull else Icons.Filled.BatteryStd,
                    contentDescription = "Battery",
                    tint = if (health.batteryPercent <= 15 && !health.isCharging) AlertCrimson else NeonMint,
                    modifier = Modifier.size(12.dp)
                )
                Text(
                    text = "BAT ${health.batteryPercent}%",
                    style = hudMonoStyle(9.5f),
                    color = TextPrimary,
                    maxLines = 1,
                    softWrap = false
                )
            }

            TelemetryRow("APP CPU", cpuLabel, Mark85Cyan)
            Text(
                text = "APP CPU USAGE",
                style = hudMonoStyle(7.2f),
                color = TextSecondary.copy(alpha = 0.78f),
                maxLines = 1,
                softWrap = false
            )
            TelemetryRow("RAM", ramLabel, Mark85Blue)
            TelemetryRow(
                "GPS SPD",
                gpsState.formattedSpeed(),
                if (gpsState.speedKmh != null) NeonMint else TextSecondary
            )
            if (showFps) {
                TelemetryRow(
                    "FPS",
                    if (measuredFps > 0f) String.format(Locale.US, "%.1f", measuredFps) else "--",
                    NeonMint
                )
            }
            TelemetryRow("INF", if (lastInferenceMs > 0L) "${lastInferenceMs}ms" else "--", Mark85OrangeBright)
            TelemetryRow("DIAG", if (health.isThrottled) "THROTL" else health.thermalStatusName.take(6), diagColor)
        }
    }
}

/**
 * Mark 85 RIGHT TARGET INTEL RAIL (collapsible):
 * Detected Object Name (or UNKNOWN OBJECT) • Confidence % • Distance • Speed • Tracking Status • Direction
 */
@Composable
fun Mark85RightPanel(
    tracks: List<TrackedObject>,
    telemetries: List<VehicleTelemetry>,
    selectedTrackId: Int?,
    isCalibrated: Boolean,
    expanded: Boolean,
    onCycleTarget: () -> Unit,
    onToggleExpand: () -> Unit,
    maxWidthDp: Dp = 132.dp,
    modifier: Modifier = Modifier
) {
    if (!expanded) {
        Surface(
            onClick = onToggleExpand,
            color = Mark85GlassLight,
            shape = RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp),
            border = BorderStroke(1.dp, Mark85BorderOrange.copy(alpha = 0.65f)),
            modifier = modifier
                .heightIn(min = 48.dp)
                .testTag("mark85_right_expand")
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Show target info panel",
                    tint = Mark85OrangeBright,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        return
    }

    val telemetryById = remember(telemetries) { telemetries.associateBy { it.trackId } }
    val displayNumbers = remember(tracks) { TrackingLineHelper.assignDisplayNumbers(tracks.map { it.trackId }) }
    val activeTrack = remember(tracks, selectedTrackId) {
        tracks.firstOrNull { it.trackId == selectedTrackId }
            ?: tracks.minByOrNull { telemetryById[it.trackId]?.estimatedDistanceMeters ?: Float.MAX_VALUE }
            ?: tracks.maxByOrNull { it.confidence }
    }
    val activeTel = activeTrack?.let { telemetryById[it.trackId] }
    val borderColor = if (activeTrack != null) Mark85BorderOrange else Mark85BorderCyan.copy(alpha = 0.55f)

    Surface(
        color = Mark85Glass,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .widthIn(min = 108.dp, max = maxWidthDp)
            .testTag("mark85_right_panel")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Collapse target panel",
                    tint = Mark85OrangeBright,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (tracks.isEmpty()) "TARGET" else "TGT (${tracks.size})",
                    style = hudMonoStyle(9.5f),
                    color = if (tracks.isEmpty()) Mark85Cyan else Mark85OrangeBright
                )
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Mark85Orange.copy(alpha = 0.30f))
            )

            if (activeTrack == null) {
                Text(
                    text = "SCANNING",
                    style = hudMonoStyle(9.5f),
                    color = TextSecondary,
                    maxLines = 1
                )
                TelemetryRow("DIST", "-- m", TextSecondary)
                TelemetryRow("VEH SPD", "-- km/h", TextSecondary)
                TelemetryRow("TRK", "SCAN", Mark85Cyan)
            } else {
                val confPct = "${(activeTrack.confidence * 100f).toInt()}%"
                val distStr = activeTel?.estimatedDistanceMeters?.let {
                    if (it < 10f) "${String.format(Locale.US, "%.1f", it)} m" else "${it.toInt()} m"
                } ?: "-- m"
                val spdStr = if (activeTel != null && activeTel.isSpeedAvailable && activeTel.estimatedSpeedKmh != null) {
                    "${activeTel.estimatedSpeedKmh.toInt()} km/h"
                } else {
                    "-- km/h"
                }
                val trkStatus = when {
                    activeTrack.isCoasted -> "COAST"
                    activeTrack.consecutiveHits >= 3 -> "LOCKED"
                    activeTrack.consecutiveHits >= 2 -> "TRACK"
                    else -> "NEW"
                }
                val dirLabel = when (activeTel?.motionDirection ?: MotionDirection.UNKNOWN) {
                    MotionDirection.APPROACHING -> "APPR ↓"
                    MotionDirection.DEPARTING -> "DEPT ↑"
                    MotionDirection.MOVING_LEFT -> "← LEFT"
                    MotionDirection.MOVING_RIGHT -> "RIGHT →"
                    MotionDirection.STATIONARY -> "STATIC"
                    MotionDirection.UNKNOWN -> "--"
                }
                val num = displayNumbers[activeTrack.trackId] ?: activeTrack.trackId
                val shortLabel = TrackingLineHelper.formatNumberedLabel(num, activeTrack.label, activeTrack.category)

                Text(
                    text = shortLabel,
                    style = hudMonoStyle(9.5f),
                    color = Mark85OrangeBright,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable(onClick = onCycleTarget)
                )
                TelemetryRow("CONF", confPct, NeonMint)
                TelemetryRow("DIST", distStr, if (isCalibrated) Mark85Cyan else TextSecondary)
                TelemetryRow("VEH SPD", spdStr, if (activeTel?.isSpeedAvailable == true) Mark85OrangeBright else TextSecondary)
                TelemetryRow("TRK", trkStatus, if (trkStatus == "LOCKED") NeonMint else Mark85Cyan)
                TelemetryRow("DIR", dirLabel, TextPrimary)
            }
        }
    }
}

/**
 * Mark 85 BOTTOM PANEL (JARVIS Voice Dock & Core Controls):
 * Real voice status • Listening waveform indicator • Mic button • Hindi toggle • Capture • Quick actions
 */
@Composable
fun Mark85BottomPanel(
    voiceState: VoiceAssistantState,
    ttsEnabled: Boolean,
    hasMicPermission: Boolean,
    isRecording: Boolean,
    liveSpeedText: String,
    speedSourceLabel: String,
    showOptics: Boolean,
    nightVisionState: NightVisionState = NightVisionState(),
    torchEnabled: Boolean = false,
    hasFlashUnit: Boolean = false,
    onToggleNightVision: () -> Unit = {},
    onToggleTorch: () -> Unit = {},
    onToggleHindiVoice: () -> Unit,
    onMicClick: () -> Unit,
    onCapture: () -> Unit,
    onRecordToggle: () -> Unit,
    onSwitchCamera: () -> Unit,
    onOpenGallery: () -> Unit,
    onOpenMemory: () -> Unit,
    onToggleOptics: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pulseTransition = rememberInfiniteTransition(label = "jarvis_voice")
    val barPulse by pulseTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(420, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "voice_bar"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("mark85_bottom_panel"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // JARVIS Voice Assistant Status Bar
        Surface(
            color = Mark85Glass,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(
                1.dp,
                if (voiceState.isListening) AlertCrimson else Mark85BorderCyan.copy(alpha = 0.6f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Real Voice Activity Bars (animated ONLY while actively listening)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(0.5f, 1.0f, 0.7f, 0.9f).forEach { factor ->
                        val heightDp = if (voiceState.isListening) {
                            (6 + (14 * barPulse * factor)).dp
                        } else {
                            6.dp
                        }
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(heightDp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    when {
                                        voiceState.isListening -> AlertCrimson
                                        voiceState.ttsReady -> Mark85Cyan
                                        else -> TextSecondary
                                    }
                                )
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            voiceState.isListening -> "JARVIS LISTENING • MIC ON"
                            !hasMicPermission -> "JARVIS • MIC PERMISSION NEEDED"
                            !voiceState.speechRecognitionAvailable -> "JARVIS • MIC UNAVAILABLE"
                            else -> "JARVIS • GPS SPD: $liveSpeedText ($speedSourceLabel)"
                        },
                        style = hudMonoStyle(9.5f),
                        color = if (voiceState.isListening) AlertCrimson else Mark85Cyan,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = voiceState.lastSpokenMessage.ifBlank {
                            voiceState.lastHeardCommand.ifBlank { voiceState.statusNote }
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = TextPrimary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onMicClick,
                    modifier = Modifier
                        .background(
                            if (voiceState.isListening) AlertCrimson.copy(alpha = 0.25f) else Mark85Cyan.copy(alpha = 0.14f),
                            CircleShape
                        )
                        .border(
                            1.dp,
                            if (voiceState.isListening) AlertCrimson else Mark85Cyan.copy(alpha = 0.7f),
                            CircleShape
                        )
                        .testTag("voice_mic_button")
                ) {
                    Icon(
                        imageVector = if (hasMicPermission) Icons.Filled.Mic else Icons.Filled.MicOff,
                        contentDescription = "Activate JARVIS voice mic",
                        tint = if (voiceState.isListening) AlertCrimson else Mark85Cyan,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Primary Controls Row: HINDI Voice Toggle | Mark 85 Shutter | Quick Record
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onToggleHindiVoice,
                color = if (ttsEnabled) NeonMint.copy(alpha = 0.18f) else Mark85Glass,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (ttsEnabled) NeonMint else Mark85Cyan.copy(alpha = 0.35f)),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("hindi_voice_toggle_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (ttsEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = "Toggle Hindi voice",
                        tint = if (ttsEnabled) NeonMint else TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = if (ttsEnabled) "HINDI: ON" else "HINDI: OFF",
                        style = hudMonoStyle(10f),
                        color = if (ttsEnabled) NeonMint else TextSecondary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Arc-reactor styled shutter button
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .border(2.5.dp, Mark85Cyan, CircleShape)
                    .padding(4.dp)
                    .clip(CircleShape)
                    .background(ObsidianBlack.copy(alpha = 0.72f))
                    .border(1.5.dp, Mark85Orange, CircleShape)
                    .clickable(onClick = onCapture)
                    .testTag("capture_photo_button"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "CAP",
                    style = hudMonoStyle(9.5f),
                    color = Mark85Cyan,
                    maxLines = 1
                )
            }

            Surface(
                onClick = onOpenMemory,
                color = Mark85Glass,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Mark85BorderCyan.copy(alpha = 0.6f)),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("memory_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.History,
                        contentDescription = "Open visual memory",
                        tint = Mark85Cyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "MEMORY",
                        style = hudMonoStyle(10f),
                        color = TextPrimary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // Secondary compact action bar: Night Vision ON/OFF (software), Torch, Gallery, Optics, Rec, Switch Cam
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onToggleNightVision,
                color = if (nightVisionState.enabled) NeonMint.copy(alpha = 0.20f) else Mark85Glass,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    1.dp,
                    when {
                        nightVisionState.enabled -> NeonMint
                        nightVisionState.isLowLightDetected -> Mark85OrangeBright
                        else -> Mark85BorderCyan.copy(alpha = 0.45f)
                    }
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("night_vision_toggle_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.NightlightRound,
                        contentDescription = "Toggle software night vision",
                        tint = if (nightVisionState.enabled) NeonMint else if (nightVisionState.isLowLightDetected) Mark85OrangeBright else TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (nightVisionState.enabled) "NV: ON" else "NV: OFF",
                        style = hudMonoStyle(9.2f),
                        color = if (nightVisionState.enabled) NeonMint else if (nightVisionState.isLowLightDetected) Mark85OrangeBright else TextSecondary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onToggleTorch,
                    modifier = Modifier.testTag("torch_toggle_button")
                ) {
                    Icon(
                        imageVector = if (torchEnabled) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff,
                        contentDescription = if (hasFlashUnit) "Toggle flashlight" else "Flashlight unavailable on this lens",
                        tint = when {
                            !hasFlashUnit -> TextSecondary.copy(alpha = 0.45f)
                            torchEnabled -> Mark85OrangeBright
                            else -> TextSecondary
                        }
                    )
                }
                IconButton(onClick = onOpenGallery, modifier = Modifier.testTag("gallery_button")) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = "Open gallery", tint = TextSecondary)
                }
                IconButton(onClick = onToggleOptics, modifier = Modifier.testTag("optics_button")) {
                    Icon(
                        Icons.Filled.Tune,
                        contentDescription = "Optics zoom and exposure",
                        tint = if (showOptics) Mark85Cyan else TextSecondary
                    )
                }
                IconButton(onClick = onRecordToggle, modifier = Modifier.testTag("record_video_button")) {
                    Icon(
                        if (isRecording) Icons.Filled.Stop else Icons.Filled.Videocam,
                        contentDescription = if (isRecording) "Stop recording" else "Start video recording",
                        tint = if (isRecording) AlertCrimson else TextSecondary
                    )
                }
                IconButton(onClick = onSwitchCamera, modifier = Modifier.testTag("switch_camera_button")) {
                    Icon(Icons.Filled.Cameraswitch, contentDescription = "Switch camera", tint = Mark85Cyan)
                }
            }
        }
    }
}

@Composable
private fun HudStatusBadge(
    text: String,
    accent: Color,
    onClick: (() -> Unit)? = null,
    testTag: String? = null
) {
    val mod = Modifier
        .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            color = Mark85Glass,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
            modifier = mod.heightIn(min = 48.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp)) {
                Text(text = text, style = hudMonoStyle(9.5f), color = accent, maxLines = 1, softWrap = false)
            }
        }
    } else {
        Surface(
            color = Mark85Glass,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
            modifier = mod
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp)) {
                Text(text = text, style = hudMonoStyle(9.5f), color = accent, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun TelemetryRow(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = hudMonoStyle(8.5f), color = TextSecondary, maxLines = 1, softWrap = false)
        Text(
            text = value,
            style = hudMonoStyle(9f),
            color = valueColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SelectedTargetCard(
    track: TrackedObject,
    displayNumber: Int,
    telemetry: VehicleTelemetry?,
    isCalibrated: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = trackingLineColor(track.category, track.label)
    val label = TrackingLineHelper.formatNumberedLabel(displayNumber, track.label, track.category)
    val confPct = "${(track.confidence * 100f).toInt()}%"
    val distStr = telemetry?.estimatedDistanceMeters?.let {
        if (it < 10f) "${String.format(Locale.US, "%.1f", it)} m" else "${it.toInt()} m"
    } ?: "-- m"
    val spdStr = if (telemetry != null && telemetry.isSpeedAvailable && telemetry.estimatedSpeedKmh != null) {
        "${telemetry.estimatedSpeedKmh.toInt()} km/h"
    } else {
        "-- km/h"
    }
    val dirStr = when (telemetry?.motionDirection ?: MotionDirection.UNKNOWN) {
        MotionDirection.APPROACHING -> "APPROACHING"
        MotionDirection.DEPARTING -> "DEPARTING"
        MotionDirection.MOVING_LEFT -> "MOVING LEFT"
        MotionDirection.MOVING_RIGHT -> "MOVING RIGHT"
        MotionDirection.STATIONARY -> "STATIONARY"
        MotionDirection.UNKNOWN -> "--"
    }

    Surface(
        color = Mark85Glass.copy(alpha = 0.90f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.3.dp, accent),
        modifier = modifier
            .fillMaxWidth()
            .testTag("selected_target_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, top = 4.dp, bottom = 4.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(accent, CircleShape)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "$label  •  CONF $confPct",
                    style = hudMonoStyle(10.5f),
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "DIST $distStr${if (!isCalibrated) " (EST)" else ""}  •  DIR $dirStr  •  REL SPD $spdStr",
                    style = hudMonoStyle(8.8f),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dismiss_target_card_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Close target details",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun RoadSpeedLimitBadge(
    speedLimitState: SpeedLimitState,
    modifier: Modifier = Modifier
) {
    if (speedLimitState.isKnown && speedLimitState.limitKmh != null) {
        Surface(
            color = Mark85Glass.copy(alpha = 0.90f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.4.dp, AlertCrimson),
            modifier = modifier.testTag("speed_limit_sign_badge")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    color = Color.White,
                    shape = CircleShape,
                    border = BorderStroke(3.dp, AlertCrimson),
                    modifier = Modifier.size(34.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "${speedLimitState.limitKmh}",
                            style = hudMonoStyle(12f),
                            color = Color.Black,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                Column {
                    Text(
                        text = "SPEED LIMIT",
                        style = hudMonoStyle(7.2f),
                        color = TextSecondary,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "${speedLimitState.limitKmh} km/h",
                        style = hudMonoStyle(10.5f),
                        color = TextPrimary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    } else {
        Surface(
            color = Mark85Glass,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, Mark85BorderCyan.copy(alpha = 0.45f)),
            modifier = modifier.testTag("speed_limit_unknown_badge")
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = "SPEED LIMIT",
                    style = hudMonoStyle(7.2f),
                    color = TextSecondary,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = "UNKNOWN",
                    style = hudMonoStyle(9.5f),
                    color = Mark85OrangeBright,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

private fun hudMonoStyle(sizeSp: Float) = androidx.compose.ui.text.TextStyle(
    fontFamily = JetBrainsMonoFontFamily,
    fontWeight = FontWeight.Bold,
    fontSize = sizeSp.sp,
    letterSpacing = 0.4.sp
)
