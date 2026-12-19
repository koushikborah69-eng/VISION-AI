package com.visionai.smartcamera.data.media

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.visionai.smartcamera.domain.model.CapturedMediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MediaStoreRepository(private val context: Context) {

    fun createImageOutputOptions(): Pair<ContentValues?, File?> {
        val name = timestampName("VISION_IMG")
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "$name.jpg")
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/VISION AI")
            }
            values to null
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "VISION AI")
            if (!dir.exists()) dir.mkdirs()
            null to File(dir, "$name.jpg")
        }
    }

    fun createVideoOutputOptions(): Pair<ContentValues?, File?> {
        val name = timestampName("VISION_VID")
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "$name.mp4")
                put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/VISION AI")
            }
            values to null
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "VISION AI")
            if (!dir.exists()) dir.mkdirs()
            null to File(dir, "$name.mp4")
        }
    }

    suspend fun loadCapturedMedia(): List<CapturedMediaItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<CapturedMediaItem>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            queryMediaStoreImages(items)
            queryMediaStoreVideos(items)
        } else {
            queryLegacyAppDir(Environment.DIRECTORY_PICTURES, isVideo = false, items = items)
            queryLegacyAppDir(Environment.DIRECTORY_MOVIES, isVideo = true, items = items)
        }
        items.sortedByDescending { it.dateAddedSec }
    }

    suspend fun deleteMedia(item: CapturedMediaItem): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(item.uriString)
            if (uri.scheme == "file") {
                File(uri.path.orEmpty()).delete()
            } else {
                context.contentResolver.delete(uri, null, null) > 0
            }
        }.getOrDefault(false)
    }

    fun buildShareIntent(item: CapturedMediaItem): Intent {
        val uri = Uri.parse(item.uriString)
        val mime = if (item.isVideo) "video/*" else "image/*"
        return Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun buildShareTextIntent(text: String): Intent {
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
    }

    private fun queryMediaStoreImages(out: MutableList<CapturedMediaItem>) {
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.RELATIVE_PATH
        )
        val selection = "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
        val args = arrayOf("%VISION AI%")
        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                args,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                    out += CapturedMediaItem(
                        uriString = contentUri.toString(),
                        displayName = cursor.getString(nameCol) ?: "Photo",
                        isVideo = false,
                        dateAddedSec = cursor.getLong(dateCol),
                        sizeBytes = cursor.getLong(sizeCol)
                    )
                }
            }
        }
    }

    private fun queryMediaStoreVideos(out: MutableList<CapturedMediaItem>) {
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.RELATIVE_PATH
        )
        val selection = "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ?"
        val args = arrayOf("%VISION AI%")
        runCatching {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                args,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                    out += CapturedMediaItem(
                        uriString = contentUri.toString(),
                        displayName = cursor.getString(nameCol) ?: "Video",
                        isVideo = true,
                        dateAddedSec = cursor.getLong(dateCol),
                        sizeBytes = cursor.getLong(sizeCol),
                        durationMs = cursor.getLong(durCol)
                    )
                }
            }
        }
    }

    private fun queryLegacyAppDir(type: String, isVideo: Boolean, items: MutableList<CapturedMediaItem>) {
        val dir = File(context.getExternalFilesDir(type), "VISION AI")
        dir.listFiles()?.filter { it.isFile }?.forEach { file ->
            items += CapturedMediaItem(
                uriString = Uri.fromFile(file).toString(),
                displayName = file.name,
                isVideo = isVideo,
                dateAddedSec = file.lastModified() / 1000L,
                sizeBytes = file.length()
            )
        }
    }

    private fun timestampName(prefix: String): String {
        val fmt = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
        return "${prefix}_${fmt.format(Date())}"
    }
}
