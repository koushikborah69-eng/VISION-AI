package com.visionai.smartcamera.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.FilterChip
import com.visionai.smartcamera.domain.model.HudMode
import com.visionai.smartcamera.domain.model.ModelStatus
import com.visionai.smartcamera.ui.components.VisionTopBar
import com.visionai.smartcamera.ui.theme.AlertCrimson
import com.visionai.smartcamera.ui.theme.HazardAmber
import com.visionai.smartcamera.ui.theme.HologramCyan
import com.visionai.smartcamera.ui.theme.NavySurface
import com.visionai.smartcamera.ui.theme.NeonMint
import com.visionai.smartcamera.ui.theme.ObsidianBlack
import com.visionai.smartcamera.ui.theme.TextPrimary
import com.visionai.smartcamera.ui.theme.TextSecondary
import com.visionai.smartcamera.ui.viewmodel.VisionViewModel

@Composable
fun ModelManagementScreen(
    viewModel: VisionViewModel,
    onBack: () -> Unit
) {
    val models by viewModel.installedModels.collectAsStateWithLifecycle()
    val modelStatus by viewModel.modelStatus.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanningEnabled.collectAsStateWithLifecycle()
    val benchmarkMs by viewModel.benchmarkResultMs.collectAsStateWithLifecycle()
    val benchmarkRunning by viewModel.benchmarkRunning.collectAsStateWithLifecycle()
    val previousModelId by viewModel.previousModelId.collectAsStateWithLifecycle()
    val perModeModels by viewModel.perModeModels.collectAsStateWithLifecycle()

    val importModelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importModel(uri)
        }
    }

    Scaffold(
        containerColor = ObsidianBlack,
        topBar = {
            VisionTopBar(
                title = "Model Management",
                subtitle = "On-Device LiteRT (.tflite)",
                onBack = onBack,
                actions = {
                    IconButton(
                        onClick = { viewModel.refreshAndLoadModels() },
                        modifier = Modifier.testTag("refresh_models_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh installed models", tint = HologramCyan)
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
                    .padding(16.dp)
                    .testTag("model_management_screen"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    val (statusTitle, statusDetail, accent) = when (val s = modelStatus) {
                        is ModelStatus.Ready -> Triple(
                            s.modelName.ifBlank { "LiteRT Runtime Active" },
                            "Version: ${s.modelVersion} • Accelerator: ${s.accelerator}\n" +
                                "Input: ${s.inputWidth}x${s.inputHeight} ${s.inputType} • " +
                                "Detection: ${if (isScanning) "Running" else "Paused"}",
                            NeonMint
                        )
                        ModelStatus.Loading -> Triple(
                            "Loading Model...",
                            "Initializing LiteRT CompiledModel runtime",
                            HazardAmber
                        )
                        ModelStatus.NotInstalled -> Triple(
                            "No Detection Model Installed",
                            "Import a compatible SSD MobileNet or EfficientDet-Lite (.tflite) model below. Detection stays disabled until a valid model is loaded.",
                            HazardAmber
                        )
                        is ModelStatus.Error -> Triple("Initialization Failed", s.message, AlertCrimson)
                    }

                    val detectionStatusLabel = when {
                        modelStatus is ModelStatus.Ready && isScanning -> "Detection Status: Active"
                        modelStatus is ModelStatus.Ready -> "Detection Status: Paused"
                        modelStatus is ModelStatus.Loading -> "Detection Status: Loading"
                        else -> "Detection Status: Unavailable"
                    }

                    Surface(
                        color = NavySurface,
                        shape = MaterialTheme.shapes.medium,
                        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.55f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Memory, contentDescription = null, tint = accent)
                                Spacer(Modifier.width(8.dp))
                                Text(statusTitle, style = MaterialTheme.typography.titleMedium, color = accent)
                            }
                            Text(statusDetail, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            Text(
                                text = detectionStatusLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (modelStatus is ModelStatus.Ready && isScanning) NeonMint else TextPrimary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (modelStatus is ModelStatus.Ready) {
                                    Button(
                                        onClick = { viewModel.toggleScanning(!isScanning) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isScanning) AlertCrimson else NeonMint,
                                            contentColor = ObsidianBlack
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("toggle_detection_button")
                                    ) {
                                        Icon(
                                            imageVector = if (isScanning) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                            contentDescription = null
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (isScanning) "Stop Detection" else "Start Detection")
                                    }
                                }
                                OutlinedButton(
                                    onClick = { importModelLauncher.launch(arrayOf("*/*")) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("import_tflite_button")
                                ) {
                                    Icon(Icons.Filled.AddCircleOutline, contentDescription = null, tint = HologramCyan)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Import .tflite", color = HologramCyan, maxLines = 1, softWrap = false)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { viewModel.benchmarkActiveModel() },
                                    enabled = modelStatus is ModelStatus.Ready && !benchmarkRunning,
                                    modifier = Modifier.weight(1f).testTag("benchmark_model_button")
                                ) {
                                    Text(
                                        text = when {
                                            benchmarkRunning -> "Running..."
                                            benchmarkMs != null -> "Bench: ${benchmarkMs} ms"
                                            else -> "Benchmark"
                                        },
                                        color = HologramCyan,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                OutlinedButton(
                                    onClick = { viewModel.rollbackToPreviousModel() },
                                    enabled = previousModelId != null,
                                    modifier = Modifier.weight(1f).testTag("rollback_model_button")
                                ) {
                                    Text("Rollback", color = HazardAmber, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }

                item {
                    Surface(color = NavySurface, shape = MaterialTheme.shapes.medium) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Compatible Model Contract", style = MaterialTheme.typography.titleSmall, color = HologramCyan)
                            Text(
                                "• Standard 4-tensor SSD MobileNet / EfficientDet-Lite (.tflite FlatBuffer with TFL3 header)\n" +
                                    "• Input: [1, 300, 300, 3] or [1, 320, 320, 3] RGB (UINT8, INT8, or FLOAT32)\n" +
                                    "• Outputs: boxes [1, N, 4], classes [1, N], scores [1, N], count [1]\n" +
                                    "• Built-in model: app/src/main/assets/models/efficientdet_lite0.tflite (COCO 90-label map)",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }

                if (models.isNotEmpty()) {
                    item {
                        Text("Installed Models (${models.size})", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    }
                    items(models, key = { it.id }) { model ->
                        Surface(
                            color = NavySurface,
                            shape = MaterialTheme.shapes.medium,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (model.isActive) NeonMint else HologramCyan.copy(alpha = 0.25f)
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(model.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                        Text(
                                            "${model.source} • ${model.version} • ${model.sizeBytes / 1024} KB",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                        Text(
                                            "${model.inputWidth}x${model.inputHeight} ${model.inputType} • " +
                                                "${model.outputCount} outputs • " +
                                                if (model.isValidFlatBuffer) "Valid TFL3" else "Invalid Header",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = HologramCyan
                                        )
                                        if (model.sha256.isNotBlank()) {
                                            Text(
                                                "SHA-256: ${model.sha256.take(16)}…${model.sha256.takeLast(8)} (Verified)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = NeonMint
                                            )
                                        }
                                    }
                                    if (model.isActive) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = "Active model", tint = NeonMint)
                                    } else {
                                        OutlinedButton(onClick = { viewModel.selectActiveModel(model) }) {
                                            Text("Activate", color = HologramCyan)
                                        }
                                    }
                                    if (!model.id.startsWith("asset:")) {
                                        IconButton(onClick = { viewModel.deleteModel(model) }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Delete model", tint = AlertCrimson)
                                        }
                                    }
                                }
                                // Per-mode .tflite slot assignment
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    HudMode.entries.forEach { mode ->
                                        val assigned = when (mode) {
                                            HudMode.DASHBOARD -> perModeModels.first == model.id
                                            HudMode.DASHCAM -> perModeModels.second == model.id
                                            HudMode.OCR_SCAN -> perModeModels.third == model.id
                                        }
                                        FilterChip(
                                            selected = assigned,
                                            onClick = {
                                                viewModel.assignModelForMode(mode, if (assigned) null else model.id)
                                            },
                                            label = {
                                                Text(
                                                    text = when (mode) {
                                                        HudMode.DASHBOARD -> "Dashboard"
                                                        HudMode.DASHCAM -> "Dashcam"
                                                        HudMode.OCR_SCAN -> "OCR"
                                                    },
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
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
