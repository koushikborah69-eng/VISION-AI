package com.visionai.smartcamera.data.memory

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class VisualMemoryRepository(
    private val context: Context,
    private val dao: VisualMemoryDao,
    val imageStorage: MemoryImageStorage
) {
    val allRecordsNewest: Flow<List<VisualMemoryRecord>> = dao.observeAllNewest()
    val allRecordsOldest: Flow<List<VisualMemoryRecord>> = dao.observeAllOldest()

    suspend fun recordDetectionEvent(
        objectName: String,
        category: String,
        confidence: Float,
        objectCount: Int,
        timestampMs: Long,
        sessionId: String,
        sessionLabel: String,
        voiceAnnouncement: String,
        sourceMode: String,
        snapshotBitmap: Bitmap?
    ): Long = withContext(Dispatchers.IO) {
        val baseName = "mem_${timestampMs}_${objectName.trim().lowercase()}"
        val savedImages = snapshotBitmap?.let { imageStorage.saveSnapshotAndThumbnail(it, baseName) }
            ?: MemoryImageStorage.SavedImagePair(null, null)

        val record = VisualMemoryRecord(
            objectName = objectName.trim().lowercase(),
            category = category,
            confidence = confidence.coerceIn(0f, 1f),
            objectCount = objectCount.coerceAtLeast(1),
            timestampMs = timestampMs,
            sessionId = sessionId,
            sessionLabel = sessionLabel,
            imagePath = savedImages.imagePath,
            thumbnailPath = savedImages.thumbnailPath,
            voiceAnnouncement = voiceAnnouncement,
            sourceMode = sourceMode,
            isBackupImport = false
        )

        try {
            dao.insert(record)
        } catch (t: Throwable) {
            imageStorage.deleteFiles(savedImages.imagePath, savedImages.thumbnailPath)
            throw t
        }
    }

    suspend fun recordDetectionEvents(
        events: List<com.visionai.smartcamera.domain.logic.PendingMemoryEvent>,
        sessionId: String,
        sessionLabel: String,
        sourceMode: String,
        snapshotBitmap: Bitmap?
    ): Int = withContext(Dispatchers.IO) {
        if (events.isEmpty()) return@withContext 0
        val primaryTs = events.first().timestampMs
        val primaryBase = if (events.size == 1) {
            "mem_${primaryTs}_${events.first().objectName.trim().lowercase()}"
        } else {
            "mem_${primaryTs}_scene_${events.size}"
        }
        val savedImages = snapshotBitmap?.let { imageStorage.saveSnapshotAndThumbnail(it, primaryBase) }
            ?: MemoryImageStorage.SavedImagePair(null, null)

        val records = events.map { evt ->
            VisualMemoryRecord(
                objectName = evt.objectName.trim().lowercase(),
                category = evt.category,
                confidence = evt.confidence.coerceIn(0f, 1f),
                objectCount = evt.objectCount.coerceAtLeast(1),
                timestampMs = evt.timestampMs,
                sessionId = sessionId,
                sessionLabel = sessionLabel,
                imagePath = savedImages.imagePath,
                thumbnailPath = savedImages.thumbnailPath,
                voiceAnnouncement = evt.voiceAnnouncement,
                sourceMode = sourceMode,
                isBackupImport = false
            )
        }

        try {
            dao.insertAll(records)
            records.size
        } catch (t: Throwable) {
            imageStorage.deleteFiles(savedImages.imagePath, savedImages.thumbnailPath)
            throw t
        }
    }

    suspend fun deleteRecord(id: Long) = withContext(Dispatchers.IO) {
        val existing = dao.getRecordById(id) ?: return@withContext
        dao.deleteById(id)
        deleteUnreferencedFiles(existing.imagePath, existing.thumbnailPath)
    }

    suspend fun deleteRecords(ids: List<Long>) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        val targets = dao.getRecordsByIds(ids)
        dao.deleteByIds(ids)
        val remaining = dao.getAllSnapshot()
        val livePaths = buildSet {
            remaining.forEach {
                it.imagePath?.let(this::add)
                it.thumbnailPath?.let(this::add)
            }
        }
        targets.forEach { rec ->
            val imgToDelete = rec.imagePath?.takeIf { it !in livePaths }
            val thumbToDelete = rec.thumbnailPath?.takeIf { it !in livePaths }
            imageStorage.deleteFiles(imgToDelete, thumbToDelete)
        }
    }

    suspend fun runCleanupOlderThanDays(days: Int): Int = withContext(Dispatchers.IO) {
        val safeDays = days.coerceAtLeast(1)
        val cutoffMs = System.currentTimeMillis() - safeDays * 86_400_000L
        val oldRecords = dao.getRecordsOlderThan(cutoffMs)
        if (oldRecords.isEmpty()) return@withContext 0
        val deletedRows = dao.deleteOlderThan(cutoffMs)
        val remaining = dao.getAllSnapshot()
        val livePaths = buildSet {
            remaining.forEach {
                it.imagePath?.let(this::add)
                it.thumbnailPath?.let(this::add)
            }
        }
        oldRecords.forEach { rec ->
            imageStorage.deleteFiles(
                rec.imagePath?.takeIf { it !in livePaths },
                rec.thumbnailPath?.takeIf { it !in livePaths }
            )
        }
        deletedRows
    }

    suspend fun getStorageUsage(): StorageUsageInfo = withContext(Dispatchers.IO) {
        val count = dao.getCount()
        imageStorage.computeStorageUsage(count)
    }

    suspend fun getAllSnapshot(): List<VisualMemoryRecord> = withContext(Dispatchers.IO) {
        dao.getAllSnapshot()
    }

    suspend fun exportBackupToUri(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val records = dao.getAllSnapshot()
            val payload = MemoryBackupCodec.buildPayload(records, includeImages = true)
            val encoded = MemoryBackupCodec.encode(payload)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(encoded.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error("Unable to open backup destination.")
            records.size
        }
    }

    suspend fun importBackupFromUri(uri: Uri): Result<BackupImportSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("Unable to open backup file.")

            val payload = MemoryBackupCodec.decode(raw)
            val existingKeys = dao.getAllSnapshot().map {
                MemoryBackupCodec.dedupKey(it.timestampMs, it.objectName, it.sessionId, it.objectCount)
            }.toMutableSet()

            val toInsert = mutableListOf<VisualMemoryRecord>()
            var skipped = 0
            var restoredImages = 0

            for ((idx, entry) in payload.entries.withIndex()) {
                val key = MemoryBackupCodec.dedupKey(
                    entry.timestampMs,
                    entry.objectName,
                    entry.sessionId,
                    entry.objectCount
                )
                if (!existingKeys.add(key)) {
                    skipped++
                    continue
                }

                val safeBase = "restored_${entry.timestampMs}_${idx}_${entry.objectName.replace(Regex("[^A-Za-z0-9_-]"), "_")}"
                val restoredImagePath = entry.imageBase64?.let { b64 ->
                    runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()?.let { bytes ->
                        imageStorage.writeRestoredImageBytes("$safeBase.jpg", bytes, isThumbnail = false)
                    }
                }
                val restoredThumbPath = entry.thumbnailBase64?.let { b64 ->
                    runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()?.let { bytes ->
                        imageStorage.writeRestoredImageBytes("${safeBase}_thumb.jpg", bytes, isThumbnail = true)
                    }
                }
                if (restoredImagePath != null || restoredThumbPath != null) {
                    restoredImages++
                }

                toInsert += VisualMemoryRecord(
                    objectName = entry.objectName.trim().lowercase(),
                    category = entry.category,
                    confidence = entry.confidence.coerceIn(0f, 1f),
                    objectCount = entry.objectCount.coerceAtLeast(1),
                    timestampMs = entry.timestampMs,
                    sessionId = entry.sessionId,
                    sessionLabel = entry.sessionLabel,
                    imagePath = restoredImagePath,
                    thumbnailPath = restoredThumbPath,
                    voiceAnnouncement = entry.voiceAnnouncement,
                    sourceMode = entry.sourceMode,
                    isBackupImport = true
                )
            }

            if (toInsert.isNotEmpty()) {
                dao.insertAll(toInsert)
            }

            BackupImportSummary(
                totalInFile = payload.entries.size,
                importedCount = toInsert.size,
                skippedDuplicates = skipped,
                restoredImages = restoredImages
            )
        }
    }

    private suspend fun deleteUnreferencedFiles(imagePath: String?, thumbnailPath: String?) {
        if (imagePath == null && thumbnailPath == null) return
        val remaining = dao.getAllSnapshot()
        val livePaths = buildSet {
            remaining.forEach {
                it.imagePath?.let(this::add)
                it.thumbnailPath?.let(this::add)
            }
        }
        imageStorage.deleteFiles(
            imagePath?.takeIf { it !in livePaths },
            thumbnailPath?.takeIf { it !in livePaths }
        )
    }
}
