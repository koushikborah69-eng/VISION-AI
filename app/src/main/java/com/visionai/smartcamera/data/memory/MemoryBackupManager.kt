package com.visionai.smartcamera.data.memory

import android.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class MemoryBackupEntry(
    val objectName: String,
    val category: String,
    val confidence: Float,
    val objectCount: Int,
    val timestampMs: Long,
    val sessionId: String,
    val sessionLabel: String,
    val voiceAnnouncement: String = "",
    val sourceMode: String = "CAMERA",
    val imageBase64: String? = null,
    val thumbnailBase64: String? = null
)

@Serializable
data class MemoryBackupPayload(
    val schemaVersion: Int = 1,
    val exportedAtMs: Long,
    val recordCount: Int,
    val entries: List<MemoryBackupEntry>
)

data class BackupImportSummary(
    val totalInFile: Int,
    val importedCount: Int,
    val skippedDuplicates: Int,
    val restoredImages: Int
)

object MemoryBackupCodec {

    const val MAX_EMBEDDED_IMAGE_BYTES = 1_500_000L

    private val json = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(payload: MemoryBackupPayload): String = json.encodeToString(payload)

    fun decode(rawJson: String): MemoryBackupPayload = json.decodeFromString(rawJson)

    fun dedupKey(
        timestampMs: Long,
        objectName: String,
        sessionId: String,
        objectCount: Int
    ): String = "$timestampMs|${objectName.trim().lowercase()}|$sessionId|$objectCount"

    fun buildPayload(
        records: List<VisualMemoryRecord>,
        nowMs: Long = System.currentTimeMillis(),
        includeImages: Boolean = true,
        encodeBytes: (ByteArray) -> String = { bytes -> Base64.encodeToString(bytes, Base64.NO_WRAP) }
    ): MemoryBackupPayload {
        val entries = records.map { rec ->
            val imgB64 = if (includeImages) readFileAsBase64(rec.imagePath, encodeBytes) else null
            val thumbB64 = if (includeImages) readFileAsBase64(rec.thumbnailPath, encodeBytes) else null
            MemoryBackupEntry(
                objectName = rec.objectName,
                category = rec.category,
                confidence = rec.confidence,
                objectCount = rec.objectCount,
                timestampMs = rec.timestampMs,
                sessionId = rec.sessionId,
                sessionLabel = rec.sessionLabel,
                voiceAnnouncement = rec.voiceAnnouncement,
                sourceMode = rec.sourceMode,
                imageBase64 = imgB64,
                thumbnailBase64 = thumbB64
            )
        }
        return MemoryBackupPayload(
            schemaVersion = 1,
            exportedAtMs = nowMs,
            recordCount = entries.size,
            entries = entries
        )
    }

    private fun readFileAsBase64(path: String?, encodeBytes: (ByteArray) -> String): String? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists() || !file.isFile || file.length() <= 0L || file.length() > MAX_EMBEDDED_IMAGE_BYTES) {
            return null
        }
        return runCatching { encodeBytes(file.readBytes()) }.getOrNull()
    }
}
