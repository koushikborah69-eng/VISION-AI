package com.visionai.smartcamera.data.model

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.visionai.smartcamera.domain.model.InstalledModelInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class ModelRepository(private val context: Context) {

    private val modelsDir: File
        get() = File(context.filesDir, "models").apply {
            if (!exists()) mkdirs()
        }

    suspend fun listModels(activeModelId: String?): List<InstalledModelInfo> = withContext(Dispatchers.IO) {
        val result = mutableListOf<InstalledModelInfo>()

        // 1. Check bundled assets/models/*.tflite
        val assetFiles = runCatching { context.assets.list("models")?.toList().orEmpty() }
            .getOrDefault(emptyList())
            .filter { it.endsWith(".tflite", ignoreCase = true) }

        for (assetName in assetFiles) {
            val copiedFile = File(modelsDir, "bundled_$assetName")
            if (!copiedFile.exists()) {
                runCatching {
                    context.assets.open("models/$assetName").use { input ->
                        FileOutputStream(copiedFile).use { output -> input.copyTo(output) }
                    }
                }
            }
            if (copiedFile.exists()) {
                val id = "asset:$assetName"
                result += InstalledModelInfo(
                    id = id,
                    name = assetName.removeSuffix(".tflite").replace('_', ' '),
                    fileName = assetName,
                    path = copiedFile.absolutePath,
                    source = "Bundled Asset",
                    sizeBytes = copiedFile.length(),
                    isActive = activeModelId == id || (activeModelId == null && result.isEmpty()),
                    isValidFlatBuffer = isValidTfliteFile(copiedFile)
                )
            }
        }

        // 2. Check user-imported models in filesDir/models/*.tflite
        val localFiles = modelsDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".tflite", ignoreCase = true) && !it.name.startsWith("bundled_") }
            .orEmpty()

        for (file in localFiles) {
            val id = "local:${file.name}"
            result += InstalledModelInfo(
                id = id,
                name = file.name.removeSuffix(".tflite").replace('_', ' '),
                fileName = file.name,
                path = file.absolutePath,
                source = "Imported Local Model",
                sizeBytes = file.length(),
                isActive = activeModelId == id || (activeModelId == null && result.isEmpty()),
                isValidFlatBuffer = isValidTfliteFile(file)
            )
        }

        result.sortedByDescending { it.isActive }
    }

    suspend fun importModelFromUri(uri: Uri): Result<InstalledModelInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val resolvedName = queryDisplayName(uri) ?: "imported_model_${System.currentTimeMillis()}.tflite"
            val safeName = resolvedName
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
                .let { if (it.endsWith(".tflite", ignoreCase = true)) it else "$it.tflite" }

            val targetFile = File(modelsDir, safeName)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(targetFile).use { output ->
                    input.copyTo(output)
                }
            } ?: error("Unable to open selected model file.")

            if (!isValidTfliteFile(targetFile)) {
                targetFile.delete()
                error("Invalid .tflite FlatBuffer file (missing TFL3 header).")
            }

            val id = "local:${targetFile.name}"
            InstalledModelInfo(
                id = id,
                name = targetFile.name.removeSuffix(".tflite").replace('_', ' '),
                fileName = targetFile.name,
                path = targetFile.absolutePath,
                source = "Imported Local Model",
                sizeBytes = targetFile.length(),
                isActive = true,
                isValidFlatBuffer = true
            )
        }
    }

    suspend fun deleteLocalModel(model: InstalledModelInfo): Boolean = withContext(Dispatchers.IO) {
        if (model.id.startsWith("asset:")) return@withContext false
        val file = File(model.path)
        file.exists() && file.delete()
    }

    fun isValidTfliteFile(file: File): Boolean {
        if (!file.exists() || file.length() < 16L) return false
        return runCatching {
            file.inputStream().use { stream ->
                val header = ByteArray(8)
                val read = stream.read(header)
                read == 8 && isValidTfliteHeader(header)
            }
        }.getOrDefault(false)
    }

    private fun queryDisplayName(uri: Uri): String? {
        return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
    }

    companion object {
        fun isValidTfliteHeader(headerBytes: ByteArray): Boolean {
            if (headerBytes.size < 8) return false
            return headerBytes[4] == 'T'.code.toByte() &&
                headerBytes[5] == 'F'.code.toByte() &&
                headerBytes[6] == 'L'.code.toByte() &&
                headerBytes[7] == '3'.code.toByte()
        }
    }
}
