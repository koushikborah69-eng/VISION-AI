package com.visionai.smartcamera.data.ocr

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.visionai.smartcamera.domain.model.NormalizedBox
import com.visionai.smartcamera.domain.model.OcrScanResult
import com.visionai.smartcamera.domain.model.OcrScriptFilter
import com.visionai.smartcamera.domain.model.OcrTextBlock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val TAG = "MlKitOcrEngine"

class MlKitOcrEngine {

    private val latinRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val devanagariRecognizer: TextRecognizer by lazy {
        TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
    }

    suspend fun recognizeFromBitmap(
        bitmap: Bitmap,
        rotationDegrees: Int,
        filter: OcrScriptFilter
    ): Result<OcrScanResult> = withContext(Dispatchers.Default) {
        runCatching {
            val image = InputImage.fromBitmap(bitmap, rotationDegrees)
            recognizeInputImage(image, bitmap.width.coerceAtLeast(1), bitmap.height.coerceAtLeast(1), filter)
        }
    }

    suspend fun recognizeFromUri(
        context: Context,
        uri: Uri,
        filter: OcrScriptFilter
    ): Result<OcrScanResult> = withContext(Dispatchers.IO) {
        runCatching {
            val image = InputImage.fromFilePath(context, uri)
            recognizeInputImage(image, image.width.coerceAtLeast(1), image.height.coerceAtLeast(1), filter)
        }
    }

    private suspend fun recognizeInputImage(
        image: InputImage,
        imageWidth: Int,
        imageHeight: Int,
        filter: OcrScriptFilter
    ): OcrScanResult {
        val blocks = mutableListOf<OcrTextBlock>()

        if (filter == OcrScriptFilter.ENGLISH || filter == OcrScriptFilter.BOTH) {
            val latinText = latinRecognizer.process(image).await()
            blocks += mapBlocks(latinText, "EN", imageWidth, imageHeight)
        }
        if (filter == OcrScriptFilter.HINDI || filter == OcrScriptFilter.BOTH) {
            val hiText = devanagariRecognizer.process(image).await()
            blocks += mapBlocks(hiText, "HI", imageWidth, imageHeight)
        }

        val deduplicated = blocks
            .filter { it.text.isNotBlank() }
            .distinctBy { it.text.trim() }

        val fullText = deduplicated.joinToString("\n") { it.text }
        return OcrScanResult(
            fullText = fullText,
            blocks = deduplicated,
            scriptFilter = filter,
            timestampMs = System.currentTimeMillis()
        )
    }

    private fun mapBlocks(
        visionText: Text,
        languageTag: String,
        imgW: Int,
        imgH: Int
    ): List<OcrTextBlock> {
        return visionText.textBlocks.map { block ->
            val rect = block.boundingBox
            val box = rect?.let {
                NormalizedBox(
                    left = it.left.toFloat() / imgW,
                    top = it.top.toFloat() / imgH,
                    right = it.right.toFloat() / imgW,
                    bottom = it.bottom.toFloat() / imgH
                ).clamped()
            }
            OcrTextBlock(
                text = block.text.trim(),
                languageHint = languageTag,
                boundingBox = box
            )
        }
    }

    fun close() {
        runCatching { latinRecognizer.close() }
        runCatching { devanagariRecognizer.close() }
        Log.d(TAG, "ML Kit OCR recognizers closed")
    }
}
