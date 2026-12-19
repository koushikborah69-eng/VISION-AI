package com.visionai.smartcamera.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.visionai.smartcamera.R
import com.visionai.smartcamera.ui.components.MissingModelBanner
import com.visionai.smartcamera.ui.components.VisionTopBar
import com.visionai.smartcamera.ui.theme.DeepNavy
import com.visionai.smartcamera.ui.theme.ElectricBlue
import com.visionai.smartcamera.ui.theme.HazardAmber
import com.visionai.smartcamera.ui.theme.HologramCyan
import com.visionai.smartcamera.ui.theme.NavySurface
import com.visionai.smartcamera.ui.theme.NeonMint
import com.visionai.smartcamera.ui.theme.ObsidianBlack
import com.visionai.smartcamera.ui.theme.TextPrimary
import com.visionai.smartcamera.ui.theme.TextSecondary
import com.visionai.smartcamera.ui.viewmodel.VisionViewModel

@Composable
fun DetectionDashboardScreen(
    viewModel: VisionViewModel,
    onBack: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenMemory: () -> Unit
) {
    val scene by viewModel.sceneAnalysis.collectAsStateWithLifecycle()
    val tracks by viewModel.trackedObjects.collectAsStateWithLifecycle()
    val modelStatus by viewModel.modelStatus.collectAsStateWithLifecycle()
    val cloudMessage by viewModel.cloudAiMessage.collectAsStateWithLifecycle()
    val fontScale = LocalDensity.current.fontScale
    var questionText by remember { mutableStateOf("") }

    Scaffold(
        containerColor = ObsidianBlack,
        topBar = {
            VisionTopBar(
                title = "AI Detection Dashboard",
                subtitle = scene.environment.displayLabel,
                onBack = onBack,
                actions = {
                    IconButton(
                        onClick = onOpenMemory,
                        modifier = Modifier.testTag("dashboard_memory_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.History,
                            contentDescription = "Open visual memory",
                            tint = HologramCyan
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 620.dp)
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .testTag("detection_dashboard_screen"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    MissingModelBanner(
                        modelStatus = modelStatus,
                        onOpenModelManager = onOpenModels
                    )
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SummaryStatCard(
                            title = "People",
                            value = if (scene.isModelActive) scene.peopleCount.toString() else "--",
                            icon = Icons.Filled.People,
                            accent = NeonMint,
                            modifier = Modifier.weight(1f)
                        )
                        SummaryStatCard(
                            title = "Vehicles",
                            value = if (scene.isModelActive) scene.vehicleCount.toString() else "--",
                            icon = Icons.Filled.Visibility,
                            accent = ElectricBlue,
                            modifier = Modifier.weight(1f)
                        )
                        SummaryStatCard(
                            title = "Tracked",
                            value = if (scene.isModelActive) scene.totalObjects.toString() else "--",
                            icon = Icons.Filled.Psychology,
                            accent = HologramCyan,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = NavySurface,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, HologramCyan.copy(alpha = 0.35f))
                    ) {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            val showSideBySideHeader = maxWidth >= 380.dp && fontScale <= 1.15f

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (showSideBySideHeader) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Scene Understanding",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = HologramCyan,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        HindiSummaryButton(
                                            onClick = { viewModel.announceSceneInHindi() },
                                            modifier = Modifier.widthIn(min = 160.dp)
                                        )
                                    }
                                } else {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "Scene Understanding",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = HologramCyan,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        HindiSummaryButton(
                                            onClick = { viewModel.announceSceneInHindi() },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }

                                Text(
                                    text = "Environment: ${scene.environment.displayLabel}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary,
                                    lineHeight = MaterialTheme.typography.bodyMedium.lineHeight
                                )

                                if (scene.spatialRelationships.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "Spatial Relations:",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = TextSecondary
                                        )
                                        scene.spatialRelationships.forEach { rel ->
                                            Text(
                                                text = "• $rel",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextPrimary
                                            )
                                        }
                                    }
                                }

                                if (scene.activityHypotheses.isNotEmpty()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            text = "Observed Activity:",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = TextSecondary
                                        )
                                        scene.activityHypotheses.forEach { act ->
                                            Text(
                                                text = "• $act",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = NeonMint
                                            )
                                        }
                                    }
                                }

                                if (scene.isModelActive && tracks.isEmpty()) {
                                    Text(
                                        text = "No objects currently above confidence threshold.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                if (tracks.isNotEmpty()) {
                    item {
                        Text(
                            text = "Live Tracked Objects",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                    items(tracks, key = { it.trackId }) { track ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = DeepNavy,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, HologramCyan.copy(alpha = 0.25f))
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "#${track.trackId} ${track.label.uppercase()} (${track.category.displayName})",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${(track.confidence * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = HologramCyan,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { track.confidence.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = HologramCyan,
                                    trackColor = NavySurface
                                )
                            }
                        }
                    }
                }

                // Optional Cloud AI Section (Disabled notice when Firebase not configured)
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = NavySurface,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, HazardAmber.copy(alpha = 0.4f))
                    ) {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            val stackCloudButtons = maxWidth < 320.dp || fontScale > 1.15f

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CloudOff,
                                        contentDescription = null,
                                        tint = HazardAmber
                                    )
                                    Text(
                                        text = "Optional Cloud AI Scene Q&A",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Text(
                                    text = cloudMessage ?: stringResource(R.string.cloud_ai_disabled_notice),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                OutlinedTextField(
                                    value = questionText,
                                    onValueChange = { questionText = it },
                                    label = { Text("Ask about current scene") },
                                    singleLine = false,
                                    maxLines = 3,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("cloud_question_input")
                                )
                                if (stackCloudButtons) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CloudDescribeButton(
                                            onClick = { viewModel.requestCloudSceneDescription() },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        AskCloudAiButton(
                                            onClick = { viewModel.askCloudQuestion(questionText) },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CloudDescribeButton(
                                            onClick = { viewModel.requestCloudSceneDescription() },
                                            modifier = Modifier.weight(1f)
                                        )
                                        AskCloudAiButton(
                                            onClick = { viewModel.askCloudQuestion(questionText) },
                                            modifier = Modifier.weight(1f)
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
}

@Composable
private fun HindiSummaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = HologramCyan,
            contentColor = ObsidianBlack
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag("speak_hindi_scene_button")
    ) {
        Icon(
            imageVector = Icons.Filled.RecordVoiceOver,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "Hindi Summary",
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CloudDescribeButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag("cloud_describe_button")
    ) {
        Text(
            text = "Cloud Describe",
            color = HologramCyan,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AskCloudAiButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(
            containerColor = ElectricBlue,
            contentColor = TextPrimary
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag("cloud_ask_button")
    ) {
        Text(
            text = "Ask Cloud AI",
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SummaryStatCard(
    title: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = NavySurface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = title, tint = accent)
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
