package com.visionai.smartcamera.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.visionai.smartcamera.data.memory.MemorySettings
import com.visionai.smartcamera.data.memory.StorageUsageInfo
import com.visionai.smartcamera.data.memory.VisualMemoryRecord
import com.visionai.smartcamera.domain.logic.MemoryQueryResult
import com.visionai.smartcamera.ui.theme.AlertCrimson
import com.visionai.smartcamera.ui.theme.DeepNavy
import com.visionai.smartcamera.ui.theme.ElectricBlue
import com.visionai.smartcamera.ui.theme.HazardAmber
import com.visionai.smartcamera.ui.theme.HologramCyan
import com.visionai.smartcamera.ui.theme.NavySurface
import com.visionai.smartcamera.ui.theme.NeonMint
import com.visionai.smartcamera.ui.theme.ObsidianBlack
import com.visionai.smartcamera.ui.theme.TextPrimary
import com.visionai.smartcamera.ui.theme.TextSecondary
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal val QUICK_HINDI_MEMORY_QUERIES = listOf(
    "आज कैमरे ने क्या-क्या देखा?",
    "कल कौन-कौन सी चीजें पहचानी थीं?",
    "पिछले सप्ताह कितने लोग दिखाई दिए?",
    "मैंने पहले कितनी कारें देखी थीं?",
    "मुझे आज की सभी तस्वीरें दिखाओ।",
    "पिछले महीने की पूरी डिटेक्शन हिस्ट्री दिखाओ।"
)

internal fun formatMemoryDateTime(timestampMs: Long): String {
    val fmt = SimpleDateFormat("dd MMM yyyy, hh:mm:ss a", Locale.getDefault())
    return fmt.format(Date(timestampMs))
}

internal fun existingImageFile(path: String?): File? {
    if (path.isNullOrBlank()) return null
    val f = File(path)
    return f.takeIf { it.exists() && it.isFile && it.length() > 0L }
}

@Composable
internal fun MemoryImageThumb(
    imagePath: String?,
    thumbnailPath: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val file = existingImageFile(thumbnailPath) ?: existingImageFile(imagePath)
    if (file != null) {
        AsyncImage(
            model = file,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier.background(DeepNavy)
        )
    } else {
        Box(
            modifier = modifier.background(DeepNavy),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.BrokenImage,
                    contentDescription = "Image unavailable",
                    tint = TextSecondary,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "No file",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun MemoryAskAiCard(
    queryText: String,
    onQueryChange: (String) -> Unit,
    isListening: Boolean,
    queryResult: MemoryQueryResult?,
    onAskClick: (String) -> Unit,
    onVoiceClick: () -> Unit,
    onClearClick: () -> Unit,
    onSpeakAnswer: (String) -> Unit
) {
    val fontScale = LocalDensity.current.fontScale
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = NavySurface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, HologramCyan.copy(alpha = 0.45f))
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            val stackButtons = maxWidth < 330.dp || fontScale > 1.15f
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
                        imageVector = Icons.Filled.Psychology,
                        contentDescription = null,
                        tint = HologramCyan
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Ask AI About Past Detections",
                            style = MaterialTheme.typography.titleMedium,
                            color = HologramCyan,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Answers come strictly from local Room memory",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                    IconButton(
                        onClick = onVoiceClick,
                        modifier = Modifier.testTag("memory_voice_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = "Ask in Hindi by voice",
                            tint = if (isListening) AlertCrimson else HologramCyan
                        )
                    }
                }

                OutlinedTextField(
                    value = queryText,
                    onValueChange = onQueryChange,
                    label = { Text("Hindi / Hinglish / English question") },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("memory_query_input")
                )

                if (stackButtons) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onAskClick(queryText) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = HologramCyan,
                                contentColor = ObsidianBlack
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("memory_ask_button")
                        ) {
                            Text(
                                text = "Ask AI",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (queryResult != null || queryText.isNotBlank()) {
                            OutlinedButton(
                                onClick = onClearClick,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("memory_clear_query_button")
                            ) {
                                Text("Clear", color = HologramCyan, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { onAskClick(queryText) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = HologramCyan,
                                contentColor = ObsidianBlack
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("memory_ask_button")
                        ) {
                            Text(
                                text = "Ask AI",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (queryResult != null || queryText.isNotBlank()) {
                            OutlinedButton(
                                onClick = onClearClick,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("memory_clear_query_button")
                            ) {
                                Text("Clear", color = HologramCyan, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }

                Text(
                    text = "Quick Hindi Questions:",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QUICK_HINDI_MEMORY_QUERIES.forEachIndexed { idx, prompt ->
                        FilterChip(
                            selected = queryText.trim() == prompt,
                            onClick = {
                                onQueryChange(prompt)
                                onAskClick(prompt)
                            },
                            label = {
                                Text(
                                    text = prompt,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = HologramCyan.copy(alpha = 0.22f),
                                selectedLabelColor = HologramCyan,
                                labelColor = TextPrimary
                            ),
                            modifier = Modifier.testTag("memory_quick_query_$idx")
                        )
                    }
                }

                if (queryResult != null) {
                    Surface(
                        color = DeepNavy,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, NeonMint.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("memory_answer_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "${queryResult.matchedRecords.size} records • ${queryResult.totalObjectCount} objects • ${queryResult.matchedImageRecords.size} images",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NeonMint,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onSpeakAnswer(queryResult.answerText) },
                                    modifier = Modifier.testTag("memory_speak_answer_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.RecordVoiceOver,
                                        contentDescription = "Speak answer aloud",
                                        tint = HologramCyan
                                    )
                                }
                            }
                            Text(
                                text = queryResult.answerText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MemoryManagementCard(
    storageUsage: StorageUsageInfo,
    memorySettings: MemorySettings,
    isBusy: Boolean,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onToggleSaveMemory: (Boolean) -> Unit,
    onToggleAutoCleanup: (Boolean) -> Unit,
    onSelectCleanupDays: (Int) -> Unit,
    onRunCleanupNow: () -> Unit
) {
    val fontScale = LocalDensity.current.fontScale
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = NavySurface,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.35f))
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            val stackButtons = maxWidth < 330.dp || fontScale > 1.15f
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Storage, contentDescription = null, tint = ElectricBlue)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Local Storage & Backup",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Stored privately on device • No cloud upload",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                    Text(
                        text = storageUsage.formattedTotal(),
                        style = MaterialTheme.typography.labelLarge,
                        color = HologramCyan,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Surface(
                    color = DeepNavy,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Records: ${storageUsage.recordCount}  •  Image files: ${storageUsage.imageFileCount}",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Photos: ${StorageUsageInfo.formatBytes(storageUsage.imagesBytes)}  •  " +
                                "Thumbs: ${StorageUsageInfo.formatBytes(storageUsage.thumbnailsBytes)}  •  " +
                                "DB: ${StorageUsageInfo.formatBytes(storageUsage.databaseBytes)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }

                if (stackButtons) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onExportBackup,
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("memory_export_backup_button")
                        ) {
                            Icon(Icons.Filled.Backup, contentDescription = null, tint = HologramCyan, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export Backup", color = HologramCyan, maxLines = 1, softWrap = false)
                        }
                        OutlinedButton(
                            onClick = onImportBackup,
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("memory_import_backup_button")
                        ) {
                            Icon(Icons.Filled.Restore, contentDescription = null, tint = NeonMint, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Import Backup", color = NeonMint, maxLines = 1, softWrap = false)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onExportBackup,
                            enabled = !isBusy,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("memory_export_backup_button")
                        ) {
                            Icon(Icons.Filled.Backup, contentDescription = null, tint = HologramCyan, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export", color = HologramCyan, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onImportBackup,
                            enabled = !isBusy,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("memory_import_backup_button")
                        ) {
                            Icon(Icons.Filled.Restore, contentDescription = null, tint = NeonMint, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Import", color = NeonMint, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Save Detections Automatically", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        Text("Meaningful events only (skips duplicates)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    Switch(
                        checked = memorySettings.saveMemoryEnabled,
                        onCheckedChange = onToggleSaveMemory,
                        modifier = Modifier.testTag("memory_save_toggle")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Cleanup Old Records", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        Text(
                            text = if (memorySettings.autoCleanupEnabled) {
                                "Enabled: removes records older than ${memorySettings.autoCleanupDays} days"
                            } else {
                                "Disabled by default (keeps all history)"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (memorySettings.autoCleanupEnabled) HazardAmber else TextSecondary
                        )
                    }
                    Switch(
                        checked = memorySettings.autoCleanupEnabled,
                        onCheckedChange = onToggleAutoCleanup,
                        modifier = Modifier.testTag("memory_autocleanup_toggle")
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(7, 14, 30, 90).forEach { days ->
                        FilterChip(
                            selected = memorySettings.autoCleanupDays == days,
                            onClick = { onSelectCleanupDays(days) },
                            label = { Text("${days}d", maxLines = 1, softWrap = false) }
                        )
                    }
                    TextButton(
                        onClick = onRunCleanupNow,
                        enabled = !isBusy,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("memory_cleanup_now_button")
                    ) {
                        Icon(Icons.Filled.CleaningServices, contentDescription = null, tint = HazardAmber, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clean Now", color = HazardAmber, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
internal fun FullScreenMemoryViewerDialog(
    record: VisualMemoryRecord,
    onDismiss: () -> Unit,
    onFindAllOfObject: (String) -> Unit,
    onSpeakAnnouncement: (String) -> Unit,
    onDelete: (Long) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBlack),
            color = ObsidianBlack
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = record.objectName.uppercase(),
                            style = MaterialTheme.typography.titleLarge,
                            color = HologramCyan
                        )
                        Text(
                            text = formatMemoryDateTime(record.timestampMs),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("memory_viewer_close_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close viewer", tint = TextPrimary)
                    }
                }

                val fullFile = existingImageFile(record.imagePath) ?: existingImageFile(record.thumbnailPath)
                if (fullFile != null) {
                    AsyncImage(
                        model = fullFile,
                        contentDescription = "Full snapshot of ${record.objectName}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 240.dp, max = 460.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(DeepNavy)
                    )
                } else {
                    Surface(
                        color = DeepNavy,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, HazardAmber.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Filled.BrokenImage, contentDescription = null, tint = HazardAmber, modifier = Modifier.size(40.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Saved image file is missing or deleted.", color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                Surface(
                    color = NavySurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, HologramCyan.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Category: ${record.category}  •  Count: ${record.objectCount}  •  Confidence: ${(record.confidence * 100).toInt()}%",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Session: ${record.sessionLabel}  •  Mode: ${record.sourceMode}" +
                                if (record.isBackupImport) "  •  Restored Backup" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        if (record.voiceAnnouncement.isNotBlank()) {
                            Text(
                                text = "Voice: \"${record.voiceAnnouncement}\"",
                                style = MaterialTheme.typography.bodySmall,
                                color = NeonMint
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onFindAllOfObject(record.objectName) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("memory_viewer_find_all_button")
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = HologramCyan, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("All ${record.objectName}", color = HologramCyan, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (record.voiceAnnouncement.isNotBlank()) {
                        IconButton(
                            onClick = { onSpeakAnnouncement(record.voiceAnnouncement) },
                            modifier = Modifier.testTag("memory_viewer_speak_button")
                        ) {
                            Icon(Icons.Filled.RecordVoiceOver, contentDescription = "Speak announcement", tint = NeonMint)
                        }
                    }
                    IconButton(
                        onClick = { onDelete(record.id) },
                        modifier = Modifier.testTag("memory_viewer_delete_button")
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete record", tint = AlertCrimson)
                    }
                }
            }
        }
    }
}
