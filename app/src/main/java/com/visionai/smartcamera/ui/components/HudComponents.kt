package com.visionai.smartcamera.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.visionai.smartcamera.R
import com.visionai.smartcamera.domain.logic.CoordinateMapper
import com.visionai.smartcamera.domain.logic.HorizonState
import com.visionai.smartcamera.domain.logic.LabelPlacement
import com.visionai.smartcamera.domain.logic.SpeedLimitSignDetector
import com.visionai.smartcamera.domain.logic.TrackingLineColorKey
import com.visionai.smartcamera.domain.logic.TrackingLineHelper
import com.visionai.smartcamera.domain.model.DetectionLabelHelper
import com.visionai.smartcamera.domain.model.ModelStatus
import com.visionai.smartcamera.domain.model.ObjectCategory
import com.visionai.smartcamera.domain.model.SpeedReliability
import com.visionai.smartcamera.domain.model.TrackedObject
import com.visionai.smartcamera.domain.model.VehicleTelemetry
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.rotate
import com.visionai.smartcamera.ui.theme.AlertCrimson
import com.visionai.smartcamera.ui.theme.CategoryCoral
import com.visionai.smartcamera.ui.theme.CategoryLime
import com.visionai.smartcamera.ui.theme.CategoryOrange
import com.visionai.smartcamera.ui.theme.CategoryTeal
import com.visionai.smartcamera.ui.theme.CategoryViolet
import com.visionai.smartcamera.ui.theme.CategoryYellow
import com.visionai.smartcamera.ui.theme.DeepNavy
import com.visionai.smartcamera.ui.theme.ElectricBlue
import com.visionai.smartcamera.ui.theme.ElectricBlueBright
import com.visionai.smartcamera.ui.theme.HazardAmber
import com.visionai.smartcamera.ui.theme.HologramCyan
import com.visionai.smartcamera.ui.theme.JetBrainsMonoFontFamily
import com.visionai.smartcamera.ui.theme.NavyOutline
import com.visionai.smartcamera.ui.theme.NavySurface
import com.visionai.smartcamera.ui.theme.NeonMint
import com.visionai.smartcamera.ui.theme.ObsidianBlack
import com.visionai.smartcamera.ui.theme.Mark85Blue
import com.visionai.smartcamera.ui.theme.Mark85Cyan
import com.visionai.smartcamera.ui.theme.Mark85Glass
import com.visionai.smartcamera.ui.theme.Mark85Orange
import com.visionai.smartcamera.ui.theme.Mark85OrangeBright
import com.visionai.smartcamera.ui.theme.TextPrimary
import com.visionai.smartcamera.ui.theme.TextSecondary
import com.visionai.smartcamera.ui.theme.TrackingAutoYellow
import com.visionai.smartcamera.ui.theme.TrackingBikeBlue
import com.visionai.smartcamera.ui.theme.TrackingCarGreen
import com.visionai.smartcamera.ui.theme.TrackingPersonPink
import com.visionai.smartcamera.ui.theme.TrackingTruckOrange

/**
 * Distinct, high-contrast color palette per object category for instant visual scanning.
 */
fun detectionOverlayColor(category: ObjectCategory): Color = when (category) {
    ObjectCategory.HUMAN -> NeonMint
    ObjectCategory.CAR -> HologramCyan
    ObjectCategory.BIKE -> CategoryYellow
    ObjectCategory.BUS,
    ObjectCategory.TRUCK -> CategoryOrange
    ObjectCategory.TRANSPORT -> ElectricBlueBright
    ObjectCategory.TRAFFIC_SIGN -> AlertCrimson
    ObjectCategory.ANIMAL,
    ObjectCategory.BIRD -> CategoryLime
    ObjectCategory.ELECTRONICS -> CategoryViolet
    ObjectCategory.FOOD -> CategoryCoral
    ObjectCategory.ACCESSORY,
    ObjectCategory.SPORTS -> CategoryTeal
    ObjectCategory.FURNITURE,
    ObjectCategory.HOUSEHOLD -> CategoryTeal
    ObjectCategory.OTHER -> TextPrimary
}

/**
 * Resolves the exact requested color for individual object tracking lines and synchronized overlays:
 * Car=Green, Bike=Blue, Person=Pink, Auto=Yellow, Truck=Orange.
 */
fun trackingLineColor(category: ObjectCategory, rawLabel: String): Color =
    when (TrackingLineHelper.resolveColorKey(category, rawLabel)) {
        TrackingLineColorKey.GREEN_CAR -> TrackingCarGreen
        TrackingLineColorKey.BLUE_BIKE -> TrackingBikeBlue
        TrackingLineColorKey.PINK_PERSON -> TrackingPersonPink
        TrackingLineColorKey.YELLOW_AUTO -> TrackingAutoYellow
        TrackingLineColorKey.ORANGE_TRUCK -> TrackingTruckOrange
        TrackingLineColorKey.CYAN_DEFAULT -> detectionOverlayColor(category)
    }

@Composable
fun HolographicScannerOverlay(
    tracks: List<TrackedObject>,
    isScanning: Boolean,
    showHudGrid: Boolean,
    frameWidth: Int = 0,
    frameHeight: Int = 0,
    safeTopPx: Float = 0f,
    safeBottomPx: Float = 0f,
    telemetries: List<VehicleTelemetry> = emptyList(),
    horizonState: HorizonState = HorizonState(),
    isCalibrated: Boolean = false,
    showLaneGuides: Boolean = true,
    hoodMaskRatio: Float = 0f,
    showCalibrationGuides: Boolean = false,
    hudOrangeHighlights: Boolean = true,
    showScanningAnimation: Boolean = true,
    isModelReady: Boolean = true,
    selectedTrackId: Int? = null,
    minCertaintyForLabel: Float = 0.65f,
    activeSpeedLimitKmh: Int? = null,
    trackingOriginBottomInsetPx: Float = 0f,
    modifier: Modifier = Modifier
) {
    val textMeasurer: TextMeasurer = rememberTextMeasurer()
    val telemetryById = androidx.compose.runtime.remember(telemetries) {
        telemetries.associateBy { it.trackId }
    }
    val infiniteTransition = rememberInfiniteTransition(label = "hud_scan")
    val scanProgress by infiniteTransition.animateFloat(
        initialValue = 0.12f,
        targetValue = 0.88f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scan_line"
    )
    val outerRingAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "outer_ring_angle"
    )
    val innerRingAngle by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "inner_ring_angle"
    )

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("detection_overlay_canvas")
    ) {
        val w = size.width
        val h = size.height

        // Hide all grid, lane, horizon, and hood guide lines unless calibration mode is explicitly open
        if (showCalibrationGuides && showHudGrid) {
            val gridColor = HologramCyan.copy(alpha = 0.14f)
            drawLine(gridColor, Offset(w / 3f, 0f), Offset(w / 3f, h), strokeWidth = 1.dp.toPx())
            drawLine(gridColor, Offset(w * 2f / 3f, 0f), Offset(w * 2f / 3f, h), strokeWidth = 1.dp.toPx())
            drawLine(gridColor, Offset(0f, h / 3f), Offset(w, h / 3f), strokeWidth = 1.dp.toPx())
            drawLine(gridColor, Offset(0f, h * 2f / 3f), Offset(w, h * 2f / 3f), strokeWidth = 1.dp.toPx())
        }

        val horizonY = (horizonState.horizonYRatio.coerceIn(0.28f, 0.72f)) * h
        if (showCalibrationGuides && showLaneGuides) {
            val laneColor = HologramCyan.copy(alpha = 0.28f)
            val laneDash = PathEffect.dashPathEffect(floatArrayOf(16f, 12f), 0f)
            val vanishX = w * 0.5f
            drawLine(laneColor, Offset(vanishX - w * 0.04f, horizonY), Offset(w * 0.14f, h * 0.96f), 1.5.dp.toPx(), pathEffect = laneDash)
            drawLine(laneColor, Offset(vanishX + w * 0.04f, horizonY), Offset(w * 0.86f, h * 0.96f), 1.5.dp.toPx(), pathEffect = laneDash)
        }

        // Stabilized IMU horizon lock line (visible only when calibration mode is open)
        if (showCalibrationGuides && (horizonState.isSensorActive || isCalibrated)) {
            val hColor = if (horizonState.isLocked) NeonMint.copy(alpha = 0.72f) else HologramCyan.copy(alpha = 0.55f)
            val hDash = if (horizonState.isLocked) null else PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
            rotate(degrees = -horizonState.rollDeg.coerceIn(-25f, 25f), pivot = Offset(w * 0.5f, horizonY)) {
                drawLine(
                    color = hColor,
                    start = Offset(w * 0.08f, horizonY),
                    end = Offset(w * 0.34f, horizonY),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = hDash
                )
                drawLine(
                    color = hColor,
                    start = Offset(w * 0.66f, horizonY),
                    end = Offset(w * 0.92f, horizonY),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = hDash
                )
                drawCircle(
                    color = hColor,
                    radius = 3.dp.toPx(),
                    center = Offset(w * 0.5f, horizonY)
                )
            }
        }

        // Hood / ROI mask band (visible only when calibration mode is open)
        if (showCalibrationGuides && hoodMaskRatio > 0.01f) {
            val maskTop = h * (1f - hoodMaskRatio.coerceIn(0f, 0.35f))
            drawRect(
                color = ObsidianBlack.copy(alpha = 0.42f),
                topLeft = Offset(0f, maskTop),
                size = Size(w, h - maskTop)
            )
            drawLine(
                color = HologramCyan.copy(alpha = 0.55f),
                start = Offset(0f, maskTop),
                end = Offset(w, maskTop),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            )
        }

        // Mark 85 rotating circular arc-reactor reticle (ONLY animated when real scanning & model are active)
        if (showScanningAnimation && isScanning && isModelReady) {
            val center = Offset(w * 0.5f, h * 0.48f)
            val baseRadius = (minOf(w, h) * 0.16f).coerceIn(48.dp.toPx(), 96.dp.toPx())
            val outerStroke = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
            val innerStroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)

            // Outer segmented rotating cyan arcs
            rotate(degrees = outerRingAngle, pivot = center) {
                val r = baseRadius
                val tl = Offset(center.x - r, center.y - r)
                val sz = Size(r * 2f, r * 2f)
                drawArc(Mark85Cyan.copy(alpha = 0.28f), 0f, 55f, false, tl, sz, style = outerStroke)
                drawArc(Mark85Cyan.copy(alpha = 0.28f), 120f, 55f, false, tl, sz, style = outerStroke)
                drawArc(Mark85Cyan.copy(alpha = 0.28f), 240f, 55f, false, tl, sz, style = outerStroke)
                drawArc(Mark85Blue.copy(alpha = 0.22f), 68f, 38f, false, tl, sz, style = outerStroke)
                drawArc(Mark85Blue.copy(alpha = 0.22f), 188f, 38f, false, tl, sz, style = outerStroke)
                drawArc(Mark85Blue.copy(alpha = 0.22f), 308f, 38f, false, tl, sz, style = outerStroke)
            }

            // Inner counter-rotating subtle targeting arcs
            rotate(degrees = innerRingAngle, pivot = center) {
                val r = baseRadius * 0.68f
                val tl = Offset(center.x - r, center.y - r)
                val sz = Size(r * 2f, r * 2f)
                val arcAccent = if (tracks.isNotEmpty() && hudOrangeHighlights) {
                    Mark85Orange.copy(alpha = 0.36f)
                } else {
                    Mark85Cyan.copy(alpha = 0.26f)
                }
                drawArc(arcAccent, 15f, 75f, false, tl, sz, style = innerStroke)
                drawArc(arcAccent, 195f, 75f, false, tl, sz, style = innerStroke)
            }

            // Delicate center crosshair ticks
            val tickInner = baseRadius * 0.16f
            val tickOuter = baseRadius * 0.30f
            val tickColor = Mark85Cyan.copy(alpha = 0.38f)
            drawLine(tickColor, Offset(center.x - tickOuter, center.y), Offset(center.x - tickInner, center.y), 1.dp.toPx())
            drawLine(tickColor, Offset(center.x + tickInner, center.y), Offset(center.x + tickOuter, center.y), 1.dp.toPx())
            drawLine(tickColor, Offset(center.x, center.y - tickOuter), Offset(center.x, center.y - tickInner), 1.dp.toPx())
            drawLine(tickColor, Offset(center.x, center.y + tickInner), Offset(center.x, center.y + tickOuter), 1.dp.toPx())
            drawCircle(Mark85Cyan.copy(alpha = 0.45f), radius = 2.dp.toPx(), center = center)

            // Vertical scanline sweep only while actively searching with no locked objects yet
            if (tracks.isEmpty()) {
                val scanY = h * scanProgress
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Mark85Cyan.copy(alpha = 0.12f),
                            Color.Transparent
                        ),
                        startY = (scanY - 28.dp.toPx()).coerceAtLeast(0f),
                        endY = (scanY + 28.dp.toPx()).coerceAtMost(h)
                    ),
                    topLeft = Offset(0f, (scanY - 28.dp.toPx()).coerceAtLeast(0f)),
                    size = Size(w, 56.dp.toPx())
                )
                drawLine(
                    color = Mark85Cyan.copy(alpha = 0.38f),
                    start = Offset(24.dp.toPx(), scanY),
                    end = Offset(w - 24.dp.toPx(), scanY),
                    strokeWidth = 1.2.dp.toPx()
                )
            }
        }

        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f), 0f)
        val borderWidth = 1.6.dp.toPx()
        val shadowWidth = 3.2.dp.toPx()
        val cornerStrokePx = 2.8.dp.toPx()
        val cornerShadowPx = 4.6.dp.toPx()
        val padH = 8.dp.toPx()
        val padV = 4.dp.toPx()
        val pillCorner = CornerRadius(7.dp.toPx(), 7.dp.toPx())
        val marginPx = 6.dp.toPx()
        val gapPx = 4.dp.toPx()
        val occupiedLabels = mutableListOf<LabelPlacement>()

        // Prioritize humans & road vehicles, then nearest distance, then highest confidence
        val sortedTracks = tracks.sortedWith(
            compareByDescending<TrackedObject> {
                it.category == ObjectCategory.HUMAN || it.category.isVehicle
            }.thenBy {
                telemetryById[it.trackId]?.estimatedDistanceMeters ?: Float.MAX_VALUE
            }.thenByDescending {
                it.confidence
            }
        )

        // Pass 1: Draw all visible bounding boxes cleanly with thin crisp borders.
        val visibleItems = sortedTracks.mapNotNull { track ->
            val mapped = CoordinateMapper.mapFillCenterBox(
                box = track.boundingBox,
                frameWidth = frameWidth,
                frameHeight = frameHeight,
                viewWidth = w,
                viewHeight = h,
                mirrorHorizontally = false // Analysis bitmap is already mirrored for front camera
            )
            if (!mapped.isVisible) null else track to mapped
        }

        // Pass 0: Draw individual colored tracking lines from camera bottom-center origin
        // to each tracked object's anchor point so lines follow moving objects in real time
        // and disappear immediately when a track is lost.
        if (visibleItems.isNotEmpty()) {
            val originInset = trackingOriginBottomInsetPx.coerceIn(0f, (h * 0.35f).coerceAtLeast(0f))
            val originPoint = Offset(w * 0.5f, h - originInset)
            val lineShadowPx = 4.2.dp.toPx()
            val lineStrokePx = 2.4.dp.toPx()

            for ((track, mapped) in visibleItems) {
                val endpoints = TrackingLineHelper.computeEndpoints(
                    trackId = track.trackId,
                    category = track.category,
                    rawLabel = track.label,
                    mappedBox = mapped,
                    viewWidth = w,
                    viewHeight = h,
                    bottomOriginInsetPx = originInset
                ) ?: continue

                val tel = telemetryById[track.trackId]
                val isOverspeed = track.category.isVehicle && SpeedLimitSignDetector.isSpeedExceeded(
                    measuredSpeedKmh = tel?.estimatedSpeedKmh,
                    isSpeedAvailable = tel?.isSpeedAvailable == true,
                    activeLimitKmh = activeSpeedLimitKmh
                )
                val lineColor = if (isOverspeed) AlertCrimson else trackingLineColor(track.category, track.label)
                val lineAlpha = if (track.isCoasted) 0.45f else 0.92f
                val start = Offset(endpoints.originX, endpoints.originY)
                val end = Offset(endpoints.targetX, endpoints.targetY)

                drawLine(
                    color = Color.Black.copy(alpha = 0.45f),
                    start = start,
                    end = end,
                    strokeWidth = lineShadowPx,
                    cap = StrokeCap.Round,
                    pathEffect = if (track.isCoasted) dashEffect else null
                )
                drawLine(
                    color = lineColor.copy(alpha = lineAlpha),
                    start = start,
                    end = end,
                    strokeWidth = if (track.trackId == selectedTrackId) lineStrokePx * 1.25f else lineStrokePx,
                    cap = StrokeCap.Round,
                    pathEffect = if (track.isCoasted) dashEffect else null
                )
                drawCircle(
                    color = Color.Black.copy(alpha = 0.65f),
                    radius = 5.5.dp.toPx(),
                    center = end
                )
                drawCircle(
                    color = lineColor.copy(alpha = lineAlpha),
                    radius = 3.8.dp.toPx(),
                    center = end
                )
            }

            // Bottom-center tracking origin hub
            drawCircle(
                color = Mark85Glass.copy(alpha = 0.85f),
                radius = 7.dp.toPx(),
                center = originPoint
            )
            drawCircle(
                color = Mark85Cyan.copy(alpha = 0.95f),
                radius = 7.dp.toPx(),
                center = originPoint,
                style = Stroke(width = 1.6.dp.toPx())
            )
            drawCircle(
                color = Mark85Cyan,
                radius = 2.6.dp.toPx(),
                center = originPoint
            )
        }

        for ((index, item) in visibleItems.withIndex()) {
            val (track, mapped) = item
            val left = mapped.left
            val top = mapped.top
            val right = mapped.right
            val bottom = mapped.bottom
            val boxW = mapped.width
            val boxH = mapped.height
            val tel = telemetryById[track.trackId]
            val isOverspeed = track.category.isVehicle && SpeedLimitSignDetector.isSpeedExceeded(
                measuredSpeedKmh = tel?.estimatedSpeedKmh,
                isSpeedAvailable = tel?.isSpeedAvailable == true,
                activeLimitKmh = activeSpeedLimitKmh
            )
            val baseColor = when {
                isOverspeed -> AlertCrimson
                track.trackId == selectedTrackId -> Mark85Cyan
                else -> trackingLineColor(track.category, track.label)
            }
            val isPrimary = index < 5 || track.trackId == selectedTrackId
            val borderAlpha = when {
                track.isCoasted -> 0.55f
                isOverspeed -> 1.0f
                track.trackId == selectedTrackId -> 1.0f
                isPrimary -> 0.95f
                else -> 0.65f
            }
            val borderStyle = if (track.isCoasted) {
                Stroke(width = borderWidth, pathEffect = dashEffect)
            } else {
                Stroke(width = if (track.trackId == selectedTrackId || isOverspeed) 2.2.dp.toPx() else if (isPrimary) borderWidth else 1.2.dp.toPx())
            }

            // Very subtle tint so camera view stays clear and uncluttered
            drawRect(
                color = baseColor.copy(alpha = if (track.isCoasted) 0.03f else if (isPrimary) 0.07f else 0.03f),
                topLeft = Offset(left, top),
                size = Size(boxW, boxH)
            )
            if (isPrimary) {
                // Subtle dark halo for crisp contrast over bright street scenes
                drawRect(
                    color = Color.Black.copy(alpha = if (track.isCoasted) 0.30f else 0.52f),
                    topLeft = Offset(left, top),
                    size = Size(boxW, boxH),
                    style = Stroke(width = shadowWidth)
                )
            }
            drawRect(
                color = baseColor.copy(alpha = borderAlpha),
                topLeft = Offset(left, top),
                size = Size(boxW, boxH),
                style = borderStyle
            )

            // Crisp slim corner brackets for prioritized objects
            if (isPrimary) {
                val cornerLen = minOf(18.dp.toPx(), boxW * 0.24f, boxH * 0.24f)
                if (cornerLen >= 4f) {
                    val shadowColor = Color.Black.copy(alpha = 0.65f)
                    val bracketColor = if (isOverspeed) AlertCrimson else if (track.trackId == selectedTrackId) Mark85Cyan else baseColor
                    drawLine(shadowColor, Offset(left, top), Offset(left + cornerLen, top), cornerShadowPx, StrokeCap.Round)
                    drawLine(shadowColor, Offset(left, top), Offset(left, top + cornerLen), cornerShadowPx, StrokeCap.Round)
                    drawLine(shadowColor, Offset(right, top), Offset(right - cornerLen, top), cornerShadowPx, StrokeCap.Round)
                    drawLine(shadowColor, Offset(right, top), Offset(right, top + cornerLen), cornerShadowPx, StrokeCap.Round)
                    drawLine(shadowColor, Offset(left, bottom), Offset(left + cornerLen, bottom), cornerShadowPx, StrokeCap.Round)
                    drawLine(shadowColor, Offset(left, bottom), Offset(left, bottom - cornerLen), cornerShadowPx, StrokeCap.Round)
                    drawLine(shadowColor, Offset(right, bottom), Offset(right - cornerLen, bottom), cornerShadowPx, StrokeCap.Round)
                    drawLine(shadowColor, Offset(right, bottom), Offset(right, bottom - cornerLen), cornerShadowPx, StrokeCap.Round)

                    drawLine(bracketColor, Offset(left, top), Offset(left + cornerLen, top), cornerStrokePx, StrokeCap.Round)
                    drawLine(bracketColor, Offset(left, top), Offset(left, top + cornerLen), cornerStrokePx, StrokeCap.Round)
                    drawLine(bracketColor, Offset(right, top), Offset(right - cornerLen, top), cornerStrokePx, StrokeCap.Round)
                    drawLine(bracketColor, Offset(right, top), Offset(right, top + cornerLen), cornerStrokePx, StrokeCap.Round)
                    drawLine(bracketColor, Offset(left, bottom), Offset(left + cornerLen, bottom), cornerStrokePx, StrokeCap.Round)
                    drawLine(bracketColor, Offset(left, bottom), Offset(left, bottom - cornerLen), cornerStrokePx, StrokeCap.Round)
                    drawLine(bracketColor, Offset(right, bottom), Offset(right - cornerLen, bottom), cornerStrokePx, StrokeCap.Round)
                    drawLine(bracketColor, Offset(right, bottom), Offset(right, bottom - cornerLen), cornerStrokePx, StrokeCap.Round)
                }
            }
        }

        // Pass 2: Draw synchronized dark translucent telemetry pills for top 5 prioritized objects (plus selected);
        // keep borders matched to each object's tracking line color (or crimson when exceeding road speed limit).
        val compactTagStyle = TextStyle(
            color = TextPrimary,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 10.5.sp
        )
        val dotRadius = 4.dp.toPx()
        val dotRingRadius = 5.5.dp.toPx()
        val thinBorderPx = 1.2.dp.toPx()

        for ((index, item) in visibleItems.withIndex()) {
            val (track, mapped) = item
            val telemetry = telemetryById[track.trackId]
            val isOverspeed = track.category.isVehicle && SpeedLimitSignDetector.isSpeedExceeded(
                measuredSpeedKmh = telemetry?.estimatedSpeedKmh,
                isSpeedAvailable = telemetry?.isSpeedAvailable == true,
                activeLimitKmh = activeSpeedLimitKmh
            )
            val boxColor = when {
                isOverspeed -> AlertCrimson
                track.trackId == selectedTrackId -> Mark85Cyan
                else -> trackingLineColor(track.category, track.label)
            }

            if (index >= 5 && track.trackId != selectedTrackId) {
                val dotCenter = Offset(
                    x = ((mapped.left + mapped.right) * 0.5f).coerceIn(marginPx, w - marginPx),
                    y = mapped.top.coerceIn(safeTopPx + marginPx, h - safeBottomPx - marginPx)
                )
                drawCircle(
                    color = Mark85Glass.copy(alpha = 0.85f),
                    radius = dotRingRadius,
                    center = dotCenter
                )
                drawCircle(
                    color = boxColor.copy(alpha = 0.92f),
                    radius = dotRadius,
                    center = dotCenter
                )
                continue
            }

            val shortName = DetectionLabelHelper.displayName(
                rawLabel = track.label,
                category = track.category,
                confidence = track.confidence,
                minCertainty = minCertaintyForLabel
            )
            val confPct = "${(track.confidence * 100f).toInt()}%"
            val distText = telemetry?.estimatedDistanceMeters?.let { dist ->
                if (dist < 10f) "${String.format(java.util.Locale.US, "%.1f", dist)}m" else "${dist.toInt()}m"
            } ?: "-- m"
            val speedText = when {
                telemetry == null -> null
                telemetry.isSpeedAvailable && telemetry.estimatedSpeedKmh != null -> {
                    val v = telemetry.estimatedSpeedKmh.toInt()
                    if (isOverspeed) "$v km/h OVER" else "$v km/h"
                }
                telemetry.speedReliability == SpeedReliability.UNCALIBRATED -> "CALIBRATE"
                telemetry.speedReliability == SpeedReliability.ACQUIRING -> "ACQ..."
                else -> "-- km/h"
            }
            val singleLineTag = if (speedText == null) {
                "#${track.trackId} $shortName $confPct"
            } else {
                "#${track.trackId} $shortName $confPct • $distText • $speedText"
            }

            val pillBorderColor = if (isOverspeed) AlertCrimson else if (track.trackId == selectedTrackId) Mark85Cyan else boxColor
            val tagMeasured = textMeasurer.measure(singleLineTag, style = compactTagStyle, maxLines = 1)
            val pillW = tagMeasured.size.width + padH * 1.6f
            val pillH = tagMeasured.size.height + padV * 1.4f

            val placement = CoordinateMapper.computeLabelPlacement(
                box = mapped,
                pillWidth = pillW,
                pillHeight = pillH,
                viewWidth = w,
                viewHeight = h,
                safeTopPx = safeTopPx,
                safeBottomPx = safeBottomPx,
                marginPx = marginPx,
                gapPx = gapPx,
                occupied = occupiedLabels
            )
            occupiedLabels += placement

            // Dark translucent Mark 85 glass pill with crisp thin border
            drawRoundRect(
                color = Mark85Glass.copy(alpha = 0.80f),
                topLeft = Offset(placement.left, placement.top),
                size = Size(pillW, pillH),
                cornerRadius = pillCorner
            )
            drawRoundRect(
                color = pillBorderColor.copy(alpha = 0.92f),
                topLeft = Offset(placement.left, placement.top),
                size = Size(pillW, pillH),
                cornerRadius = pillCorner,
                style = Stroke(width = thinBorderPx)
            )
            drawText(
                textLayoutResult = tagMeasured,
                topLeft = Offset(placement.left + padH * 0.8f, placement.top + padV * 0.7f)
            )
        }
    }
}

@Composable
fun LiveDetectionPanel(
    tracks: List<TrackedObject>,
    isScanning: Boolean,
    isModelReady: Boolean,
    confidenceThreshold: Float,
    telemetries: List<VehicleTelemetry> = emptyList(),
    isCalibrated: Boolean = false,
    onOpenCalibration: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val sorted = tracks.sortedByDescending { it.confidence }
    val telemetryById = androidx.compose.runtime.remember(telemetries) {
        telemetries.associateBy { it.trackId }
    }
    val hasDetections = sorted.isNotEmpty()
    val accentColor = if (hasDetections) NeonMint else HologramCyan

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("live_detection_panel"),
        color = DeepNavy.copy(alpha = 0.88f),
        shape = RoundedCornerShape(14.dp),
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = accentColor.copy(alpha = if (hasDetections) 0.65f else 0.35f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(
                                if (hasDetections) NeonMint else if (isScanning && isModelReady) HologramCyan else HazardAmber,
                                CircleShape
                            )
                    )
                    Text(
                        text = if (hasDetections) {
                            "LIVE DETECTIONS (${sorted.size})"
                        } else {
                            "LIVE DETECTIONS"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = accentColor,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onOpenCalibration != null) {
                        androidx.compose.material3.TextButton(
                            onClick = onOpenCalibration,
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("panel_calibrate_button")
                        ) {
                            Text(
                                text = if (isCalibrated) "CALIBRATED" else "CALIBRATE",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = if (isCalibrated) NeonMint else HazardAmber,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    Text(
                        text = "≥${(confidenceThreshold * 100f).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            if (!hasDetections) {
                Text(
                    text = when {
                        !isModelReady -> "No object detected • Model loading"
                        !isScanning -> "No object detected • AI paused"
                        else -> "No object detected"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary,
                    modifier = Modifier.testTag("no_object_detected_text")
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 140.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    sorted.forEach { track ->
                        val itemColor = detectionOverlayColor(track.category)
                        val pct = (track.confidence * 100f).toInt().coerceIn(0, 100)
                        val telemetry = telemetryById[track.trackId]
                        val distLabel = telemetry?.estimatedDistanceMeters?.let { " • ~${"%.1f".format(it)}m" }.orEmpty()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("detection_item_${track.trackId}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .background(itemColor, CircleShape)
                                )
                                Column {
                                    val coastTag = if (track.isCoasted) " • TRK" else ""
                                    val displayLabel = DetectionLabelHelper.displayName(
                                        rawLabel = track.label,
                                        category = track.category,
                                        confidence = track.confidence,
                                        minCertainty = confidenceThreshold
                                    )
                                    Text(
                                        text = "#${track.trackId} $displayLabel $pct%$distLabel$coastTag",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (track.isCoasted) TextSecondary else TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (telemetry != null) {
                                        Text(
                                            text = if (telemetry.isSpeedAvailable) {
                                                if (telemetry.isStationary) "Stationary (est.)" else "Estimated speed"
                                            } else {
                                                telemetry.speedReliability.badgeLabel
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (telemetry.isSpeedAvailable) itemColor else HazardAmber,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            if (telemetry != null && telemetry.isSpeedAvailable && telemetry.estimatedSpeedKmh != null) {
                                Surface(
                                    color = itemColor.copy(alpha = 0.22f),
                                    shape = RoundedCornerShape(8.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.5.dp, itemColor)
                                ) {
                                    Text(
                                        text = "${telemetry.estimatedSpeedKmh.toInt()} km/h",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 19.sp
                                        ),
                                        color = itemColor,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                    )
                                }
                            } else {
                                Surface(
                                    color = itemColor.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(6.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, itemColor.copy(alpha = 0.55f))
                                ) {
                                    Text(
                                        text = telemetry?.speedReliability?.badgeLabel ?: "$pct%",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (telemetry != null) HazardAmber else itemColor,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ModelStatusBadge(
    status: ModelStatus,
    fps: Float,
    objectCount: Int = 0,
    modifier: Modifier = Modifier
) {
    val (dotColor, text) = when (status) {
        is ModelStatus.Ready -> NeonMint to "${status.accelerator} • ${"%.1f".format(fps)} FPS • $objectCount obj"
        ModelStatus.Loading -> HazardAmber to "Loading TFLite..."
        ModelStatus.NotInstalled -> HazardAmber to "No .tflite Model"
        is ModelStatus.Error -> AlertCrimson to "Model Error"
    }

    Surface(
        modifier = modifier,
        color = DeepNavy.copy(alpha = 0.85f),
        shape = RoundedCornerShape(50),
        border = androidx.compose.foundation.BorderStroke(1.dp, dotColor.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(dotColor, CircleShape)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun CameraPermissionRationaleCard(
    onRequestPermission: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 460.dp),
            color = NavySurface,
            shape = MaterialTheme.shapes.large,
            border = androidx.compose.foundation.BorderStroke(1.dp, HologramCyan.copy(alpha = 0.35f))
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .background(HologramCyan.copy(alpha = 0.14f), CircleShape)
                        .border(1.dp, HologramCyan.copy(alpha = 0.5f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.CameraAlt,
                        contentDescription = null,
                        tint = HologramCyan,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.camera_permission_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                Text(
                    text = stringResource(R.string.camera_permission_rationale),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Button(
                    onClick = onRequestPermission,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("grant_camera_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = HologramCyan,
                        contentColor = ObsidianBlack
                    )
                ) {
                    Text(stringResource(R.string.grant_camera_permission))
                }
                OutlinedButton(
                    onClick = onOpenSystemSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_settings_button")
                ) {
                    Text(stringResource(R.string.open_app_settings), color = HologramCyan)
                }
            }
        }
    }
}

@Composable
fun MissingModelBanner(
    modelStatus: ModelStatus,
    onOpenModelManager: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (modelStatus is ModelStatus.Ready || modelStatus is ModelStatus.Loading) return

    val isError = modelStatus is ModelStatus.Error
    val accent = if (isError) AlertCrimson else HazardAmber
    val title = if (isError) "AI Model Initialization Failed" else "Object Detection Model Not Installed"
    val body = if (modelStatus is ModelStatus.Error) {
        modelStatus.message
    } else {
        stringResource(R.string.model_missing_notice)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = DeepNavy.copy(alpha = 0.92f),
        shape = MaterialTheme.shapes.medium,
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isError) Icons.Filled.ErrorOutline else Icons.Filled.Memory,
                contentDescription = null,
                tint = accent
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelLarge, color = accent)
                Spacer(modifier = Modifier.height(2.dp))
                Text(body, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            OutlinedButton(
                onClick = onOpenModelManager,
                modifier = Modifier.testTag("banner_install_model_button")
            ) {
                Text("Models", color = HologramCyan)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VisionTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {}
) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = DeepNavy.copy(alpha = 0.95f),
            titleContentColor = TextPrimary
        ),
        navigationIcon = {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("nav_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Navigate back",
                        tint = HologramCyan
                    )
                }
            }
        },
        title = {
            Column {
                Text(text = title, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                if (!subtitle.isNullOrBlank()) {
                    Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = HologramCyan)
                }
            }
        },
        actions = { actions() }
    )
}
