package com.visionai.smartcamera.data.model

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import android.util.Log
import com.visionai.smartcamera.domain.logic.CocoLabels
import com.visionai.smartcamera.domain.logic.DetectionPostProcessor
import com.visionai.smartcamera.domain.model.InferenceResult
import com.visionai.smartcamera.domain.model.ModelStatus
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.TensorFlowLite
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.Executors

private const val TAG = "LiteRtObjectDetector"
private const val DEFAULT_MAX_DETECTIONS = 25
private const val EARLY_VEHICLE_MIN_CONF = 0.50f

/**
 * On-device object detector using org.tensorflow.lite.Interpreter bundled inside
 * LiteRT 2.3.0 (libLiteRt.so). Supports UINT8, INT8, and FLOAT32 4-output
 * EfficientDet-Lite / SSD MobileNet models with dynamic post-process shapes.
 *
 * Uses Interpreter instead of CompiledModel because CompiledModel's
 * TensorType.ElementType lacks UINT8 and fails/returns empty buffers on
 * EfficientDet-Lite0's dynamic TFLite_Detection_PostProcess output tensors.
 */
class LiteRtObjectDetector {

    private val inferenceExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "visionai-tflite-thread").apply { isDaemon = true }
    }
    private val inferenceDispatcher = inferenceExecutor.asCoroutineDispatcher()

    private var interpreter: Interpreter? = null
    private var gpuDelegate: AutoCloseable? = null
    private var modelMappedBuffer: MappedByteBuffer? = null
    private var inputWidth: Int = 320
    private var inputHeight: Int = 320
    private var inputDataType: DataType = DataType.UINT8
    private var inputScale: Float = 0f
    private var inputZeroPoint: Int = 0
    private var inputByteBuffer: ByteBuffer? = null

    private var outputBuffers: Array<ByteBuffer> = emptyArray()
    private var outputSlotMap: OutputSlotMap = OutputSlotMap()

    private var pixelBuffer: IntArray = IntArray(0)
    private var reusableScaledBitmap: Bitmap? = null
    private var reusableCanvas: Canvas? = null
    private val scalePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val contrastBoostPaint: Paint by lazy {
        Paint(Paint.FILTER_BITMAP_FLAG).apply {
            val contrast = 1.14f
            val brightness = 6f
            val translate = (-0.5f * contrast + 0.5f) * 255f + brightness
            colorFilter = ColorMatrixColorFilter(
                ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, translate,
                        0f, contrast, 0f, 0f, translate,
                        0f, 0f, contrast, 0f, translate,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
    }
    private val nightVisionPaint: Paint by lazy {
        Paint(Paint.FILTER_BITMAP_FLAG).apply {
            // Software shadow lift, mild contrast enhancement, and luminance boost (no IR/thermal claims)
            val contrast = 1.24f
            val brightness = 24f
            val translate = (-0.5f * contrast + 0.5f) * 255f + brightness
            colorFilter = ColorMatrixColorFilter(
                ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, translate,
                        0f, contrast * 1.06f, 0f, 0f, translate + 6f,
                        0f, 0f, contrast, 0f, translate,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
    }
    private val dstRect = Rect()
    private var activeLabels: List<String> = CocoLabels.EFFICIENTDET_COCO_90_LABELS
    private var activeAcceleratorName: String = "CPU"
    private var inputSpecSummary: String = ""
    private var outputSpecSummary: String = ""
    private var totalInferences: Long = 0L

    private data class OutputSlotMap(
        val boxesIdx: Int = 0,
        val classesIdx: Int = 1,
        val scoresIdx: Int = 2,
        val countIdx: Int = 3,
        val maxDetections: Int = DEFAULT_MAX_DETECTIONS
    )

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
            logWarn("loadModel called with blank path")
            return@withContext ModelStatus.NotInstalled
        }
        val file = File(modelPath)
        if (!file.exists() || !file.canRead()) {
            logError("Model file missing or unreadable: $modelPath")
            return@withContext ModelStatus.NotInstalled
        }

        val spec = TfliteModelInspector.inspectFile(file)
        if (!spec.isValidFlatBuffer) {
            val msg = "Model file is not a valid TFLite FlatBuffer (missing TFL3 header): ${file.name}"
            logError(msg)
            return@withContext ModelStatus.Error(msg)
        }

        activeLabels = labels.takeIf { it.isNotEmpty() }
            ?: spec.embeddedLabels.takeIf { it.isNotEmpty() }
            ?: CocoLabels.EFFICIENTDET_COCO_90_LABELS

        return@withContext try {
            val runtimeVersion = runCatching { TensorFlowLite.runtimeVersion() }.getOrDefault("unknown")
            val schemaVersion = runCatching { TensorFlowLite.schemaVersion() }.getOrDefault("unknown")
            Log.i(
                TAG,
                "Initializing TFLite/LiteRT interpreter: file=${file.name} (${file.length()} bytes), " +
                    "runtime=$runtimeVersion, schema=$schemaVersion, preferGpu=$preferGpu"
            )

            val mappedBuffer = tryMemoryMap(file)
            val (interp, accelName, activeGpu) = createInterpreterWithFallback(file, mappedBuffer, preferGpu)
            gpuDelegate = activeGpu
            interp.allocateTensors()

            val inCount = interp.inputTensorCount
            val outCount = interp.outputTensorCount
            if (inCount < 1 || outCount < 4) {
                interp.close()
                val msg = "Incompatible model tensors: inputs=$inCount, outputs=$outCount (need >=1 input and >=4 outputs)."
                Log.e(TAG, msg)
                return@withContext ModelStatus.Error(msg)
            }

            // Inspect ACTUAL runtime input tensor
            val inTensor = interp.getInputTensor(0)
            val inShape = inTensor.shape()
            inputDataType = inTensor.dataType()
            inputScale = inTensor.quantizationParams().scale
            inputZeroPoint = inTensor.quantizationParams().zeroPoint
            if (inShape.size == 4) {
                inputHeight = inShape[1].coerceAtLeast(1)
                inputWidth = inShape[2].coerceAtLeast(1)
            } else {
                inputWidth = if (spec.inputWidth > 0) spec.inputWidth else targetInputWidth
                inputHeight = if (spec.inputHeight > 0) spec.inputHeight else targetInputHeight
            }
            val expectedInputBytes = inTensor.numBytes().coerceAtLeast(
                inputWidth * inputHeight * 3 * inputDataType.byteSize()
            )
            inputSpecSummary = "${inputWidth}x$inputHeight ${inputDataType.name}"
            Log.i(
                TAG,
                "Runtime INPUT[0]: name=${inTensor.name()}, shape=${inShape.contentToString()}, " +
                    "dtype=${inputDataType.name}, numBytes=$expectedInputBytes, " +
                    "quant(scale=$inputScale, zp=$inputZeroPoint)"
            )

            // Log ACTUAL runtime output tensors before warm-up
            for (i in 0 until outCount) {
                val ot = interp.getOutputTensor(i)
                Log.i(
                    TAG,
                    "Runtime OUTPUT[$i] (pre-warmup): name=${ot.name()}, shape=${ot.shape().contentToString()}, " +
                        "dtype=${ot.dataType().name}, numBytes=${ot.numBytes()}, numElements=${ot.numElements()}"
                )
            }

            inputByteBuffer = ByteBuffer.allocateDirect(expectedInputBytes).order(ByteOrder.nativeOrder())
            pixelBuffer = IntArray(inputWidth * inputHeight)

            // Prepare dynamic-safe output buffers and run a real warm-up pass
            outputSlotMap = resolveOutputSlotMap(interp, outCount)
            outputBuffers = allocateOutputBuffers(interp, outCount, outputSlotMap)

            val outputMap = buildOutputMap(outputBuffers)
            inputByteBuffer?.clear()
            interp.runForMultipleInputsOutputs(arrayOf(inputByteBuffer), outputMap)

            // Re-inspect AFTER warm-up so dynamic shapes resolved by TFLite_Detection_PostProcess are captured
            outputSlotMap = resolveOutputSlotMap(interp, outCount)
            val resolvedOutputs = buildOutputSummary(interp, outCount)
            outputSpecSummary = resolvedOutputs
            Log.i(TAG, "Warm-up SUCCEEDED via $accelName. Post-warmup outputs: $resolvedOutputs")
            Log.i(
                TAG,
                "Output slot map: boxes=${outputSlotMap.boxesIdx}, classes=${outputSlotMap.classesIdx}, " +
                    "scores=${outputSlotMap.scoresIdx}, count=${outputSlotMap.countIdx}, maxDet=${outputSlotMap.maxDetections}, " +
                    "labels=${activeLabels.size}"
            )

            // Re-allocate exact buffers if shapes expanded during warm-up
            outputBuffers = allocateOutputBuffers(interp, outCount, outputSlotMap)

            interpreter = interp
            modelMappedBuffer = mappedBuffer
            activeAcceleratorName = accelName
            totalInferences = 0L

            val resolvedName = modelName.ifBlank {
                file.name.removePrefix("bundled_").removeSuffix(".tflite").replace('_', ' ')
            }
            val tensorSummary = "$inputSpecSummary → ${outCount}out (${outputSlotMap.maxDetections} max)"
            ModelStatus.Ready(
                accelerator = accelName,
                inputWidth = inputWidth,
                inputHeight = inputHeight,
                modelName = resolvedName,
                modelVersion = modelVersion,
                inputType = inputDataType.name,
                tensorSummary = tensorSummary
            )
        } catch (e: Throwable) {
            val detail = "${e.javaClass.simpleName}: ${e.localizedMessage ?: "TFLite initialization failed."}"
            Log.e(TAG, "Failed to initialize TFLite Interpreter: $detail", e)
            releaseInternal()
            ModelStatus.Error(detail)
        }
    }

    suspend fun detect(
        bitmap: Bitmap,
        confidenceThreshold: Float,
        maxDetections: Int,
        timestampMs: Long,
        earlyVehicleThreshold: Float? = null,
        enhanceContrast: Boolean = false,
        nightVisionEnabled: Boolean = false
    ): InferenceResult = withContext(inferenceDispatcher) {
        val interp = interpreter ?: return@withContext InferenceResult(
            detections = emptyList(),
            errorMessage = "Object detection interpreter is not initialized."
        )
        val inBuf = inputByteBuffer ?: return@withContext InferenceResult(
            detections = emptyList(),
            errorMessage = "Input tensor buffer is null."
        )
        if (outputBuffers.size < 4) {
            return@withContext InferenceResult(
                detections = emptyList(),
                errorMessage = "Expected 4 output buffers, got ${outputBuffers.size}."
            )
        }
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) {
            return@withContext InferenceResult(
                detections = emptyList(),
                errorMessage = "Skipped recycled or empty camera frame bitmap."
            )
        }

        val startNs = System.nanoTime()
        val needsFilter = nightVisionEnabled || enhanceContrast
        val activePaint = when {
            nightVisionEnabled -> nightVisionPaint
            enhanceContrast -> contrastBoostPaint
            else -> scalePaint
        }
        val argbBitmap = try {
            if (!needsFilter && bitmap.width == inputWidth && bitmap.height == inputHeight && bitmap.config == Bitmap.Config.ARGB_8888) {
                bitmap
            } else {
                val target = reusableScaledBitmap?.takeIf {
                    !it.isRecycled && it.width == inputWidth && it.height == inputHeight
                } ?: Bitmap.createBitmap(inputWidth, inputHeight, Bitmap.Config.ARGB_8888).also {
                    reusableScaledBitmap = it
                    reusableCanvas = Canvas(it)
                    dstRect.set(0, 0, inputWidth, inputHeight)
                }
                val canvas = reusableCanvas ?: Canvas(target).also { reusableCanvas = it }
                canvas.drawBitmap(bitmap, null, dstRect, activePaint)
                target
            }
        } catch (e: Throwable) {
            val msg = "Bitmap resize failed (${bitmap.width}x${bitmap.height}→${inputWidth}x$inputHeight): ${e.localizedMessage}"
            Log.e(TAG, msg, e)
            return@withContext InferenceResult(emptyList(), errorMessage = msg)
        }
        val scaled = argbBitmap

        return@withContext try {
            fillInputBuffer(argbBitmap, inputWidth, inputHeight, inBuf)
            val outputMap = buildOutputMap(outputBuffers)
            interp.runForMultipleInputsOutputs(arrayOf(inBuf), outputMap)

            val boxes = readFloatArray(outputBuffers[outputSlotMap.boxesIdx])
            var classes = readFloatArray(outputBuffers[outputSlotMap.classesIdx])
            var scores = readFloatArray(outputBuffers[outputSlotMap.scoresIdx])
            val counts = readFloatArray(outputBuffers[outputSlotMap.countIdx])

            val slotCount = minOf(scores.size, classes.size, boxes.size / 4)
            if (slotCount <= 0) {
                val msg = "Model returned empty output tensors: boxes=${boxes.size}, classes=${classes.size}, scores=${scores.size}, counts=${counts.size}"
                Log.e(TAG, msg)
                return@withContext InferenceResult(
                    detections = emptyList(),
                    inferenceTimeMs = (System.nanoTime() - startNs) / 1_000_000L,
                    inputSpec = inputSpecSummary,
                    outputSpec = outputSpecSummary,
                    errorMessage = msg
                )
            }

            // Runtime sanity check: if classes look like [0..1] probabilities and scores exceed 1.01, swap them.
            if (shouldSwapClassesAndScores(classes, scores, slotCount)) {
                Log.w(TAG, "Detected swapped classes/scores output order; auto-correcting.")
                val tmp = classes
                classes = scores
                scores = tmp
                outputSlotMap = outputSlotMap.copy(
                    classesIdx = outputSlotMap.scoresIdx,
                    scoresIdx = outputSlotMap.classesIdx
                )
            }

            val rawCount = counts.firstOrNull()?.toInt()?.coerceIn(0, slotCount) ?: slotCount
            val effectiveCount = if (rawCount > 0) rawCount else slotCount

            var topScore = 0f
            var topIdx = -1
            for (i in 0 until effectiveCount) {
                val s = scores[i]
                if (s.isFinite() && s > topScore) {
                    topScore = s
                    topIdx = classes[i].toInt()
                }
            }
            val topLabel = if (topIdx >= 0) CocoLabels.resolveLabel(topIdx, activeLabels) else ""

            val earlyVehicleThr = earlyVehicleThreshold?.coerceIn(0.45f, confidenceThreshold)
                ?: maxOf(EARLY_VEHICLE_MIN_CONF, (confidenceThreshold - 0.10f).coerceAtLeast(EARLY_VEHICLE_MIN_CONF))
                    .coerceAtMost(confidenceThreshold)
            val detections = DetectionPostProcessor.parseSsdOutputs(
                boxesFlat = boxes,
                classesFlat = classes,
                scoresFlat = scores,
                detectionCount = effectiveCount,
                confidenceThreshold = confidenceThreshold,
                maxDetections = maxDetections,
                timestampMs = timestampMs,
                labels = activeLabels,
                earlyVehicleThreshold = earlyVehicleThr
            )

            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            totalInferences++
            if (totalInferences == 1L || totalInferences % 15L == 0L || detections.isNotEmpty()) {
                val firstBox = detections.firstOrNull()?.boundingBox
                Log.d(
                    TAG,
                    "Frame #$totalInferences: src=${bitmap.width}x${bitmap.height} → $inputSpecSummary, " +
                        "${elapsedMs}ms, rawCount=$rawCount, top='$topLabel' (${(topScore * 100).toInt()}%), " +
                        "kept=${detections.size}/${effectiveCount} (thr=$confidenceThreshold)" +
                        (firstBox?.let {
                            " box=[${"%.2f".format(it.left)},${"%.2f".format(it.top)},${"%.2f".format(it.right)},${"%.2f".format(it.bottom)}]"
                        } ?: "")
                )
            }

            InferenceResult(
                detections = detections,
                inferenceTimeMs = elapsedMs,
                rawDetectionCount = effectiveCount,
                topRawScore = topScore,
                topRawLabel = topLabel,
                inputSpec = inputSpecSummary,
                outputSpec = outputSpecSummary,
                errorMessage = null
            )
        } catch (e: Throwable) {
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            val msg = "Inference error: ${e.javaClass.simpleName}: ${e.localizedMessage ?: "unknown"}"
            Log.e(TAG, msg, e)
            InferenceResult(
                detections = emptyList(),
                inferenceTimeMs = elapsedMs,
                inputSpec = inputSpecSummary,
                outputSpec = outputSpecSummary,
                errorMessage = msg
            )
        } finally {
            // Keep reusableScaledBitmap alive across frames to avoid GC spikes on low-RAM devices
            if (argbBitmap !== scaled && argbBitmap !== reusableScaledBitmap) argbBitmap.recycle()
            if (scaled !== bitmap && scaled !== reusableScaledBitmap) scaled.recycle()
        }
    }

    /**
     * Runs real warm-measured inference passes on the loaded interpreter's input buffer
     * and returns average latency in milliseconds per frame (or null if model is unloaded).
     */
    suspend fun benchmarkCurrentModel(iterations: Int = 5): Long? = withContext(inferenceDispatcher) {
        val interp = interpreter ?: return@withContext null
        val inBuf = inputByteBuffer ?: return@withContext null
        if (outputBuffers.size < 4) return@withContext null
        val runs = iterations.coerceIn(1, 10)
        return@withContext runCatching {
            val startNs = System.nanoTime()
            repeat(runs) {
                inBuf.rewind()
                val outMap = buildOutputMap(outputBuffers)
                interp.runForMultipleInputsOutputs(arrayOf(inBuf), outMap)
            }
            ((System.nanoTime() - startNs) / 1_000_000L) / runs
        }.getOrNull()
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

    private fun tryMemoryMap(file: File): MappedByteBuffer? = runCatching {
        FileInputStream(file).use { fis ->
            fis.channel.map(FileChannel.MapMode.READ_ONLY, 0L, file.length())
        }
    }.onFailure {
        Log.w(TAG, "Memory-mapping failed for ${file.name}, falling back to File load", it)
    }.getOrNull()

    private fun createInterpreterWithFallback(
        file: File,
        mappedBuffer: MappedByteBuffer?,
        preferGpu: Boolean
    ): Triple<Interpreter, String, AutoCloseable?> {
        if (preferGpu && !isRunningOnEmulator()) {
            val gpuAttempt = runCatching {
                val delegateClass = Class.forName("org.tensorflow.lite.gpu.GpuDelegate")
                val delegateIface = Class.forName("org.tensorflow.lite.Delegate")
                val addDelegateMethod = Interpreter.Options::class.java.getMethod("addDelegate", delegateIface)
                val delegate = delegateClass.getDeclaredConstructor().newInstance() as AutoCloseable
                val opts = Interpreter.Options()
                addDelegateMethod.invoke(opts, delegate)
                val interp = if (mappedBuffer != null) {
                    mappedBuffer.rewind()
                    Interpreter(mappedBuffer, opts)
                } else {
                    Interpreter(file, opts)
                }
                Triple(interp, "LiteRT GPU", delegate)
            }
            if (gpuAttempt.isSuccess) {
                Log.i(TAG, "LiteRT GPU delegate initialized successfully")
                return gpuAttempt.getOrThrow()
            } else {
                Log.i(
                    TAG,
                    "LiteRT 2.3.0 Interpreter GPU delegate unavailable for dynamic UINT8 post-process; using CPU (XNNPACK ×4)"
                )
            }
        } else if (preferGpu) {
            Log.i(TAG, "Skipping LiteRT GPU delegate probing on emulator; using CPU (XNNPACK ×4)")
        }

        // EfficientDet-Lite0 contains custom op TFLite_Detection_PostProcess with dynamic outputs,
        // which executes reliably on LiteRT's XNNPACK-accelerated CPU runtime.
        val xnnpackAttempt = runCatching {
            val opts = Interpreter.Options().apply {
                setNumThreads(4)
                setUseXNNPACK(true)
            }
            val interp = if (mappedBuffer != null) {
                mappedBuffer.rewind()
                Interpreter(mappedBuffer, opts)
            } else {
                Interpreter(file, opts)
            }
            Triple(interp, "CPU (XNNPACK ×4)", null)
        }
        if (xnnpackAttempt.isSuccess) return xnnpackAttempt.getOrThrow()

        Log.w(TAG, "XNNPACK init failed, retrying standard CPU interpreter", xnnpackAttempt.exceptionOrNull())
        val fallbackOpts = Interpreter.Options().apply {
            setNumThreads(2)
            setUseXNNPACK(false)
        }
        val interp = if (mappedBuffer != null) {
            mappedBuffer.rewind()
            Interpreter(mappedBuffer, fallbackOpts)
        } else {
            Interpreter(file, fallbackOpts)
        }
        return Triple(interp, "CPU (×2)", null)
    }

    private fun resolveOutputSlotMap(interp: Interpreter, outCount: Int): OutputSlotMap {
        var boxesIdx = -1
        var countIdx = -1
        val flatCandidates = mutableListOf<Pair<Int, Int>>() // (index, elements)

        for (i in 0 until outCount) {
            val t = interp.getOutputTensor(i)
            val shape = t.shape()
            val elems = t.numElements()
            when {
                shape.size == 3 && shape[2] == 4 -> boxesIdx = i
                shape.size == 2 && shape[1] == 4 && elems > 4 -> boxesIdx = i
                elems == 1 -> countIdx = i
                elems > 1 -> flatCandidates += i to elems
            }
        }

        if (boxesIdx == -1) boxesIdx = 0
        if (countIdx == -1) countIdx = 3.coerceAtMost(outCount - 1)

        val remaining = (0 until outCount).filter { it != boxesIdx && it != countIdx }
        val classesIdx = remaining.getOrNull(0) ?: 1
        val scoresIdx = remaining.getOrNull(1) ?: 2

        val boxElems = interp.getOutputTensor(boxesIdx).numElements()
        val inferredMaxDet = when {
            boxElems >= 4 -> boxElems / 4
            flatCandidates.isNotEmpty() -> flatCandidates.maxOf { it.second }
            else -> DEFAULT_MAX_DETECTIONS
        }.coerceIn(1, 100)

        return OutputSlotMap(
            boxesIdx = boxesIdx,
            classesIdx = classesIdx,
            scoresIdx = scoresIdx,
            countIdx = countIdx,
            maxDetections = inferredMaxDet
        )
    }

    private fun allocateOutputBuffers(
        interp: Interpreter,
        outCount: Int,
        slotMap: OutputSlotMap
    ): Array<ByteBuffer> {
        return Array(outCount) { i ->
            val tensor = interp.getOutputTensor(i)
            val minBytes = when (i) {
                slotMap.boxesIdx -> slotMap.maxDetections * 4 * Float.SIZE_BYTES
                slotMap.countIdx -> Float.SIZE_BYTES
                else -> slotMap.maxDetections * Float.SIZE_BYTES
            }
            val allocBytes = maxOf(tensor.numBytes(), minBytes)
            ByteBuffer.allocateDirect(allocBytes).order(ByteOrder.nativeOrder())
        }
    }

    private fun buildOutputMap(buffers: Array<ByteBuffer>): MutableMap<Int, Any> {
        val map = HashMap<Int, Any>(buffers.size)
        for (i in buffers.indices) {
            buffers[i].clear()
            map[i] = buffers[i]
        }
        return map
    }

    private fun readFloatArray(buffer: ByteBuffer): FloatArray {
        buffer.flip()
        val floatCount = buffer.remaining() / Float.SIZE_BYTES
        if (floatCount <= 0) return FloatArray(0)
        val out = FloatArray(floatCount)
        buffer.asFloatBuffer().get(out)
        return out
    }

    private fun buildOutputSummary(interp: Interpreter, outCount: Int): String = buildString {
        for (i in 0 until outCount) {
            val t = interp.getOutputTensor(i)
            if (i > 0) append(", ")
            append("#$i:${t.shape().contentToString()} ${t.dataType().name}")
        }
    }

    private fun fillInputBuffer(bitmap: Bitmap, w: Int, h: Int, outBuffer: ByteBuffer) {
        if (pixelBuffer.size != w * h) {
            pixelBuffer = IntArray(w * h)
        }
        bitmap.getPixels(pixelBuffer, 0, w, 0, 0, w, h)
        outBuffer.clear()

        when (inputDataType) {
            DataType.UINT8 -> {
                for (i in pixelBuffer.indices) {
                    val p = pixelBuffer[i]
                    outBuffer.put(((p shr 16) and 0xFF).toByte())
                    outBuffer.put(((p shr 8) and 0xFF).toByte())
                    outBuffer.put((p and 0xFF).toByte())
                }
            }
            DataType.INT8 -> {
                val useQuant = inputScale > 0f
                for (i in pixelBuffer.indices) {
                    val p = pixelBuffer[i]
                    val r = (p shr 16) and 0xFF
                    val g = (p shr 8) and 0xFF
                    val b = p and 0xFF
                    if (useQuant) {
                        outBuffer.put(((r / inputScale) + inputZeroPoint).toInt().coerceIn(-128, 127).toByte())
                        outBuffer.put(((g / inputScale) + inputZeroPoint).toInt().coerceIn(-128, 127).toByte())
                        outBuffer.put(((b / inputScale) + inputZeroPoint).toInt().coerceIn(-128, 127).toByte())
                    } else {
                        outBuffer.put((r - 128).toByte())
                        outBuffer.put((g - 128).toByte())
                        outBuffer.put((b - 128).toByte())
                    }
                }
            }
            else -> {
                for (i in pixelBuffer.indices) {
                    val p = pixelBuffer[i]
                    outBuffer.putFloat((((p shr 16) and 0xFF) - 127.5f) / 127.5f)
                    outBuffer.putFloat((((p shr 8) and 0xFF) - 127.5f) / 127.5f)
                    outBuffer.putFloat(((p and 0xFF) - 127.5f) / 127.5f)
                }
            }
        }
        outBuffer.flip()
    }

    private fun releaseInternal() {
        runCatching { interpreter?.close() }
        interpreter = null
        runCatching { gpuDelegate?.close() }
        gpuDelegate = null
        modelMappedBuffer = null
        inputByteBuffer = null
        outputBuffers = emptyArray()
        pixelBuffer = IntArray(0)
        runCatching { reusableScaledBitmap?.takeIf { !it.isRecycled }?.recycle() }
        reusableScaledBitmap = null
        reusableCanvas = null
        inputSpecSummary = ""
        outputSpecSummary = ""
        totalInferences = 0L
    }

    private fun logWarn(msg: String, t: Throwable? = null) {
        runCatching { if (t != null) Log.w(TAG, msg, t) else Log.w(TAG, msg) }
    }

    private fun logError(msg: String, t: Throwable? = null) {
        runCatching { if (t != null) Log.e(TAG, msg, t) else Log.e(TAG, msg) }
    }

    companion object {
        fun shouldSwapClassesAndScores(
            classes: FloatArray,
            scores: FloatArray,
            count: Int
        ): Boolean {
            if (count <= 0) return false
            var classesAllUnitRange = true
            var scoresHasClassIndex = false
            for (i in 0 until minOf(count, classes.size, scores.size)) {
                val c = classes[i]
                val s = scores[i]
                if (c < -0.01f || c > 1.01f) classesAllUnitRange = false
                if (s > 1.01f && s <= 200f) scoresHasClassIndex = true
            }
            return classesAllUnitRange && scoresHasClassIndex
        }
        private fun isRunningOnEmulator(): Boolean {
            val fingerprint = Build.FINGERPRINT.orEmpty().lowercase()
            val model = Build.MODEL.orEmpty().lowercase()
            val hardware = Build.HARDWARE.orEmpty().lowercase()
            val product = Build.PRODUCT.orEmpty().lowercase()
            return fingerprint.startsWith("generic") ||
                fingerprint.startsWith("unknown") ||
                model.contains("google_sdk") ||
                model.contains("emulator") ||
                model.contains("android sdk built for") ||
                hardware.contains("goldfish") ||
                hardware.contains("ranchu") ||
                product.contains("sdk_gphone") ||
                product.contains("vbox86p") ||
                product.contains("emulator")
        }
    }
}
