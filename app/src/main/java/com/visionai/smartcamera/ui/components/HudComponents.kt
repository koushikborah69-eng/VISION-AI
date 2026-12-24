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
import com.visionai.smartcamera.domain.logic.VehicleSpeedCalloutKind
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
import com.visionai.smartcamera.ui.theme.SpaceGroteskFontFamily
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

/**
 * Mark 85 Ultra harmonious tracking palette: smooth cyan, green, and blue graphics
 * with subtle orange accents strictly for trucks/warnings.
 */
fun ultraTrackingColor(category: ObjectCategory, rawLabel: String): Color {
    val key = TrackingLineHelper.resolveColorKey(category, rawLabel)
    return when {
        key == TrackingLineColorKey.GREEN_CAR -> TrackingCarGreen
        key == TrackingLineColorKey.BLUE_BIKE -> TrackingBikeBlue
        key == TrackingLineColorKey.YELLOW_AUTO -> Mark85OrangeBright
        key == TrackingLineColorKey.ORANGE_TRUCK -> Mark85OrangeBright
        category == ObjectCategory.BUS -> ElectricBlueBright
        category == ObjectCategory.HUMAN -> Mark85Cyan
        category == ObjectCategory.TRAFFIC_SIGN -> AlertCrimson
        else -> Mark85Cyan
    }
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
    nightVisionEnabled: Boolean = false,
    modifier: Modifier = Modifier
) {
    val textMeasurer: TextMeasurer = rememberTextMeasurer()
    val telemetryById = androidx.compose.runtime.remember(telemetries) {
        telemetries.associateBy { it.trackId }
    }
    val infiniteTransition = rememberInfiniteTransition(label = "hud_ultra")
    val outerRingAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "outer_ring_angle"
    )
    val scanLineProgress by infiniteTransition.animateFloat(
        initialValue = 0.16f,
        targetValue = 0.82f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scan_line"
    )

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("detection_overlay_canvas")
    ) {
        val w = size.width
        val h = size.height
        val reticleCenter = Offset(w * 0.5f, h * 0.46f)
        val railBaselineY = (h - safeBottomPx - 8.dp.toPx()).coerceIn(h * 0.52f, h - 14.dp.toPx())

        // Subtle software Night Vision shadow-lift tint (never claims thermal/IR)
        if (nightVisionEnabled) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF00FFB8).copy(alpha = 0.06f),
                        Color(0xFF003B2F).copy(alpha = 0.16f)
                    ),
                    center = reticleCenter,
                    radius = maxOf(w, h) * 0.72f
                ),
                topLeft = Offset.Zero,
                size = size
            )
        }

        // Calibration guides strictly hidden unless calibration dialog is open
        if (showCalibrationGuides && showHudGrid) {
            val gridColor = HologramCyan.copy(alpha = 0.12f)
            drawLine(gridColor, Offset(w / 3f, 0f), Offset(w / 3f, h), strokeWidth = 1.dp.toPx())
            drawLine(gridColor, Offset(w * 2f / 3f, 0f), Offset(w * 2f / 3f, h), strokeWidth = 1.dp.toPx())
            drawLine(gridColor, Offset(0f, h / 3f), Offset(w, h / 3f), strokeWidth = 1.dp.toPx())
            drawLine(gridColor, Offset(0f, h * 2f / 3f), Offset(w, h * 2f / 3f), strokeWidth = 1.dp.toPx())
        }

        val horizonY = (horizonState.horizonYRatio.coerceIn(0.28f, 0.72f)) * h
        if (showCalibrationGuides && showLaneGuides) {
            val laneColor = HologramCyan.copy(alpha = 0.25f)
            val laneDash = PathEffect.dashPathEffect(floatArrayOf(16f, 12f), 0f)
            val vanishX = w * 0.5f
            drawLine(laneColor, Offset(vanishX - w * 0.04f, horizonY), Offset(w * 0.14f, h * 0.94f), 1.3.dp.toPx(), pathEffect = laneDash)
            drawLine(laneColor, Offset(vanishX + w * 0.04f, horizonY), Offset(w * 0.86f, h * 0.94f), 1.3.dp.toPx(), pathEffect = laneDash)
        }

        if (showCalibrationGuides && (horizonState.isSensorActive || isCalibrated)) {
            val hColor = if (horizonState.isLocked) NeonMint.copy(alpha = 0.72f) else HologramCyan.copy(alpha = 0.55f)
            val hDash = if (horizonState.isLocked) null else PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
            rotate(degrees = -horizonState.rollDeg.coerceIn(-25f, 25f), pivot = Offset(w * 0.5f, horizonY)) {
                drawLine(hColor, Offset(w * 0.08f, horizonY), Offset(w * 0.34f, horizonY), 1.4.dp.toPx(), pathEffect = hDash)
                drawLine(hColor, Offset(w * 0.66f, horizonY), Offset(w * 0.92f, horizonY), 1.4.dp.toPx(), pathEffect = hDash)
                drawCircle(hColor, radius = 2.8.dp.toPx(), center = Offset(w * 0.5f, horizonY))
            }
        }

        if (showCalibrationGuides && hoodMaskRatio > 0.01f) {
            val maskTop = h * (1f - hoodMaskRatio.coerceIn(0f, 0.35f))
            drawRect(ObsidianBlack.copy(alpha = 0.38f), Offset(0f, maskTop), Size(w, h - maskTop))
            drawLine(
                HologramCyan.copy(alpha = 0.50f),
                Offset(0f, maskTop),
                Offset(w, maskTop),
                1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            )
        }

        // Map EVERY visible tracked object (all supported COCO classes, zero cap!)
        val visibleItems = tracks.mapNotNull { track ->
            val mapped = CoordinateMapper.mapFillCenterBox(
                box = track.boundingBox,
                frameWidth = frameWidth,
                frameHeight = frameHeight,
                viewWidth = w,
                viewHeight = h,
                mirrorHorizontally = false
            )
            if (!mapped.isVisible) null else track to mapped
        }.sortedWith(
            compareByDescending<Pair<TrackedObject, com.visionai.smartcamera.domain.logic.ViewBox>> { (t, _) ->
                t.trackId == selectedTrackId
            }.thenBy { (t, _) ->
                t.trackId
            }
        )

        // Minimal, razor-thin Mark 85 Ultra center reticle (zero bulky labels)
        if (showScanningAnimation && isScanning && isModelReady) {
            val baseRadius = (minOf(w, h) * 0.105f).coerceIn(32.dp.toPx(), 60.dp.toPx())
            val ringAccent = if (nightVisionEnabled) NeonMint else Mark85Cyan
            val ringStroke = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round)

            rotate(degrees = outerRingAngle, pivot = reticleCenter) {
                val tl = Offset(reticleCenter.x - baseRadius, reticleCenter.y - baseRadius)
                val sz = Size(baseRadius * 2f, baseRadius * 2f)
                drawArc(ringAccent.copy(alpha = 0.28f), 0f, 48f, false, tl, sz, style = ringStroke)
                drawArc(ringAccent.copy(alpha = 0.28f), 120f, 48f, false, tl, sz, style = ringStroke)
                drawArc(ringAccent.copy(alpha = 0.28f), 240f, 48f, false, tl, sz, style = ringStroke)
                drawArc(Mark85Blue.copy(alpha = 0.22f), 64f, 34f, false, tl, sz, style = ringStroke)
                drawArc(Mark85Blue.copy(alpha = 0.22f), 184f, 34f, false, tl, sz, style = ringStroke)
                drawArc(Mark85Blue.copy(alpha = 0.22f), 304f, 34f, false, tl, sz, style = ringStroke)
            }

            // Ultra-delicate center crosshair
            val tIn = baseRadius * 0.28f
            val tOut = baseRadius * 0.48f
            val tickAlpha = if (visibleItems.isNotEmpty()) 0.24f else 0.42f
            drawLine(ringAccent.copy(alpha = tickAlpha), Offset(reticleCenter.x - tOut, reticleCenter.y), Offset(reticleCenter.x - tIn, reticleCenter.y), 1.dp.toPx())
            drawLine(ringAccent.copy(alpha = tickAlpha), Offset(reticleCenter.x + tIn, reticleCenter.y), Offset(reticleCenter.x + tOut, reticleCenter.y), 1.dp.toPx())
            drawLine(ringAccent.copy(alpha = tickAlpha), Offset(reticleCenter.x, reticleCenter.y - tOut), Offset(reticleCenter.x, reticleCenter.y - tIn), 1.dp.toPx())
            drawLine(ringAccent.copy(alpha = tickAlpha), Offset(reticleCenter.x, reticleCenter.y + tIn), Offset(reticleCenter.x, reticleCenter.y + tOut), 1.dp.toPx())
            drawCircle(
                color = if (visibleItems.isNotEmpty() && hudOrangeHighlights) Mark85Orange.copy(alpha = 0.65f) else ringAccent.copy(alpha = 0.6f),
                radius = 2.dp.toPx(),
                center = reticleCenter
            )

            // Gentle horizontal sweep ONLY while idle-scanning with zero objects
            if (visibleItems.isEmpty()) {
                val scanY = h * scanLineProgress
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Transparent, ringAccent.copy(alpha = 0.08f), Color.Transparent),
                        startY = (scanY - 22.dp.toPx()).coerceAtLeast(0f),
                        endY = (scanY + 22.dp.toPx()).coerceAtMost(h)
                    ),
                    topLeft = Offset(0f, (scanY - 22.dp.toPx()).coerceAtLeast(0f)),
                    size = Size(w, 44.dp.toPx())
                )
                drawLine(
                    color = ringAccent.copy(alpha = 0.24f),
                    start = Offset(32.dp.toPx(), scanY),
                    end = Offset(w - 32.dp.toPx(), scanY),
                    strokeWidth = 0.9.dp.toPx()
                )
            }
        }

        // Subtle baseline tracking rail (only rendered when >= 1 real object is tracked)
        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
        val trackById = visibleItems.associateBy { it.first.trackId }
        val orderedLines = TrackingLineHelper.computeOrderedTrackingLines(
            items = visibleItems,
            viewWidth = w,
            viewHeight = h,
            baselineY = railBaselineY
        )

        if (orderedLines.isNotEmpty()) {
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, Mark85Cyan.copy(alpha = 0.34f), Mark85Blue.copy(alpha = 0.34f), Color.Transparent)
                ),
                start = Offset(w * 0.10f, railBaselineY),
                end = Offset(w * 0.90f, railBaselineY),
                strokeWidth = 1.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Pass 1: Separate, thin, crossing-free tracking line for EVERY detected object
        val lineGlowPx = 3.8.dp.toPx()
        val lineCorePx = 1.35.dp.toPx()

        for (line in orderedLines) {
            val pair = trackById[line.trackId] ?: continue
            val track = pair.first
            val tel = telemetryById[track.trackId]
            val isOverspeed = SpeedLimitSignDetector.isSpeedExceeded(
                measuredSpeedKmh = tel?.estimatedSpeedKmh,
                isSpeedAvailable = tel?.isSpeedAvailable == true,
                activeLimitKmh = activeSpeedLimitKmh
            )
            val isSelected = track.trackId == selectedTrackId
            val accentColor = when {
                isOverspeed -> AlertCrimson
                isSelected -> Mark85Cyan
                else -> ultraTrackingColor(track.category, track.label)
            }
            val lineAlpha = when {
                track.isCoasted -> 0.42f
                isSelected || isOverspeed -> 0.96f
                else -> 0.78f
            }
            val start = Offset(line.originX, line.originY)
            val end = Offset(line.targetX, line.targetY)

            drawLine(
                color = accentColor.copy(alpha = lineAlpha * 0.24f),
                start = start,
                end = end,
                strokeWidth = if (isSelected) lineGlowPx + 1.5.dp.toPx() else lineGlowPx,
                cap = StrokeCap.Round,
                pathEffect = if (track.isCoasted) dashEffect else null
            )
            drawLine(
                color = accentColor.copy(alpha = lineAlpha),
                start = start,
                end = end,
                strokeWidth = if (isSelected) lineCorePx + 0.6.dp.toPx() else lineCorePx,
                cap = StrokeCap.Round,
                pathEffect = if (track.isCoasted) dashEffect else null
            )
            // Small dedicated origin node on rail
            drawCircle(
                color = accentColor.copy(alpha = lineAlpha),
                radius = if (isSelected) 3.2.dp.toPx() else 2.2.dp.toPx(),
                center = start
            )
            // Crisp ground-contact / center endpoint anchor dot on object
            drawCircle(
                color = Color.Black.copy(alpha = 0.70f),
                radius = if (isSelected) 4.8.dp.toPx() else 3.6.dp.toPx(),
                center = end
            )
            drawCircle(
                color = accentColor.copy(alpha = lineAlpha),
                radius = if (isSelected) 3.2.dp.toPx() else 2.3.dp.toPx(),
                center = end
            )
        }

        // Pass 2: Thin, elegant tracking boxes & crisp corner brackets
        val borderWidth = 1.15.dp.toPx()
        val cornerStrokePx = 2.2.dp.toPx()
        val cornerShadowPx = 3.6.dp.toPx()

        for ((track, mapped) in visibleItems) {
            val left = mapped.left
            val top = mapped.top
            val right = mapped.right
            val bottom = mapped.bottom
            val boxW = mapped.width
            val boxH = mapped.height
            val tel = telemetryById[track.trackId]
            val isOverspeed = SpeedLimitSignDetector.isSpeedExceeded(
                measuredSpeedKmh = tel?.estimatedSpeedKmh,
                isSpeedAvailable = tel?.isSpeedAvailable == true,
                activeLimitKmh = activeSpeedLimitKmh
            )
            val isSelected = track.trackId == selectedTrackId
            val baseColor = when {
                isOverspeed -> AlertCrimson
                isSelected -> Mark85Cyan
                else -> ultraTrackingColor(track.category, track.label)
            }
            val borderAlpha = when {
                track.isCoasted -> 0.48f
                isSelected || isOverspeed -> 0.98f
                else -> 0.80f
            }
            val borderStyle = if (track.isCoasted) {
                Stroke(width = borderWidth, pathEffect = dashEffect)
            } else {
                Stroke(width = if (isSelected || isOverspeed) 1.8.dp.toPx() else borderWidth)
            }

            drawRect(
                color = baseColor.copy(alpha = if (isSelected) 0.11f else 0.03f),
                topLeft = Offset(left, top),
                size = Size(boxW, boxH)
            )
            drawRect(
                color = baseColor.copy(alpha = borderAlpha * 0.72f),
                topLeft = Offset(left, top),
                size = Size(boxW, boxH),
                style = borderStyle
            )

            val cornerLen = minOf(15.dp.toPx(), boxW * 0.26f, boxH * 0.26f)
            if (cornerLen >= 4f) {
                val shadowColor = Color.Black.copy(alpha = 0.55f)
                val bCol = baseColor.copy(alpha = borderAlpha)
                drawLine(shadowColor, Offset(left, top), Offset(left + cornerLen, top), cornerShadowPx, StrokeCap.Round)
                drawLine(shadowColor, Offset(left, top), Offset(left, top + cornerLen), cornerShadowPx, StrokeCap.Round)
                drawLine(shadowColor, Offset(right, top), Offset(right - cornerLen, top), cornerShadowPx, StrokeCap.Round)
                drawLine(shadowColor, Offset(right, top), Offset(right, top + cornerLen), cornerShadowPx, StrokeCap.Round)
                drawLine(shadowColor, Offset(left, bottom), Offset(left + cornerLen, bottom), cornerShadowPx, StrokeCap.Round)
                drawLine(shadowColor, Offset(left, bottom), Offset(left, bottom - cornerLen), cornerShadowPx, StrokeCap.Round)
                drawLine(shadowColor, Offset(right, bottom), Offset(right - cornerLen, bottom), cornerShadowPx, StrokeCap.Round)
                drawLine(shadowColor, Offset(right, bottom), Offset(right, bottom - cornerLen), cornerShadowPx, StrokeCap.Round)

                drawLine(bCol, Offset(left, top), Offset(left + cornerLen, top), cornerStrokePx, StrokeCap.Round)
                drawLine(bCol, Offset(left, top), Offset(left, top + cornerLen), cornerStrokePx, StrokeCap.Round)
                drawLine(bCol, Offset(right, top), Offset(right - cornerLen, top), cornerStrokePx, StrokeCap.Round)
                drawLine(bCol, Offset(right, top), Offset(right, top + cornerLen), cornerStrokePx, StrokeCap.Round)
                drawLine(bCol, Offset(left, bottom), Offset(left + cornerLen, bottom), cornerStrokePx, StrokeCap.Round)
                drawLine(bCol, Offset(left, bottom), Offset(left, bottom - cornerLen), cornerStrokePx, StrokeCap.Round)
                drawLine(bCol, Offset(right, bottom), Offset(right - cornerLen, bottom), cornerStrokePx, StrokeCap.Round)
                drawLine(bCol, Offset(right, bottom), Offset(right, bottom - cornerLen), cornerStrokePx, StrokeCap.Round)
            }
        }

        // Pass 3: LARGE individual moving-vehicle KM/H display above each road vehicle's box
        // (EST badge when calibrated & moving; CALIBRATE when uncalibrated; SPEED UNAVAILABLE when
        // acquiring/unavailable; NONE for pedestrians or stationary vehicles!)
        // PLUS minimal #ID LABEL tag cleanly aligned with every detected object.
        val speedNumStyle = TextStyle(
            color = TextPrimary,
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            letterSpacing = 0.2.sp
        )
        val speedUnitStyle = TextStyle(
            color = TextSecondary,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 9.sp,
            letterSpacing = 0.4.sp
        )
        val speedTagStyle = TextStyle(
            color = Mark85Cyan,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 7.5.sp,
            letterSpacing = 0.5.sp
        )
        val speedStatusStyle = TextStyle(
            color = Mark85OrangeBright,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 9.5.sp,
            letterSpacing = 0.5.sp
        )
        val idLabelStyle = TextStyle(
            color = TextPrimary,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 9.5.sp,
            letterSpacing = 0.35.sp
        )

        val occupiedLabels = mutableListOf<LabelPlacement>()
        val marginPx = 6.dp.toPx()
        val speedGapPx = 6.dp.toPx()
        val pillRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
        val tagRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())

        for ((track, mapped) in visibleItems) {
            val tel = telemetryById[track.trackId]
            val isOverspeed = SpeedLimitSignDetector.isSpeedExceeded(
                measuredSpeedKmh = tel?.estimatedSpeedKmh,
                isSpeedAvailable = tel?.isSpeedAvailable == true,
                activeLimitKmh = activeSpeedLimitKmh
            )
            val isSelected = track.trackId == selectedTrackId
            val accentColor = when {
                isOverspeed -> AlertCrimson
                isSelected -> Mark85Cyan
                else -> ultraTrackingColor(track.category, track.label)
            }
            val pillAlpha = if (track.isCoasted) 0.50f else 0.94f

            // 3A. Minimal tracking ID + label pill right inside/below top-left edge of box
            val badgeText = TrackingLineHelper.formatTrackBadge(track.trackId, track.label, track.category)
            val badgeMeasured = textMeasurer.measure(badgeText, style = idLabelStyle, maxLines = 1)
            val bPadH = 6.dp.toPx()
            val bPadV = 2.5.dp.toPx()
            val bW = badgeMeasured.size.width + bPadH * 2f
            val bH = badgeMeasured.size.height + bPadV * 2f
            val badgeLeft = mapped.left.coerceIn(marginPx, (w - bW - marginPx).coerceAtLeast(marginPx))
            val badgeTop = if (mapped.height >= bH + 14.dp.toPx()) {
                (mapped.bottom - bH - 3.dp.toPx()).coerceIn(safeTopPx + marginPx, (h - safeBottomPx - bH - marginPx).coerceAtLeast(safeTopPx + marginPx))
            } else {
                (mapped.bottom + 3.dp.toPx()).coerceIn(safeTopPx + marginPx, (h - safeBottomPx - bH - marginPx).coerceAtLeast(safeTopPx + marginPx))
            }
            val badgePlacement = LabelPlacement(badgeLeft, badgeTop, bW, bH, placedAbove = false)
            occupiedLabels += badgePlacement

            drawRoundRect(
                color = Mark85Glass.copy(alpha = 0.80f),
                topLeft = Offset(badgeLeft, badgeTop),
                size = Size(bW, bH),
                cornerRadius = tagRadius
            )
            drawRoundRect(
                color = accentColor.copy(alpha = pillAlpha * 0.85f),
                topLeft = Offset(badgeLeft, badgeTop),
                size = Size(bW, bH),
                cornerRadius = tagRadius,
                style = Stroke(width = 1.dp.toPx())
            )
            drawText(
                textLayoutResult = badgeMeasured,
                topLeft = Offset(badgeLeft + bPadH, badgeTop + bPadV)
            )

            // 3B. Large KM/H speed callout ABOVE road vehicles only (never pedestrians or stationary objects!)
            val speedCallout = TrackingLineHelper.resolveVehicleSpeedCallout(track, tel) ?: continue
            val isMoving = speedCallout.kind == VehicleSpeedCalloutKind.ESTIMATED_MOVING
            val speedAccent = when {
                isOverspeed -> AlertCrimson
                speedCallout.kind == VehicleSpeedCalloutKind.CALIBRATE_REQUIRED -> Mark85OrangeBright
                speedCallout.kind == VehicleSpeedCalloutKind.UNAVAILABLE -> TextSecondary
                else -> accentColor
            }

            if (isMoving) {
                val numM = textMeasurer.measure(speedCallout.primaryText, style = speedNumStyle.copy(color = if (isOverspeed) Color.White else TextPrimary), maxLines = 1)
                val unitM = textMeasurer.measure(speedCallout.unitText, style = speedUnitStyle.copy(color = if (isOverspeed) Color.White.copy(alpha = 0.9f) else speedAccent), maxLines = 1)
                val estM = textMeasurer.measure(speedCallout.badgeText, style = speedTagStyle.copy(color = if (isOverspeed) Color.White else Mark85Cyan), maxLines = 1)
                val sPadH = 9.dp.toPx()
                val sPadV = 4.dp.toPx()
                val innerGap = 5.dp.toPx()
                val rightColW = maxOf(unitM.size.width, estM.size.width)
                val pillW = numM.size.width + innerGap + rightColW + sPadH * 2f
                val pillH = maxOf(numM.size.height, unitM.size.height + estM.size.height) + sPadV * 2f

                val placement = CoordinateMapper.computeLabelPlacement(
                    box = mapped,
                    pillWidth = pillW,
                    pillHeight = pillH,
                    viewWidth = w,
                    viewHeight = h,
                    safeTopPx = safeTopPx,
                    safeBottomPx = safeBottomPx,
                    marginPx = marginPx,
                    gapPx = speedGapPx,
                    occupied = occupiedLabels
                )
                occupiedLabels += placement

                val link = TrackingLineHelper.computeSpeedCalloutLink(
                    trackId = track.trackId,
                    category = track.category,
                    rawLabel = track.label,
                    mappedBox = mapped,
                    pillPlacement = placement
                )
                if (link != null) {
                    drawLine(
                        color = speedAccent.copy(alpha = pillAlpha * 0.85f),
                        start = Offset(link.originX, link.originY),
                        end = Offset(link.targetX, link.targetY),
                        strokeWidth = 1.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                drawRoundRect(
                    color = if (isOverspeed) AlertCrimson.copy(alpha = 0.86f) else Mark85Glass.copy(alpha = 0.88f),
                    topLeft = Offset(placement.left, placement.top),
                    size = Size(pillW, pillH),
                    cornerRadius = pillRadius
                )
                drawRoundRect(
                    color = speedAccent.copy(alpha = pillAlpha),
                    topLeft = Offset(placement.left, placement.top),
                    size = Size(pillW, pillH),
                    cornerRadius = pillRadius,
                    style = Stroke(width = 1.3.dp.toPx())
                )
                val numY = placement.top + (pillH - numM.size.height) * 0.5f
                drawText(numM, topLeft = Offset(placement.left + sPadH, numY))
                val rx = placement.left + sPadH + numM.size.width + innerGap
                val stackH = estM.size.height + unitM.size.height
                val ry = placement.top + (pillH - stackH) * 0.5f
                drawText(estM, topLeft = Offset(rx, ry))
                drawText(unitM, topLeft = Offset(rx, ry + estM.size.height))
            } else {
                val statusColor = if (speedCallout.kind == VehicleSpeedCalloutKind.CALIBRATE_REQUIRED) Mark85OrangeBright else TextSecondary
                val stM = textMeasurer.measure(speedCallout.primaryText, style = speedStatusStyle.copy(color = statusColor), maxLines = 1)
                val sPadH = 8.dp.toPx()
                val sPadV = 3.5.dp.toPx()
                val pillW = stM.size.width + sPadH * 2f
                val pillH = stM.size.height + sPadV * 2f
                val placement = CoordinateMapper.computeLabelPlacement(
                    box = mapped,
                    pillWidth = pillW,
                    pillHeight = pillH,
                    viewWidth = w,
                    viewHeight = h,
                    safeTopPx = safeTopPx,
                    safeBottomPx = safeBottomPx,
                    marginPx = marginPx,
                    gapPx = speedGapPx,
                    occupied = occupiedLabels
                )
                occupiedLabels += placement

                drawRoundRect(
                    color = Mark85Glass.copy(alpha = 0.82f),
                    topLeft = Offset(placement.left, placement.top),
                    size = Size(pillW, pillH),
                    cornerRadius = tagRadius
                )
                drawRoundRect(
                    color = statusColor.copy(alpha = 0.72f),
                    topLeft = Offset(placement.left, placement.top),
                    size = Size(pillW, pillH),
                    cornerRadius = tagRadius,
                    style = Stroke(width = 1.dp.toPx())
                )
                drawText(stM, topLeft = Offset(placement.left + sPadH, placement.top + sPadV))
            }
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
