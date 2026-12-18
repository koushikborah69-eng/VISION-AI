package com.visionai.smartcamera.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
    onOpenModels: () -> Unit
) {
    val scene by viewModel.sceneAnalysis.collectAsStateWithLifecycle()
    val tracks by viewModel.trackedObjects.collectAsStateWithLifecycle()
    val modelStatus by viewModel.modelStatus.collectAsStateWithLifecycle()
    val cloudMessage by viewModel.cloudAiMessage.collectAsStateWithLifecycle()
    var questionText by remember { mutableStateOf("") }

    Scaffold(
        containerColor = ObsidianBlack,
        topBar = {
            VisionTopBar(
                title = "AI Detection Dashboard",
                subtitle = scene.environment.displayLabel,
                onBack = onBack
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
                    .padding(16.dp)
                    .testTag("detection_dashboard_screen"),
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
                        color = NavySurface,
                        shape = MaterialTheme.shapes.medium,
                        border = androidx.compose.foundation.BorderStroke(1.dp, HologramCyan.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Scene Understanding",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = HologramCyan
                                )
                                Button(
                                    onClick = { viewModel.announceSceneInHindi() },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = HologramCyan,
                                        contentColor = ObsidianBlack
                                    ),
                                    modifier = Modifier.testTag("speak_hindi_scene_button")
                                ) {
                                    Icon(Icons.Filled.RecordVoiceOver, contentDescription = null)
                                    Spacer(Modifier.padding(4.dp))
                                    Text("Hindi Summary")
                                }
                            }
                            Text(
                                text = "Environment: ${scene.environment.displayLabel}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                            if (scene.spatialRelationships.isNotEmpty()) {
                                Text(
                                    text = "Spatial Relations:",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextSecondary
                                )
                                scene.spatialRelationships.forEach { rel ->
                                    Text("• $rel", style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                }
                            }
                            if (scene.activityHypotheses.isNotEmpty()) {
                                Text(
                                    text = "Observed Activity:",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextSecondary
                                )
                                scene.activityHypotheses.forEach { act ->
                                    Text("• $act", style = MaterialTheme.typography.bodySmall, color = NeonMint)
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
                            color = DeepNavy,
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, HologramCyan.copy(alpha = 0.25f))
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "#${track.trackId} ${track.label.uppercase()} (${track.category.displayName})",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "${(track.confidence * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = HologramCyan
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
                        color = NavySurface,
                        shape = MaterialTheme.shapes.medium,
                        border = androidx.compose.foundation.BorderStroke(1.dp, HazardAmber.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.CloudOff, contentDescription = null, tint = HazardAmber)
                                Text(
                                    text = "Optional Cloud AI Scene Q&A",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("cloud_question_input")
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = { viewModel.requestCloudSceneDescription() },
                                    modifier = Modifier.testTag("cloud_describe_button")
                                ) {
                                    Text("Cloud Describe", color = HologramCyan)
                                }
                                Button(
                                    onClick = { viewModel.askCloudQuestion(questionText) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ElectricBlue,
                                        contentColor = TextPrimary
                                    ),
                                    modifier = Modifier.testTag("cloud_ask_button")
                                ) {
                                    Text("Ask Cloud AI")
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
private fun SummaryStatCard(
    title: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = NavySurface,
        shape = MaterialTheme.shapes.medium,
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = title, tint = accent)
            Text(value, style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
            Text(title, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        }
    }
}
