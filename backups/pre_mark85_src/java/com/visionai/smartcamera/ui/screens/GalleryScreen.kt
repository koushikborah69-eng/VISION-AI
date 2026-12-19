package com.visionai.smartcamera.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.visionai.smartcamera.domain.model.CapturedMediaItem
import com.visionai.smartcamera.ui.components.VisionTopBar
import com.visionai.smartcamera.ui.theme.AlertCrimson
import com.visionai.smartcamera.ui.theme.DeepNavy
import com.visionai.smartcamera.ui.theme.HologramCyan
import com.visionai.smartcamera.ui.theme.NavySurface
import com.visionai.smartcamera.ui.theme.ObsidianBlack
import com.visionai.smartcamera.ui.theme.TextPrimary
import com.visionai.smartcamera.ui.theme.TextSecondary
import com.visionai.smartcamera.ui.viewmodel.VisionViewModel

@Composable
fun GalleryScreen(
    viewModel: VisionViewModel,
    onBack: () -> Unit,
    onOpenOcrWithImage: (Uri) -> Unit
) {
    val context = LocalContext.current
    val mediaItems by viewModel.mediaItems.collectAsStateWithLifecycle()
    var selectedItem by remember { mutableStateOf<CapturedMediaItem?>(null) }

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onOpenOcrWithImage(uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshGallery()
    }

    Scaffold(
        containerColor = ObsidianBlack,
        topBar = {
            VisionTopBar(
                title = "VISION Gallery",
                subtitle = "${mediaItems.size} captured item(s)",
                onBack = onBack,
                actions = {
                    IconButton(
                        onClick = {
                            pickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.testTag("gallery_pick_external_button")
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = "Pick device photo for OCR", tint = HologramCyan)
                    }
                }
            )
        }
    ) { innerPadding ->
        if (mediaItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp)
                    .testTag("gallery_empty_state"),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PhotoLibrary,
                        contentDescription = null,
                        tint = HologramCyan,
                        modifier = Modifier.size(54.dp)
                    )
                    Text("No Captured Media Yet", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    Text(
                        "Photos and dashcam videos captured with VISION AI are saved via MediaStore and appear here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    OutlinedButton(
                        onClick = {
                            pickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    ) {
                        Text("Pick Device Photo for OCR", color = HologramCyan)
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 148.dp),
                contentPadding = PaddingValues(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .testTag("gallery_grid")
            ) {
                items(mediaItems, key = { it.uriString }) { item ->
                    Surface(
                        color = NavySurface,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, HologramCyan.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                            .clickable { selectedItem = item }
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            AsyncImage(
                                model = item.uriString,
                                contentDescription = item.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (item.isVideo) {
                                Icon(
                                    imageVector = Icons.Filled.PlayCircle,
                                    contentDescription = "Video",
                                    tint = HologramCyan,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(40.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .background(ObsidianBlack.copy(alpha = 0.72f))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = item.displayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    selectedItem?.let { item ->
        AlertDialog(
            onDismissRequest = { selectedItem = null },
            containerColor = DeepNavy,
            title = { Text(item.displayName, color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AsyncImage(
                        model = item.uriString,
                        contentDescription = item.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ObsidianBlack)
                    )
                    Text(
                        text = if (item.isVideo) "Video Recording • ${item.sizeBytes / 1024} KB"
                        else "Captured Image • ${item.sizeBytes / 1024} KB",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val intent = viewModel.createShareMediaIntent(item)
                                context.startActivity(Intent.createChooser(intent, "Share media"))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, tint = HologramCyan)
                            Spacer(Modifier.width(4.dp))
                            Text("Share", color = HologramCyan)
                        }
                        if (!item.isVideo) {
                            Button(
                                onClick = {
                                    selectedItem = null
                                    onOpenOcrWithImage(Uri.parse(item.uriString))
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = HologramCyan, contentColor = ObsidianBlack),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.DocumentScanner, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("OCR")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteMediaItem(item)
                        selectedItem = null
                    }
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null, tint = AlertCrimson)
                    Spacer(Modifier.width(4.dp))
                    Text("Delete", color = AlertCrimson)
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedItem = null }) {
                    Text("Close", color = TextSecondary)
                }
            }
        )
    }
}
