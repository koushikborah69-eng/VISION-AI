package com.visionai.smartcamera.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.visionai.smartcamera.data.memory.VisualMemoryRecord
import com.visionai.smartcamera.domain.logic.MemoryQueryEngine
import com.visionai.smartcamera.domain.logic.MemoryTimePeriod
import com.visionai.smartcamera.ui.components.VisionTopBar
import com.visionai.smartcamera.ui.theme.AlertCrimson
import com.visionai.smartcamera.ui.theme.DeepNavy
import com.visionai.smartcamera.ui.theme.ElectricBlue
import com.visionai.smartcamera.ui.theme.HologramCyan
import com.visionai.smartcamera.ui.theme.NavySurface
import com.visionai.smartcamera.ui.theme.NeonMint
import com.visionai.smartcamera.ui.theme.ObsidianBlack
import com.visionai.smartcamera.ui.theme.TextPrimary
import com.visionai.smartcamera.ui.theme.TextSecondary
import com.visionai.smartcamera.ui.viewmodel.VisionViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun VisualMemoryScreen(
    viewModel: VisionViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val allRecords by viewModel.memoryRecords.collectAsStateWithLifecycle()
    val memorySettings by viewModel.memorySettings.collectAsStateWithLifecycle()
    val queryResult by viewModel.memoryQueryResult.collectAsStateWithLifecycle()
    val storageUsage by viewModel.storageUsage.collectAsStateWithLifecycle()
    val memoryBusy by viewModel.memoryBusy.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val statusToast by viewModel.statusToast.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusToast) {
        statusToast?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearToast()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshStorageUsage()
    }

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) viewModel.startMemoryVoiceQuery()
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) viewModel.exportMemoryBackup(uri)
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importMemoryBackup(uri)
    }

    var queryText by remember { mutableStateOf("") }
    var searchText by remember { mutableStateOf("") }
    var selectedPeriod by remember { mutableStateOf(MemoryTimePeriod.ALL) }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var selectedSessionId by remember { mutableStateOf<String?>(null) }
    var selectedObjectFilter by remember { mutableStateOf<String?>(null) }
    var minConfidence by remember { mutableFloatStateOf(0f) }
    var imagesOnly by remember { mutableStateOf(false) }
    var oldestFirst by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var viewerRecord by remember { mutableStateOf<VisualMemoryRecord?>(null) }

    val availableCategories by remember(allRecords) {
        derivedStateOf { allRecords.map { it.category }.distinct().sorted() }
    }
    val availableSessions by remember(allRecords) {
        derivedStateOf {
            allRecords.distinctBy { it.sessionId }.map { it.sessionId to it.sessionLabel }
        }
    }

    val displayedRecords by remember(
        allRecords,
        queryResult,
        searchText,
        selectedPeriod,
        selectedCategory,
        selectedSessionId,
        selectedObjectFilter,
        minConfidence,
        imagesOnly,
        oldestFirst
    ) {
        derivedStateOf {
            val base = queryResult?.matchedRecords ?: allRecords
            val (startMs, endMs) = MemoryQueryEngine.computeTimeBounds(
                selectedPeriod,
                System.currentTimeMillis()
            )
            val needle = searchText.trim().lowercase()
            base.asSequence()
                .filter { queryResult != null || it.timestampMs in startMs..endMs }
                .filter { selectedCategory == null || it.category.equals(selectedCategory, ignoreCase = true) }
                .filter { selectedSessionId == null || it.sessionId == selectedSessionId }
                .filter { selectedObjectFilter == null || it.objectName.equals(selectedObjectFilter, ignoreCase = true) }
                .filter { it.confidence >= minConfidence }
                .filter { !imagesOnly || !it.imagePath.isNullOrBlank() || !it.thumbnailPath.isNullOrBlank() }
                .filter { rec ->
                    if (needle.isEmpty()) true
                    else {
                        val dateText = formatMemoryDateTime(rec.timestampMs).lowercase()
                        rec.objectName.lowercase().contains(needle) ||
                            rec.category.lowercase().contains(needle) ||
                            rec.sessionLabel.lowercase().contains(needle) ||
                            rec.voiceAnnouncement.lowercase().contains(needle) ||
                            dateText.contains(needle)
                    }
                }
                .toList()
                .let { list ->
                    if (oldestFirst) list.sortedBy { it.timestampMs }
                    else list.sortedByDescending { it.timestampMs }
                }
        }
    }

    val displayedImageRecords by remember(displayedRecords) {
        derivedStateOf {
            displayedRecords.filter { !it.imagePath.isNullOrBlank() || !it.thumbnailPath.isNullOrBlank() }
        }
    }

    Scaffold(
        containerColor = ObsidianBlack,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            VisionTopBar(
                title = "Visual Memory",
                subtitle = "${allRecords.size} saved • Local Room DB",
                onBack = onBack,
                actions = {
                    if (selectedIds.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                viewModel.deleteMemoryRecords(selectedIds.toList())
                                selectedIds = emptySet()
                            },
                            modifier = Modifier.testTag("memory_delete_selected_button")
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete selected records", tint = AlertCrimson)
                        }
                    }
                    IconButton(
                        onClick = { viewModel.refreshStorageUsage() },
                        modifier = Modifier.testTag("memory_refresh_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh storage usage", tint = HologramCyan)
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
                    .widthIn(max = 640.dp)
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .testTag("visual_memory_screen"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    MemoryAskAiCard(
                        queryText = queryText,
                        onQueryChange = { queryText = it },
                        isListening = voiceState.isListening,
                        queryResult = queryResult,
                        onAskClick = { q -> viewModel.askMemoryQuestion(q, speakAnswer = true) },
                        onVoiceClick = {
                            if (!hasMicPermission) {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else if (voiceState.isListening) {
                                viewModel.stopVoiceCommandListening()
                            } else {
                                viewModel.startMemoryVoiceQuery()
                            }
                        },
                        onClearClick = {
                            queryText = ""
                            viewModel.clearMemoryQuery()
                        },
                        onSpeakAnswer = { text -> viewModel.speakMemoryText(text) }
                    )
                }

                // Filters & Smart Search Card
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = NavySurface,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, HologramCyan.copy(alpha = 0.28f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = searchText,
                                onValueChange = { searchText = it },
                                label = { Text("Search object, date, category or session") },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = HologramCyan) },
                                trailingIcon = {
                                    if (searchText.isNotEmpty()) {
                                        IconButton(onClick = { searchText = "" }) {
                                            Icon(Icons.Filled.Close, contentDescription = "Clear search", tint = TextSecondary)
                                        }
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("memory_search_input")
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MemoryTimePeriod.entries.forEach { period ->
                                    FilterChip(
                                        selected = selectedPeriod == period,
                                        onClick = { selectedPeriod = period },
                                        label = { Text(period.displayLabel, maxLines = 1, softWrap = false) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = HologramCyan.copy(alpha = 0.22f),
                                            selectedLabelColor = HologramCyan
                                        ),
                                        modifier = Modifier.testTag("memory_period_${period.name.lowercase()}")
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = oldestFirst,
                                    onClick = { oldestFirst = !oldestFirst },
                                    leadingIcon = { Icon(Icons.Filled.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text(if (oldestFirst) "Oldest First" else "Newest First", maxLines = 1, softWrap = false) },
                                    modifier = Modifier.testTag("memory_sort_toggle")
                                )
                                FilterChip(
                                    selected = imagesOnly,
                                    onClick = { imagesOnly = !imagesOnly },
                                    leadingIcon = { Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("Images Only", maxLines = 1, softWrap = false) },
                                    modifier = Modifier.testTag("memory_images_only_toggle")
                                )
                                listOf(0f to "All %", 0.50f to ">=50%", 0.70f to ">=70%", 0.85f to ">=85%").forEach { (thr, lbl) ->
                                    FilterChip(
                                        selected = minConfidence == thr,
                                        onClick = { minConfidence = thr },
                                        label = { Text(lbl, maxLines = 1, softWrap = false) }
                                    )
                                }
                            }

                            if (selectedObjectFilter != null) {
                                FilterChip(
                                    selected = true,
                                    onClick = { selectedObjectFilter = null },
                                    trailingIcon = { Icon(Icons.Filled.Close, contentDescription = "Clear object filter", modifier = Modifier.size(16.dp)) },
                                    label = { Text("Object: $selectedObjectFilter", maxLines = 1, softWrap = false) },
                                    modifier = Modifier.testTag("memory_active_object_filter")
                                )
                            }

                            if (availableCategories.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = selectedCategory == null,
                                        onClick = { selectedCategory = null },
                                        label = { Text("All Categories", maxLines = 1, softWrap = false) }
                                    )
                                    availableCategories.forEach { cat ->
                                        FilterChip(
                                            selected = selectedCategory == cat,
                                            onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                                            label = { Text(cat, maxLines = 1, softWrap = false) }
                                        )
                                    }
                                }
                            }

                            if (availableSessions.size > 1) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = selectedSessionId == null,
                                        onClick = { selectedSessionId = null },
                                        label = { Text("All Sessions", maxLines = 1, softWrap = false) }
                                    )
                                    availableSessions.forEach { (sid, slabel) ->
                                        FilterChip(
                                            selected = selectedSessionId == sid,
                                            onClick = { selectedSessionId = if (selectedSessionId == sid) null else sid },
                                            label = { Text(slabel, maxLines = 1, softWrap = false) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // All Matching Saved Images Grid (never limited to just the first image)
                if (displayedImageRecords.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = HologramCyan, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Saved Images (${displayedImageRecords.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (oldestFirst) "Oldest -> Newest" else "Newest -> Oldest",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }
                    item {
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val columns = if (maxWidth >= 500.dp) 3 else 2
                            val rows = displayedImageRecords.chunked(columns)
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rows.forEach { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        rowItems.forEach { rec ->
                                            MemorySavedImageCard(
                                                record = rec,
                                                onClick = { viewerRecord = rec },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        repeat(columns - rowItems.size) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Detection History List Header
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.History, contentDescription = null, tint = NeonMint, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Detection History (${displayedRecords.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        if (selectedIds.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    viewModel.deleteMemoryRecords(selectedIds.toList())
                                    selectedIds = emptySet()
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Delete (${selectedIds.size})", color = AlertCrimson, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }

                if (displayedRecords.isEmpty()) {
                    item {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = NavySurface,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, TextSecondary.copy(alpha = 0.25f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Filled.History, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(32.dp))
                                Text(
                                    text = if (allRecords.isEmpty()) "No detections saved yet" else "No records match the current filters",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = if (allRecords.isEmpty()) {
                                        "Open the live camera with object detection active. Meaningful detections are saved automatically in local Room storage."
                                    } else {
                                        "Try clearing search, category, session, or time filters."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                } else {
                    items(displayedRecords, key = { it.id }) { rec ->
                        MemoryRecordRow(
                            record = rec,
                            isSelected = rec.id in selectedIds,
                            onToggleSelected = { checked ->
                                selectedIds = if (checked) selectedIds + rec.id else selectedIds - rec.id
                            },
                            onOpenViewer = { viewerRecord = rec },
                            onFindAllObject = { label ->
                                selectedObjectFilter = label
                                viewModel.clearMemoryQuery()
                            },
                            onSpeak = { viewModel.speakMemoryText(rec.voiceAnnouncement) },
                            onDelete = {
                                viewModel.deleteMemoryRecord(rec.id)
                                selectedIds = selectedIds - rec.id
                            }
                        )
                    }
                }

                item {
                    MemoryManagementCard(
                        storageUsage = storageUsage,
                        memorySettings = memorySettings,
                        isBusy = memoryBusy,
                        onExportBackup = {
                            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                            exportBackupLauncher.launch("vision_ai_memory_$stamp.json")
                        },
                        onImportBackup = {
                            importBackupLauncher.launch(arrayOf("application/json", "*/*"))
                        },
                        onToggleSaveMemory = { enabled ->
                            viewModel.updateMemorySettings { it.copy(saveMemoryEnabled = enabled) }
                        },
                        onToggleAutoCleanup = { enabled ->
                            viewModel.updateMemorySettings { it.copy(autoCleanupEnabled = enabled) }
                        },
                        onSelectCleanupDays = { days ->
                            viewModel.updateMemorySettings { it.copy(autoCleanupDays = days) }
                        },
                        onRunCleanupNow = {
                            viewModel.runMemoryCleanupNow()
                        }
                    )
                }
            }
        }
    }

    viewerRecord?.let { rec ->
        FullScreenMemoryViewerDialog(
            record = rec,
            onDismiss = { viewerRecord = null },
            onFindAllOfObject = { label ->
                selectedObjectFilter = label
                imagesOnly = true
                viewModel.clearMemoryQuery()
                viewerRecord = null
            },
            onSpeakAnnouncement = { viewModel.speakMemoryText(it) },
            onDelete = { id ->
                viewModel.deleteMemoryRecord(id)
                selectedIds = selectedIds - id
                viewerRecord = null
            }
        )
    }
}

@Composable
private fun MemorySavedImageCard(
    record: VisualMemoryRecord,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = NavySurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, HologramCyan.copy(alpha = 0.35f)),
        modifier = modifier.testTag("memory_image_card_${record.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            MemoryImageThumb(
                imagePath = record.imagePath,
                thumbnailPath = record.thumbnailPath,
                contentDescription = "${record.objectName} captured ${formatMemoryDateTime(record.timestampMs)}",
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
            )
            Column(
                modifier = Modifier.padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = record.objectName.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = HologramCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "x${record.objectCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonMint,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Text(
                    text = formatMemoryDateTime(record.timestampMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${(record.confidence * 100).toInt()}% • ${record.category}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MemoryRecordRow(
    record: VisualMemoryRecord,
    isSelected: Boolean,
    onToggleSelected: (Boolean) -> Unit,
    onOpenViewer: () -> Unit,
    onFindAllObject: (String) -> Unit,
    onSpeak: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("memory_record_${record.id}"),
        color = DeepNavy,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (isSelected) HologramCyan else ElectricBlue.copy(alpha = 0.28f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = onToggleSelected,
                    modifier = Modifier.testTag("memory_select_${record.id}")
                )
                MemoryImageThumb(
                    imagePath = record.imagePath,
                    thumbnailPath = record.thumbnailPath,
                    contentDescription = "Thumbnail for ${record.objectName}",
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onOpenViewer() }
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onOpenViewer() },
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = record.objectName.uppercase(),
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            color = NeonMint.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "x${record.objectCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonMint,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = "${(record.confidence * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = HologramCyan,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Text(
                        text = formatMemoryDateTime(record.timestampMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${record.category} • ${record.sessionLabel} • ${record.sourceMode}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (record.voiceAnnouncement.isNotBlank()) {
                Text(
                    text = record.voiceAnnouncement,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { onFindAllObject(record.objectName) },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("All ${record.objectName}", color = HologramCyan, maxLines = 1, softWrap = false)
                }
                if (record.voiceAnnouncement.isNotBlank()) {
                    IconButton(onClick = onSpeak) {
                        Icon(Icons.Filled.RecordVoiceOver, contentDescription = "Speak record announcement", tint = NeonMint)
                    }
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("memory_delete_${record.id}")
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete record", tint = AlertCrimson)
                }
            }
        }
    }
}
