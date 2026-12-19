package com.visionai.smartcamera.data.memory

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "visual_memory_records",
    indices = [
        Index(value = ["timestampMs"]),
        Index(value = ["objectName"]),
        Index(value = ["category"]),
        Index(value = ["sessionId"])
    ]
)
data class VisualMemoryRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val objectName: String,
    val category: String,
    val confidence: Float,
    val objectCount: Int,
    val timestampMs: Long,
    val sessionId: String,
    val sessionLabel: String,
    val imagePath: String? = null,
    val thumbnailPath: String? = null,
    val voiceAnnouncement: String = "",
    val sourceMode: String = "CAMERA",
    val isBackupImport: Boolean = false
)

data class StorageUsageInfo(
    val recordCount: Int = 0,
    val imageFileCount: Int = 0,
    val imagesBytes: Long = 0L,
    val thumbnailsBytes: Long = 0L,
    val databaseBytes: Long = 0L
) {
    val totalBytes: Long get() = imagesBytes + thumbnailsBytes + databaseBytes

    fun formattedTotal(): String = formatBytes(totalBytes)

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes < 1024L) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return "%.1f KB".format(kb)
            val mb = kb / 1024.0
            return "%.2f MB".format(mb)
        }
    }
}

data class MemorySettings(
    val saveMemoryEnabled: Boolean = true,
    val autoCleanupEnabled: Boolean = false,
    val autoCleanupDays: Int = 30
)
