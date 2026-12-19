package com.visionai.smartcamera.data.model

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.visionai.smartcamera.domain.logic.CocoLabels
import com.visionai.smartcamera.domain.model.InstalledModelInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest

class ModelRepository(private val context: Context) {

    private val modelsDir: File
        get() = File(context.filesDir, "models").apply {
            if (!exists()) mkdirs()
        }

    suspend fun listModels(activeModelId: String?): List<InstalledModelInfo> = withContext(Dispatchers.IO) {
        val result = mutableListOf<InstalledModelInfo>()
        val bundledLabels = loadAssetLabels()

        // 1. Check bundled assets/models/*.tflite
        val assetFiles = runCatching { context.assets.list("models")?.toList().orEmpty() }
            .getOrDefault(emptyList())
            .filter { it.endsWith(".tflite", ignoreCase = true) }

        for (assetName in assetFiles) {
            val copiedFile = File(modelsDir, "bundled_$assetName")
            val assetSize = runCatching {
                context.assets.openFd("models/$assetName").use { it.length }
            }.getOrDefault(-1L)

            val needsCopy = !copiedFile.exists() ||
                copiedFile.length() == 0L ||
                (assetSize > 0L && copiedFile.length() != assetSize)

            if (needsCopy) {
                runCatching {
                    val tempFile = File(modelsDir, "bundled_$assetName.tmp")
                    context.assets.open("models/$assetName").use { input ->
                        FileOutputStream(tempFile).use { output -> input.copyTo(output) }
                    }
                    if (tempFile.length() > 0L) {
                        if (copiedFile.exists()) copiedFile.delete()
                        tempFile.renameTo(copiedFile)
                    } else {
                        tempFile.delete()
                    }
                }
            }
            if (copiedFile.exists()) {
                val spec = TfliteModelInspector.inspectFile(copiedFile)
                val labels = spec.embeddedLabels
                    .takeIf { it.isNotEmpty() }
                    ?: bundledLabels.takeIf { it.isNotEmpty() }
                    ?: CocoLabels.EFFICIENTDET_COCO_90_LABELS

                val id = "asset:$assetName"
                val (displayName, version) = resolveDisplayMetadata(assetName, spec)
                result += InstalledModelInfo(
                    id = id,
                    name = displayName,
                    fileName = assetName,
                    path = copiedFile.absolutePath,
                    source = "Bundled Asset",
                    sizeBytes = copiedFile.length(),
                    version = version,
                    inputWidth = spec.inputWidth,
                    inputHeight = spec.inputHeight,
                    inputType = spec.inputType,
                    outputCount = spec.outputCount,
                    isQuantized = spec.isQuantized,
                    labels = labels,
                    isActive = activeModelId == id || (activeModelId == null && result.isEmpty()),
                    isValidFlatBuffer = spec.isValidFlatBuffer,
                    sha256 = computeSha256(copiedFile)
                )
            }
        }

        // 2. Check user-imported models in filesDir/models/*.tflite
        val localFiles = modelsDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".tflite", ignoreCase = true) && !it.name.startsWith("bundled_") }
            .orEmpty()

        for (file in localFiles) {
            val spec = TfliteModelInspector.inspectFile(file)
            val labels = spec.embeddedLabels
                .takeIf { it.isNotEmpty() }
                ?: CocoLabels.EFFICIENTDET_COCO_90_LABELS
            val id = "local:${file.name}"
            val (displayName, version) = resolveDisplayMetadata(file.name, spec)
            result += InstalledModelInfo(
                id = id,
                name = displayName,
                fileName = file.name,
                path = file.absolutePath,
                source = "Imported Local Model",
                sizeBytes = file.length(),
                version = version,
                inputWidth = spec.inputWidth,
                inputHeight = spec.inputHeight,
                inputType = spec.inputType,
                outputCount = spec.outputCount,
                isQuantized = spec.isQuantized,
                labels = labels,
                isActive = activeModelId == id || (activeModelId == null && result.isEmpty()),
                isValidFlatBuffer = spec.isValidFlatBuffer,
                sha256 = computeSha256(file)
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

            val spec = TfliteModelInspector.inspectFile(targetFile)
            if (!spec.isValidFlatBuffer) {
                targetFile.delete()
                error("Invalid .tflite FlatBuffer file (missing TFL3 header).")
            }

            val id = "local:${targetFile.name}"
            val (displayName, version) = resolveDisplayMetadata(targetFile.name, spec)
            InstalledModelInfo(
                id = id,
                name = displayName,
                fileName = targetFile.name,
                path = targetFile.absolutePath,
                source = "Imported Local Model",
                sizeBytes = targetFile.length(),
                version = version,
                inputWidth = spec.inputWidth,
                inputHeight = spec.inputHeight,
                inputType = spec.inputType,
                outputCount = spec.outputCount,
                isQuantized = spec.isQuantized,
                labels = spec.embeddedLabels.ifEmpty { CocoLabels.EFFICIENTDET_COCO_90_LABELS },
                isActive = true,
                isValidFlatBuffer = true,
                sha256 = computeSha256(targetFile)
            )
        }
    }

    suspend fun deleteLocalModel(model: InstalledModelInfo): Boolean = withContext(Dispatchers.IO) {
        if (model.id.startsWith("asset:")) return@withContext false
        val file = File(model.path)
        file.exists() && file.delete()
    }

    fun isValidTfliteFile(file: File): Boolean = TfliteModelInspector.inspectFile(file).isValidFlatBuffer

    private fun loadAssetLabels(): List<String> {
        val candidates = listOf("models/labelmap.txt", "models/labels.txt")
        for (assetPath in candidates) {
            val loaded = runCatching {
                context.assets.open(assetPath).bufferedReader(Charsets.UTF_8).use { reader ->
                    reader.readLines().map { it.trim() }
                }
            }.getOrNull()
            if (!loaded.isNullOrEmpty()) return loaded
        }
        return emptyList()
    }

    private fun resolveDisplayMetadata(fileName: String, spec: TfliteModelSpec): Pair<String, String> {
        return if (fileName.equals("efficientdet_lite0.tflite", ignoreCase = true)) {
            "EfficientDet-Lite0 (COCO)" to "v1.0 • Apache 2.0"
        } else {
            val prettyName = fileName.removeSuffix(".tflite").replace('_', ' ')
            val version = spec.description.takeIf { it.isNotBlank() }?.take(32) ?: "Custom"
            prettyName to version
        }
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
        fun isValidTfliteHeader(headerBytes: ByteArray): Boolean =
            TfliteModelInspector.isValidTfliteHeader(headerBytes)

        fun computeSha256(file: File): String = runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { fis ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val read = fis.read(buf)
                    if (read <= 0) break
                    digest.update(buf, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrDefault("")
    }
}
