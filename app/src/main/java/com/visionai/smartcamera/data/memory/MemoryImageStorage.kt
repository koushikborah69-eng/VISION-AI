package com.visionai.smartcamera.data.memory

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import java.io.File
import java.io.FileOutputStream

private const val TAG = "MemoryImageStorage"

/**
 * Manages compressed full snapshots and thumbnails strictly inside app-private storage.
 * Never requests external storage permissions and never uploads private images.
 */
class MemoryImageStorage(private val context: Context) {

    private val rootDir: File
        get() = File(context.filesDir, "visual_memory").apply { if (!exists()) mkdirs() }

    private val imagesDir: File
        get() = File(rootDir, "images").apply { if (!exists()) mkdirs() }

    private val thumbsDir: File
        get() = File(rootDir, "thumbs").apply { if (!exists()) mkdirs() }

    data class SavedImagePair(
        val imagePath: String?,
        val thumbnailPath: String?
    )

    fun saveSnapshotAndThumbnail(bitmap: Bitmap, baseName: String): SavedImagePair {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) {
            return SavedImagePair(null, null)
        }
        val safeBase = baseName.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val imageFile = File(imagesDir, "${safeBase}.jpg")
        val thumbFile = File(thumbsDir, "${safeBase}_thumb.jpg")

        val fullSaved = runCatching {
            val scaled = scaleDownIfNeeded(bitmap, MAX_IMAGE_DIM_PX)
            try {
                FileOutputStream(imageFile).use { out ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, IMAGE_JPEG_QUALITY, out)
                }
            } finally {
                if (scaled !== bitmap && !scaled.isRecycled) scaled.recycle()
            }
            imageFile.takeIf { it.exists() && it.length() > 0L }?.absolutePath
        }.onFailure {
            Log.w(TAG, "Failed to save memory snapshot JPEG", it)
            runCatching { imageFile.delete() }
        }.getOrNull()

        val thumbSaved = runCatching {
            val thumb = scaleDownIfNeeded(bitmap, MAX_THUMB_DIM_PX)
            try {
                FileOutputStream(thumbFile).use { out ->
                    thumb.compress(Bitmap.CompressFormat.JPEG, THUMB_JPEG_QUALITY, out)
                }
            } finally {
                if (thumb !== bitmap && !thumb.isRecycled) thumb.recycle()
            }
            thumbFile.takeIf { it.exists() && it.length() > 0L }?.absolutePath
        }.onFailure {
            Log.w(TAG, "Failed to save memory thumbnail JPEG", it)
            runCatching { thumbFile.delete() }
        }.getOrNull()

        return SavedImagePair(imagePath = fullSaved, thumbnailPath = thumbSaved)
    }

    fun writeRestoredImageBytes(fileName: String, bytes: ByteArray, isThumbnail: Boolean): String? {
        if (bytes.isEmpty()) return null
        val targetDir = if (isThumbnail) thumbsDir else imagesDir
        val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val target = File(targetDir, safeName)
        return runCatching {
            FileOutputStream(target).use { it.write(bytes) }
            target.takeIf { it.exists() && it.length() > 0L }?.absolutePath
        }.onFailure {
            Log.w(TAG, "Failed restoring backup image $safeName", it)
            runCatching { target.delete() }
        }.getOrNull()
    }

    fun deleteFiles(imagePath: String?, thumbnailPath: String?) {
        imagePath?.let { path ->
            runCatching { File(path).takeIf { it.exists() && isInsideStorage(it) }?.delete() }
        }
        thumbnailPath?.let { path ->
            runCatching { File(path).takeIf { it.exists() && isInsideStorage(it) }?.delete() }
        }
    }

    fun resolveExistingFile(path: String?): File? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        return file.takeIf { it.exists() && it.isFile && it.length() > 0L }
    }

    fun computeStorageUsage(recordCount: Int): StorageUsageInfo {
        val imageFiles = imagesDir.listFiles()?.filter { it.isFile }.orEmpty()
        val thumbFiles = thumbsDir.listFiles()?.filter { it.isFile }.orEmpty()
        val dbFile = context.getDatabasePath(VisionMemoryDatabase.DATABASE_NAME)
        val dbWal = File("${dbFile.absolutePath}-wal")
        val dbShm = File("${dbFile.absolutePath}-shm")

        val dbBytes = (if (dbFile.exists()) dbFile.length() else 0L) +
            (if (dbWal.exists()) dbWal.length() else 0L) +
            (if (dbShm.exists()) dbShm.length() else 0L)

        return StorageUsageInfo(
            recordCount = recordCount,
            imageFileCount = imageFiles.size,
            imagesBytes = imageFiles.sumOf { it.length() },
            thumbnailsBytes = thumbFiles.sumOf { it.length() },
            databaseBytes = dbBytes
        )
    }

    private fun isInsideStorage(file: File): Boolean {
        val rootCanonical = runCatching { rootDir.canonicalPath }.getOrDefault(rootDir.absolutePath)
        val fileCanonical = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
        return fileCanonical.startsWith(rootCanonical)
    }

    private fun scaleDownIfNeeded(source: Bitmap, maxDim: Int): Bitmap {
        val w = source.width
        val h = source.height
        val longest = maxOf(w, h)
        if (longest <= maxDim || w <= 0 || h <= 0) return source
        val scale = maxDim.toFloat() / longest.toFloat()
        val newW = (w * scale).toInt().coerceAtLeast(1)
        val newH = (h * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, newW, newH, true)
    }

    companion object {
        const val MAX_IMAGE_DIM_PX = 960
        const val MAX_THUMB_DIM_PX = 280
        const val IMAGE_JPEG_QUALITY = 78
        const val THUMB_JPEG_QUALITY = 70
    }
}
