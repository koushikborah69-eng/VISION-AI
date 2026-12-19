package com.visionai.smartcamera.ui.screens

import android.content.ClipData
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.visionai.smartcamera.domain.model.OcrScriptFilter
import com.visionai.smartcamera.ui.components.VisionTopBar
import com.visionai.smartcamera.ui.theme.DeepNavy
import com.visionai.smartcamera.ui.theme.HologramCyan
import com.visionai.smartcamera.ui.theme.NavySurface
import com.visionai.smartcamera.ui.theme.ObsidianBlack
import com.visionai.smartcamera.ui.theme.TextPrimary
import com.visionai.smartcamera.ui.theme.TextSecondary
import com.visionai.smartcamera.ui.viewmodel.VisionViewModel
import kotlinx.coroutines.launch

@Composable
fun OcrScannerScreen(
    viewModel: VisionViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val uiScope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val ocrResult by viewModel.ocrResult.collectAsStateWithLifecycle()
    val scriptFilter by viewModel.ocrScriptFilter.collectAsStateWithLifecycle()
    val isBusy by viewModel.ocrBusy.collectAsStateWithLifecycle()
    val liveMode by viewModel.ocrLiveMode.collectAsStateWithLifecycle()

    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.scanPhotoUriOcr(uri)
        }
    }

    DisposableEffect(lifecycleOwner, previewViewRef) {
        val pv = previewViewRef
        if (pv != null) {
            viewModel.bindCamera(lifecycleOwner, pv, useBackCamera = true)
        }
        onDispose {
            viewModel.toggleLiveOcr(false)
            viewModel.unbindCamera()
        }
    }

    Scaffold(
        containerColor = ObsidianBlack,
        topBar = {
            VisionTopBar(
                title = "OCR Text Scanner",
                subtitle = "Offline ML Kit (Hindi + English)",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .testTag("ocr_scanner_screen")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.9f)
                    .background(ObsidianBlack)
            ) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                        }.also { pv ->
                            previewViewRef = pv
                            viewModel.bindCamera(lifecycleOwner, pv, useBackCamera = true)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )

                Surface(
                    color = DeepNavy.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Live Frame OCR", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                        Switch(
                            checked = liveMode,
                            onCheckedChange = { viewModel.toggleLiveOcr(it) },
                            modifier = Modifier.testTag("ocr_live_switch")
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1.1f)
                    .background(DeepNavy)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OcrScriptFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = scriptFilter == filter,
                            onClick = { viewModel.setOcrScriptFilter(filter) },
                            label = { Text(filter.displayName) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { viewModel.scanLatestFrameOcr() },
                        colors = ButtonDefaults.buttonColors(containerColor = HologramCyan, contentColor = ObsidianBlack),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ocr_scan_now_button")
                    ) {
                        Icon(Icons.Filled.DocumentScanner, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Scan Frame")
                    }

                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ocr_pick_photo_button")
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = HologramCyan)
                        Spacer(Modifier.width(6.dp))
                        Text("Pick Photo", color = HologramCyan)
                    }
                }

                if (isBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = HologramCyan)
                }

                Surface(
                    color = NavySurface,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Extracted Text", style = MaterialTheme.typography.titleMedium, color = HologramCyan)
                            Row {
                                IconButton(
                                    onClick = {
                                        val txt = ocrResult?.fullText.orEmpty()
                                        if (txt.isNotBlank()) {
                                            uiScope.launch {
                                                clipboard.setClipEntry(
                                                    ClipEntry(ClipData.newPlainText("VISION AI OCR", txt))
                                                )
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("ocr_copy_button")
                                ) {
                                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy text", tint = TextPrimary)
                                }
                                IconButton(
                                    onClick = {
                                        val txt = ocrResult?.fullText.orEmpty()
                                        if (txt.isNotBlank()) {
                                            context.startActivity(
                                                android.content.Intent.createChooser(
                                                    viewModel.createShareTextIntent(txt),
                                                    "Share extracted text"
                                                )
                                            )
                                        }
                                    },
                                    modifier = Modifier.testTag("ocr_share_button")
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = "Share text", tint = TextPrimary)
                                }
                                IconButton(
                                    onClick = { viewModel.speakOcrResult() },
                                    modifier = Modifier.testTag("ocr_speak_button")
                                ) {
                                    Icon(Icons.Filled.RecordVoiceOver, contentDescription = "Read text aloud", tint = HologramCyan)
                                }
                            }
                        }

                        val scrollState = rememberScrollState()
                        Text(
                            text = ocrResult?.fullText?.takeIf { it.isNotBlank() }
                                ?: "Point camera at Hindi or English text and tap 'Scan Frame', or pick a photo.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (ocrResult?.fullText.isNullOrBlank()) TextSecondary else TextPrimary,
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(scrollState)
                        )
                    }
                }
            }
        }
    }
}
