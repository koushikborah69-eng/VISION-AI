package com.visionai.smartcamera.data.model

import android.graphics.Bitmap
import android.util.Log
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.LiteRtException
import com.google.ai.edge.litert.TensorBuffer
import com.visionai.smartcamera.domain.logic.DetectionPostProcessor
import com.visionai.smartcamera.domain.model.DetectedObject
import com.visionai.smartcamera.domain.model.ModelStatus
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

private const val TAG = "LiteRtObjectDetector"

/**
 * On-device LiteRT (.tflite) object detector using CompiledModel.
 * Runs create, run, and close on a dedicated single-thread background dispatcher.
 * Never fabricates detections when no valid model file is installed.
 */
class LiteRtObjectDetector {

    private val inferenceExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "visionai-litert-thread").apply { isDaemon = true }
    }
    private val inferenceDispatcher = inferenceExecutor.asCoroutineDispatcher()

    private var compiledModel: CompiledModel? = null
    private var inputBuffers: List<TensorBuffer> = emptyList()
    private var outputBuffers: List<TensorBuffer> = emptyList()
    private var inputWidth: Int = 300
    private var inputHeight: Int = 300
    private var activePath: String? = null
    private var activeAcceleratorName: String = "CPU"

    suspend fun loadModel(
        modelPath: String?,
        preferGpu: Boolean,
        targetInputWidth: Int = 300,
        targetInputHeight: Int = 300
    ): ModelStatus = withContext(inferenceDispatcher) {
        releaseInternal()

        if (modelPath.isNullOrBlank()) {
            return@withContext ModelStatus.NotInstalled
        }
        val file = File(modelPath)
        if (!file.exists() || !file.canRead()) {
            return@withContext ModelStatus.NotInstalled
        }

        inputWidth = targetInputWidth
        inputHeight = targetInputHeight

        return@withContext try {
            val (model, accelName) = createWithAcceleratorFallback(modelPath, preferGpu)
            val inputs = model.createInputBuffers()
            val outputs = model.createOutputBuffers()
            if (inputs.isEmpty() || outputs.size < 4) {
                inputs.forEach { runCatching { it.close() } }
                outputs.forEach { runCatching { it.close() } }
                model.close()
                return@withContext ModelStatus.Error(
                    "Model must expose at least 1 input and 4 SSD output tensors (boxes, classes, scores, count)."
                )
            }

            // Warm-up run to verify accelerator compatibility
            val warmupSize = inputWidth * inputHeight * 3
            inputs[0].writeFloat(FloatArray(warmupSize))
            model.run(inputs, outputs)

            compiledModel = model
            inputBuffers = inputs
            outputBuffers = outputs
            activePath = modelPath
            activeAcceleratorName = accelName
            ModelStatus.Ready(
                accelerator = accelName,
                inputWidth = inputWidth,
                inputHeight = inputHeight
            )
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to initialize LiteRT CompiledModel", e)
            releaseInternal()
            ModelStatus.Error(e.localizedMessage ?: "LiteRT initialization failed.")
        }
    }

    suspend fun detect(
        bitmap: Bitmap,
        confidenceThreshold: Float,
        maxDetections: Int,
        timestampMs: Long
    ): List<DetectedObject> = withContext(inferenceDispatcher) {
        val model = compiledModel ?: return@withContext emptyList()
        if (inputBuffers.isEmpty() || outputBuffers.size < 4) return@withContext emptyList()

        val scaled = Bitmap.createScaledBitmap(bitmap, inputWidth, inputHeight, true)
        val argbBitmap = if (scaled.config == Bitmap.Config.ARGB_8888) {
            scaled
        } else {
            scaled.copy(Bitmap.Config.ARGB_8888, false)
        }

        return@withContext try {
            val inputFloats = preprocessNormalizedFloat(argbBitmap, inputWidth, inputHeight)
            inputBuffers[0].writeFloat(inputFloats)
            model.run(inputBuffers, outputBuffers)

            val boxes = outputBuffers[0].readFloat()
            val classes = outputBuffers[1].readFloat()
            val scores = outputBuffers[2].readFloat()
            val counts = outputBuffers[3].readFloat()
            val count = counts.firstOrNull()?.toInt() ?: scores.size

            DetectionPostProcessor.parseSsdOutputs(
                boxesFlat = boxes,
                classesFlat = classes,
                scoresFlat = scores,
                detectionCount = count,
                confidenceThreshold = confidenceThreshold,
                maxDetections = maxDetections,
                timestampMs = timestampMs
            )
        } catch (e: Exception) {
            Log.e(TAG, "LiteRT frame inference failed", e)
            emptyList()
        } finally {
            if (argbBitmap !== scaled) argbBitmap.recycle()
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    suspend fun release() = withContext(inferenceDispatcher) {
        releaseInternal()
    }

    fun shutdown() {
        runCatching {
            inferenceExecutor.execute { releaseInternal() }
            inferenceExecutor.shutdown()
        }
    }

    private fun createWithAcceleratorFallback(
        modelPath: String,
        preferGpu: Boolean
    ): Pair<CompiledModel, String> {
        if (preferGpu) {
            try {
                val gpuModel = CompiledModel.create(
                    modelPath,
                    CompiledModel.Options(Accelerator.GPU, Accelerator.CPU)
                )
                return gpuModel to "GPU + CPU"
            } catch (e: LiteRtException) {
                Log.w(TAG, "GPU delegate unavailable, falling back to CPU", e)
            }
        }
        val cpuModel = CompiledModel.create(
            modelPath,
            CompiledModel.Options(Accelerator.CPU)
        )
        return cpuModel to "CPU"
    }

    private fun preprocessNormalizedFloat(bitmap: Bitmap, w: Int, h: Int): FloatArray {
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = FloatArray(w * h * 3)
        for (i in pixels.indices) {
            val p = pixels[i]
            out[i * 3] = (((p shr 16) and 0xFF) - 127.5f) / 127.5f
            out[i * 3 + 1] = (((p shr 8) and 0xFF) - 127.5f) / 127.5f
            out[i * 3 + 2] = ((p and 0xFF) - 127.5f) / 127.5f
        }
        return out
    }

    private fun releaseInternal() {
        inputBuffers.forEach { runCatching { it.close() } }
        outputBuffers.forEach { runCatching { it.close() } }
        inputBuffers = emptyList()
        outputBuffers = emptyList()
        runCatching { compiledModel?.close() }
        compiledModel = null
        activePath = null
    }
}
