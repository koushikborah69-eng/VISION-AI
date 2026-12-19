package com.visionai.smartcamera.data.model

import android.graphics.Bitmap
import android.util.Log
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.TensorBuffer
import com.visionai.smartcamera.domain.logic.CocoLabels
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
 * Supports UINT8, INT8, and FLOAT32 4-output SSD / EfficientDet-Lite models.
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
    private var inputWidth: Int = 320
    private var inputHeight: Int = 320
    private var inputType: String = "UINT8"
    private var activeLabels: List<String> = CocoLabels.EFFICIENTDET_COCO_90_LABELS
    private var activePath: String? = null
    private var activeAcceleratorName: String = "CPU"

    // Reused preprocessing buffers to reduce GC churn on mid-range (6 GB RAM) devices
    private var pixelBuffer: IntArray = IntArray(0)
    private var byteInputBuffer: ByteArray = ByteArray(0)
    private var floatInputBuffer: FloatArray = FloatArray(0)

    suspend fun loadModel(
        modelPath: String?,
        preferGpu: Boolean,
        targetInputWidth: Int = 320,
        targetInputHeight: Int = 320,
        targetInputType: String = "UINT8",
        labels: List<String> = CocoLabels.EFFICIENTDET_COCO_90_LABELS,
        modelName: String = "",
        modelVersion: String = "1.0"
    ): ModelStatus = withContext(inferenceDispatcher) {
        releaseInternal()

        if (modelPath.isNullOrBlank()) {
            return@withContext ModelStatus.NotInstalled
        }
        val file = File(modelPath)
        if (!file.exists() || !file.canRead()) {
            return@withContext ModelStatus.NotInstalled
        }

        val spec = TfliteModelInspector.inspectFile(file)
        if (!spec.isValidFlatBuffer) {
            return@withContext ModelStatus.Error("Model file is not a valid TFLite FlatBuffer (missing TFL3 header).")
        }
        if (spec.outputCount in 1..3) {
            return@withContext ModelStatus.Error(
                "Model exposes ${spec.outputCount} output tensor(s). Expected 4 SSD/EfficientDet outputs (boxes, classes, scores, count)."
            )
        }

        inputWidth = if (spec.inputWidth > 0) spec.inputWidth else targetInputWidth
        inputHeight = if (spec.inputHeight > 0) spec.inputHeight else targetInputHeight
        inputType = spec.inputType.ifBlank { targetInputType }.uppercase()
        activeLabels = labels.takeIf { it.isNotEmpty() }
            ?: spec.embeddedLabels.takeIf { it.isNotEmpty() }
            ?: CocoLabels.EFFICIENTDET_COCO_90_LABELS

        allocateReusableBuffers(inputWidth, inputHeight, inputType)

        return@withContext try {
            val initialized = initializeWithAcceleratorFallback(
                modelPath = modelPath,
                preferGpu = preferGpu,
                inputType = inputType,
                elementCount = inputWidth * inputHeight * 3
            )
            compiledModel = initialized.model
            inputBuffers = initialized.inputs
            outputBuffers = initialized.outputs
            activePath = modelPath
            activeAcceleratorName = initialized.acceleratorName

            val resolvedName = modelName.ifBlank {
                file.name.removePrefix("bundled_").removeSuffix(".tflite").replace('_', ' ')
            }
            Log.i(
                TAG,
                "Loaded $resolvedName ($modelVersion) via ${initialized.acceleratorName}: " +
                    "${inputWidth}x$inputHeight $inputType, labels=${activeLabels.size}"
            )
            ModelStatus.Ready(
                accelerator = initialized.acceleratorName,
                inputWidth = inputWidth,
                inputHeight = inputHeight,
                modelName = resolvedName,
                modelVersion = modelVersion,
                inputType = inputType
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
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return@withContext emptyList()

        val scaled = try {
            Bitmap.createScaledBitmap(bitmap, inputWidth, inputHeight, true)
        } catch (e: Throwable) {
            Log.w(TAG, "Failed to scale camera frame for inference", e)
            return@withContext emptyList()
        }
        val argbBitmap = if (scaled.config == Bitmap.Config.ARGB_8888) {
            scaled
        } else {
            runCatching { scaled.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull() ?: run {
                if (scaled !== bitmap) scaled.recycle()
                return@withContext emptyList()
            }
        }

        return@withContext try {
            when (inputType) {
                "UINT8" -> {
                    fillUnsignedRgbBytes(argbBitmap, inputWidth, inputHeight)
                    inputBuffers[0].writeInt8(byteInputBuffer)
                }
                "INT8" -> {
                    fillSignedRgbBytes(argbBitmap, inputWidth, inputHeight)
                    inputBuffers[0].writeInt8(byteInputBuffer)
                }
                else -> {
                    fillNormalizedFloats(argbBitmap, inputWidth, inputHeight)
                    inputBuffers[0].writeFloat(floatInputBuffer)
                }
            }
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
                timestampMs = timestampMs,
                labels = activeLabels
            )
        } catch (e: Throwable) {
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

    private data class InitializedModel(
        val model: CompiledModel,
        val inputs: List<TensorBuffer>,
        val outputs: List<TensorBuffer>,
        val acceleratorName: String
    )

    private fun initializeWithAcceleratorFallback(
        modelPath: String,
        preferGpu: Boolean,
        inputType: String,
        elementCount: Int
    ): InitializedModel {
        if (preferGpu) {
            val gpuAttempt = runCatching {
                createAndWarmUp(
                    modelPath = modelPath,
                    options = CompiledModel.Options(Accelerator.GPU, Accelerator.CPU),
                    acceleratorName = "GPU + CPU",
                    inputType = inputType,
                    elementCount = elementCount
                )
            }
            if (gpuAttempt.isSuccess) {
                return gpuAttempt.getOrThrow()
            }
            Log.w(TAG, "GPU delegate initialization or warm-up failed, falling back to CPU", gpuAttempt.exceptionOrNull())
        }
        return createAndWarmUp(
            modelPath = modelPath,
            options = CompiledModel.Options(Accelerator.CPU),
            acceleratorName = "CPU",
            inputType = inputType,
            elementCount = elementCount
        )
    }

    private fun createAndWarmUp(
        modelPath: String,
        options: CompiledModel.Options,
        acceleratorName: String,
        inputType: String,
        elementCount: Int
    ): InitializedModel {
        val model = CompiledModel.create(modelPath, options)
        var inputs: List<TensorBuffer> = emptyList()
        var outputs: List<TensorBuffer> = emptyList()
        try {
            inputs = model.createInputBuffers()
            outputs = model.createOutputBuffers()
            if (inputs.isEmpty() || outputs.size < 4) {
                error("Model must expose at least 1 input and 4 SSD/EfficientDet output tensors (boxes, classes, scores, count).")
            }
            when (inputType) {
                "UINT8", "INT8" -> inputs[0].writeInt8(ByteArray(elementCount))
                else -> inputs[0].writeFloat(FloatArray(elementCount))
            }
            model.run(inputs, outputs)
            return InitializedModel(model, inputs, outputs, acceleratorName)
        } catch (t: Throwable) {
            inputs.forEach { runCatching { it.close() } }
            outputs.forEach { runCatching { it.close() } }
            runCatching { model.close() }
            throw t
        }
    }

    private fun allocateReusableBuffers(w: Int, h: Int, type: String) {
        val pixelCount = w * h
        val elementCount = pixelCount * 3
        if (pixelBuffer.size != pixelCount) {
            pixelBuffer = IntArray(pixelCount)
        }
        if (type == "UINT8" || type == "INT8") {
            if (byteInputBuffer.size != elementCount) {
                byteInputBuffer = ByteArray(elementCount)
            }
            floatInputBuffer = FloatArray(0)
        } else {
            if (floatInputBuffer.size != elementCount) {
                floatInputBuffer = FloatArray(elementCount)
            }
            byteInputBuffer = ByteArray(0)
        }
    }

    private fun fillUnsignedRgbBytes(bitmap: Bitmap, w: Int, h: Int) {
        bitmap.getPixels(pixelBuffer, 0, w, 0, 0, w, h)
        val out = byteInputBuffer
        var j = 0
        for (i in pixelBuffer.indices) {
            val p = pixelBuffer[i]
            out[j++] = ((p shr 16) and 0xFF).toByte()
            out[j++] = ((p shr 8) and 0xFF).toByte()
            out[j++] = (p and 0xFF).toByte()
        }
    }

    private fun fillSignedRgbBytes(bitmap: Bitmap, w: Int, h: Int) {
        bitmap.getPixels(pixelBuffer, 0, w, 0, 0, w, h)
        val out = byteInputBuffer
        var j = 0
        for (i in pixelBuffer.indices) {
            val p = pixelBuffer[i]
            out[j++] = (((p shr 16) and 0xFF) - 128).toByte()
            out[j++] = (((p shr 8) and 0xFF) - 128).toByte()
            out[j++] = ((p and 0xFF) - 128).toByte()
        }
    }

    private fun fillNormalizedFloats(bitmap: Bitmap, w: Int, h: Int) {
        bitmap.getPixels(pixelBuffer, 0, w, 0, 0, w, h)
        val out = floatInputBuffer
        var j = 0
        for (i in pixelBuffer.indices) {
            val p = pixelBuffer[i]
            out[j++] = (((p shr 16) and 0xFF) - 127.5f) / 127.5f
            out[j++] = (((p shr 8) and 0xFF) - 127.5f) / 127.5f
            out[j++] = ((p and 0xFF) - 127.5f) / 127.5f
        }
    }

    private fun releaseInternal() {
        inputBuffers.forEach { runCatching { it.close() } }
        outputBuffers.forEach { runCatching { it.close() } }
        inputBuffers = emptyList()
        outputBuffers = emptyList()
        runCatching { compiledModel?.close() }
        compiledModel = null
        activePath = null
        pixelBuffer = IntArray(0)
        byteInputBuffer = ByteArray(0)
        floatInputBuffer = FloatArray(0)
    }
}
