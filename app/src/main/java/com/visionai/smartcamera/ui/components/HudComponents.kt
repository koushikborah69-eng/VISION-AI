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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
import com.visionai.smartcamera.domain.model.ModelStatus
import com.visionai.smartcamera.domain.model.ObjectCategory
import com.visionai.smartcamera.domain.model.TrackedObject
import com.visionai.smartcamera.ui.theme.AlertCrimson
import com.visionai.smartcamera.ui.theme.DeepNavy
import com.visionai.smartcamera.ui.theme.ElectricBlue
import com.visionai.smartcamera.ui.theme.HazardAmber
import com.visionai.smartcamera.ui.theme.HologramCyan
import com.visionai.smartcamera.ui.theme.JetBrainsMonoFontFamily
import com.visionai.smartcamera.ui.theme.NavyOutline
import com.visionai.smartcamera.ui.theme.NavySurface
import com.visionai.smartcamera.ui.theme.NeonMint
import com.visionai.smartcamera.ui.theme.ObsidianBlack
import com.visionai.smartcamera.ui.theme.TextPrimary
import com.visionai.smartcamera.ui.theme.TextSecondary

@Composable
fun HolographicScannerOverlay(
    tracks: List<TrackedObject>,
    isScanning: Boolean,
    showHudGrid: Boolean,
    frameWidth: Int = 0,
    frameHeight: Int = 0,
    modifier: Modifier = Modifier
) {
    val textMeasurer: TextMeasurer = rememberTextMeasurer()
    val infiniteTransition = rememberInfiniteTransition(label = "hud_scan")
    val scanProgress by infiniteTransition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scan_line"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        if (showHudGrid) {
            val gridColor = HologramCyan.copy(alpha = 0.09f)
            drawLine(gridColor, Offset(w / 3f, 0f), Offset(w / 3f, h), strokeWidth = 1.dp.toPx())
            drawLine(gridColor, Offset(w * 2f / 3f, 0f), Offset(w * 2f / 3f, h), strokeWidth = 1.dp.toPx())
            drawLine(gridColor, Offset(0f, h / 3f), Offset(w, h / 3f), strokeWidth = 1.dp.toPx())
            drawLine(gridColor, Offset(0f, h * 2f / 3f), Offset(w, h * 2f / 3f), strokeWidth = 1.dp.toPx())
        }

        if (isScanning) {
            val scanY = h * scanProgress
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        HologramCyan.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    startY = (scanY - 36.dp.toPx()).coerceAtLeast(0f),
                    endY = (scanY + 36.dp.toPx()).coerceAtMost(h)
                ),
                topLeft = Offset(0f, (scanY - 36.dp.toPx()).coerceAtLeast(0f)),
                size = Size(w, 72.dp.toPx())
            )
            drawLine(
                color = HologramCyan.copy(alpha = 0.55f),
                start = Offset(16.dp.toPx(), scanY),
                end = Offset(w - 16.dp.toPx(), scanY),
                strokeWidth = 1.5.dp.toPx()
            )
        }

        val labelStyle = TextStyle(
            color = ObsidianBlack,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp
        )

        tracks.forEach { track ->
            val mapped = CoordinateMapper.mapFillCenterBox(
                box = track.boundingBox,
                frameWidth = frameWidth,
                frameHeight = frameHeight,
                viewWidth = w,
                viewHeight = h,
                mirrorHorizontally = false // Analysis bitmap is already mirrored for front camera
            )
            val left = mapped.left
            val top = mapped.top
            val right = mapped.right
            val bottom = mapped.bottom
            val boxW = (right - left).coerceAtLeast(12f)
            val boxH = (bottom - top).coerceAtLeast(12f)

            val boxColor = when {
                track.category.isVehicle -> ElectricBlue
                track.category == ObjectCategory.HUMAN -> NeonMint
                track.category == ObjectCategory.TRAFFIC_SIGN -> HazardAmber
                else -> HologramCyan
            }

            drawRect(
                color = boxColor.copy(alpha = 0.10f),
                topLeft = Offset(left, top),
                size = Size(boxW, boxH)
            )
            drawRect(
                color = boxColor.copy(alpha = 0.55f),
                topLeft = Offset(left, top),
                size = Size(boxW, boxH),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx())
            )

            // Corner HUD brackets
            val cornerLen = minOf(18.dp.toPx(), boxW * 0.25f, boxH * 0.25f)
            val strokePx = 3.dp.toPx()
            // Top-Left
            drawLine(boxColor, Offset(left, top), Offset(left + cornerLen, top), strokePx, StrokeCap.Round)
            drawLine(boxColor, Offset(left, top), Offset(left, top + cornerLen), strokePx, StrokeCap.Round)
            // Top-Right
            drawLine(boxColor, Offset(right, top), Offset(right - cornerLen, top), strokePx, StrokeCap.Round)
            drawLine(boxColor, Offset(right, top), Offset(right, top + cornerLen), strokePx, StrokeCap.Round)
            // Bottom-Left
            drawLine(boxColor, Offset(left, bottom), Offset(left + cornerLen, bottom), strokePx, StrokeCap.Round)
            drawLine(boxColor, Offset(left, bottom), Offset(left, bottom - cornerLen), strokePx, StrokeCap.Round)
            // Bottom-Right
            drawLine(boxColor, Offset(right, bottom), Offset(right - cornerLen, bottom), strokePx, StrokeCap.Round)
            drawLine(boxColor, Offset(right, bottom), Offset(right, bottom - cornerLen), strokePx, StrokeCap.Round)

            val pct = (track.confidence * 100).toInt()
            val caption = "#${track.trackId} ${track.label.uppercase()} $pct%"
            val measured = textMeasurer.measure(caption, style = labelStyle)
            val padH = 6.dp.toPx()
            val padV = 3.dp.toPx()
            val pillW = measured.size.width + padH * 2
            val pillH = measured.size.height + padV * 2
            val pillTop = (top - pillH - 2.dp.toPx()).coerceAtLeast(4.dp.toPx())
            val pillLeft = left.coerceIn(4.dp.toPx(), (w - pillW - 4.dp.toPx()).coerceAtLeast(4.dp.toPx()))

            drawRoundRect(
                color = boxColor,
                topLeft = Offset(pillLeft, pillTop),
                size = Size(pillW, pillH),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx(), 6.dp.toPx())
            )
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(pillLeft + padH, pillTop + padV)
            )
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
