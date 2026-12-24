package com.visionai.smartcamera.camera

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.CamcorderProfile
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.DynamicRange
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.visionai.smartcamera.data.media.MediaStoreRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "CameraControllerMgr"

data class CameraHardwareState(
    val isBound: Boolean = false,
    val isBackCamera: Boolean = true,
    val flashMode: Int = ImageCapture.FLASH_MODE_OFF,
    val torchEnabled: Boolean = false,
    val hasFlashUnit: Boolean = false,
    val zoomRatio: Float = 1.0f,
    val minZoomRatio: Float = 1.0f,
    val maxZoomRatio: Float = 1.0f,
    val exposureIndex: Int = 0,
    val exposureRange: IntRange = 0..0,
    val isRecording: Boolean = false,
    val recordingDurationSec: Long = 0L,
    val videoSupported: Boolean = true,
    val analysisFramesReceived: Long = 0L,
    val analysisFrameWidth: Int = 0,
    val analysisFrameHeight: Int = 0,
    val errorMessage: String? = null
)

class CameraControllerManager(
    private val context: Context,
    private val mediaStoreRepository: MediaStoreRepository
) {
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "visionai-camera-analysis").apply { isDaemon = true }
    }

    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var previewRef: Preview? = null
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var activeRecording: Recording? = null
    private var previewViewRef: PreviewView? = null
    private var boundLifecycleRef: LifecycleOwner? = null
    private var boundUseBackCamera: Boolean? = null

    private val isProcessingFrame = AtomicBoolean(false)
    @Volatile
    private var lastAnalyzedElapsedMs: Long = 0L
    @Volatile
    private var analysisFrameCount: Long = 0L
    @Volatile
    private var lastEmittedFrameW: Int = 0
    @Volatile
    private var lastEmittedFrameH: Int = 0
    @Volatile
    var targetInferenceFps: Int = 6
    @Volatile
    var canAcceptFrame: (() -> Boolean)? = null
    @Volatile
    var onFrameAvailable: ((Bitmap, Int, Long) -> Unit)? = null

    private val _hardwareState = MutableStateFlow(CameraHardwareState())
    val hardwareState: StateFlow<CameraHardwareState> = _hardwareState.asStateFlow()

    fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        useBackCamera: Boolean
    ) {
        if (camera != null &&
            boundLifecycleRef === lifecycleOwner &&
            previewViewRef === previewView &&
            boundUseBackCamera == useBackCamera &&
            _hardwareState.value.isBound
        ) {
            Log.d(TAG, "Skipping redundant bindCamera for same lifecycle/preview/lens")
            return
        }

        previewViewRef = previewView
        boundLifecycleRef = lifecycleOwner
        boundUseBackCamera = useBackCamera

        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                val provider = future.get()
                cameraProvider = provider

                val selector = if (useBackCamera) {
                    CameraSelector.DEFAULT_BACK_CAMERA
                } else {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                }

                if (!provider.hasCamera(selector)) {
                    _hardwareState.value = _hardwareState.value.copy(
                        isBound = false,
                        errorMessage = "Requested camera lens is unavailable on this device."
                    )
                    return@addListener
                }

                val displayRotation = previewView.display?.rotation ?: android.view.Surface.ROTATION_0
                val sharedAspectRatio = AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY

                val previewResolution = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(sharedAspectRatio)
                    .build()

                val preview = Preview.Builder()
                    .setResolutionSelector(previewResolution)
                    .setTargetRotation(displayRotation)
                    .build()
                    .apply {
                        surfaceProvider = previewView.surfaceProvider
                    }

                val imgCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setFlashMode(_hardwareState.value.flashMode)
                    .build()

                val targetCameraInfo = runCatching {
                    selector.filter(provider.availableCameraInfos).firstOrNull()
                }.getOrNull()
                val supportedQualities = targetCameraInfo?.let { resolveSupportedVideoQualities(it) }.orEmpty()
                val vidCapture = if (supportedQualities.isNotEmpty()) {
                    val recorder = Recorder.Builder()
                        .setQualitySelector(
                            QualitySelector.fromOrderedList(
                                supportedQualities,
                                FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
                            )
                        )
                        .build()
                    VideoCapture.withOutput(recorder)
                } else {
                    Log.i(
                        TAG,
                        "No usable video EncoderProfiles reported for lens back=$useBackCamera; " +
                            "binding preview, capture, and AI analysis without VideoCapture."
                    )
                    null
                }

                val analysisResolution = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(sharedAspectRatio)
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(1280, 960),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()

                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                    .setResolutionSelector(analysisResolution)
                    .setTargetRotation(displayRotation)
                    .build()
                    .apply {
                        setAnalyzer(analysisExecutor) { imageProxy ->
                            handleImageAnalysisFrame(imageProxy, useBackCamera)
                        }
                    }

                provider.unbindAll()
                var videoSupported = vidCapture != null
                val boundCamera = if (vidCapture != null) {
                    try {
                        provider.bindToLifecycle(
                            lifecycleOwner,
                            selector,
                            preview,
                            imgCapture,
                            vidCapture,
                            analysis
                        )
                    } catch (e: IllegalArgumentException) {
                        Log.w(TAG, "4-usecase bind failed, retrying without VideoCapture so AI ImageAnalysis stays active", e)
                        videoSupported = false
                        provider.unbindAll()
                        provider.bindToLifecycle(
                            lifecycleOwner,
                            selector,
                            preview,
                            imgCapture,
                            analysis
                        )
                    }
                } else {
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        selector,
                        preview,
                        imgCapture,
                        analysis
                    )
                }

                camera = boundCamera
                previewRef = preview
                imageCapture = imgCapture
                videoCapture = if (videoSupported) vidCapture else null
                imageAnalysis = analysis

                val camInfo = boundCamera.cameraInfo
                val zoomState = camInfo.zoomState.value
                val expRange = camInfo.exposureState.exposureCompensationRange
                _hardwareState.value = _hardwareState.value.copy(
                    isBound = true,
                    isBackCamera = useBackCamera,
                    hasFlashUnit = camInfo.hasFlashUnit(),
                    zoomRatio = zoomState?.zoomRatio ?: 1f,
                    minZoomRatio = zoomState?.minZoomRatio ?: 1f,
                    maxZoomRatio = zoomState?.maxZoomRatio ?: 1f,
                    exposureIndex = camInfo.exposureState.exposureCompensationIndex,
                    exposureRange = expRange.lower..expRange.upper,
                    videoSupported = videoSupported,
                    errorMessage = null
                )
                Log.i(
                    TAG,
                    "Camera bound successfully: back=$useBackCamera, videoSupported=$videoSupported, " +
                        "previewRes=${preview.resolutionInfo?.resolution}, analysisRes=${analysis.resolutionInfo?.resolution}, " +
                        "targetRot=$displayRotation"
                )

                if (_hardwareState.value.torchEnabled && camInfo.hasFlashUnit()) {
                    boundCamera.cameraControl.enableTorch(true)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Camera bind failed", e)
                boundLifecycleRef = null
                boundUseBackCamera = null
                _hardwareState.value = _hardwareState.value.copy(
                    isBound = false,
                    errorMessage = e.localizedMessage ?: "Unable to initialize camera."
                )
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun handleImageAnalysisFrame(imageProxy: ImageProxy, useBackCamera: Boolean) {
        try {
            val elapsedNow = SystemClock.elapsedRealtime()
            val minIntervalMs = (1000L / targetInferenceFps.coerceIn(1, 15))
            if (lastAnalyzedElapsedMs > 0L && (elapsedNow - lastAnalyzedElapsedMs) < minIntervalMs) {
                return
            }
            val callback = onFrameAvailable ?: return
            // Skip expensive YUV->ARGB conversion & rotation completely while downstream AI is busy
            if (canAcceptFrame?.invoke() == false) {
                return
            }
            if (!isProcessingFrame.compareAndSet(false, true)) {
                return
            }
            lastAnalyzedElapsedMs = elapsedNow
            val wallNowMs = System.currentTimeMillis()
            try {
                val rawBitmap = imageProxy.toBitmap()
                val rotation = imageProxy.imageInfo.rotationDegrees
                val rotated = rotateBitmapIfNeeded(rawBitmap, rotation, !useBackCamera)
                val count = ++analysisFrameCount
                val dimsChanged = rotated.width != lastEmittedFrameW || rotated.height != lastEmittedFrameH
                if (count == 1L || count % 30L == 0L) {
                    Log.d(
                        TAG,
                        "ImageAnalysis frame #$count: proxy=${imageProxy.width}x${imageProxy.height} " +
                            "fmt=${imageProxy.format} rot=$rotation -> bitmap=${rotated.width}x${rotated.height} " +
                            "cfg=${rotated.config}"
                    )
                }
                // Throttle StateFlow updates to avoid triggering redundant Compose recompositions every frame
                if (count == 1L || dimsChanged || count % 15L == 0L) {
                    lastEmittedFrameW = rotated.width
                    lastEmittedFrameH = rotated.height
                    _hardwareState.value = _hardwareState.value.copy(
                        analysisFramesReceived = count,
                        analysisFrameWidth = rotated.width,
                        analysisFrameHeight = rotated.height
                    )
                }
                callback(rotated, rotation, wallNowMs)
            } finally {
                isProcessingFrame.set(false)
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Frame analysis failure", t)
            _hardwareState.value = _hardwareState.value.copy(
                errorMessage = "Frame analysis failed: ${t.localizedMessage ?: t.javaClass.simpleName}"
            )
        } finally {
            imageProxy.close()
        }
    }

    /**
     * Rotates the analysis frame upright and mirrors front-camera frames horizontally
     * so normalized detection boxes already align with PreviewView's mirrored selfie feed.
     */
    private fun rotateBitmapIfNeeded(bitmap: Bitmap, rotationDegrees: Int, mirror: Boolean): Bitmap {
        if (rotationDegrees == 0 && !mirror) return bitmap
        val matrix = Matrix().apply {
            if (rotationDegrees != 0) postRotate(rotationDegrees.toFloat())
            if (mirror) postScale(-1f, 1f)
        }
        val transformed = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (transformed !== bitmap) bitmap.recycle()
        return transformed
    }

    fun capturePhoto(
        onSuccess: (Uri) -> Unit,
        onError: (String) -> Unit
    ) {
        val capture = imageCapture ?: run {
            onError("Camera is not ready for photo capture.")
            return
        }

        val (contentValues, legacyFile) = mediaStoreRepository.createImageOutputOptions()
        val outputOptions = when {
            contentValues != null -> ImageCapture.OutputFileOptions.Builder(
                context.contentResolver,
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                contentValues
            ).build()
            legacyFile != null -> ImageCapture.OutputFileOptions.Builder(legacyFile).build()
            else -> {
                onError("Unable to create storage target for photo.")
                return
            }
        }

        capture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    val savedUri = outputFileResults.savedUri
                        ?: legacyFile?.let { Uri.fromFile(it) }
                    if (savedUri != null) {
                        onSuccess(savedUri)
                    } else {
                        onError("Photo saved, but URI could not be resolved.")
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    Log.e(TAG, "Photo capture failed", exception)
                    onError(exception.localizedMessage ?: "Photo capture failed.")
                }
            }
        )
    }

    fun toggleVideoRecording(
        recordAudio: Boolean,
        onSaved: (Uri) -> Unit,
        onError: (String) -> Unit
    ) {
        val existing = activeRecording
        if (existing != null) {
            existing.stop()
            activeRecording = null
            return
        }

        val capture = videoCapture ?: run {
            val message = if (!_hardwareState.value.videoSupported) {
                "Video recording is unavailable on this camera."
            } else {
                "Video capture is not ready."
            }
            onError(message)
            return
        }

        val (contentValues, legacyFile) = mediaStoreRepository.createVideoOutputOptions()
        var pending = when {
            contentValues != null -> capture.output.prepareRecording(
                context,
                MediaStoreOutputOptions.Builder(
                    context.contentResolver,
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                ).setContentValues(contentValues).build()
            )
            legacyFile != null -> capture.output.prepareRecording(
                context,
                FileOutputOptions.Builder(legacyFile).build()
            )
            else -> {
                onError("Unable to create storage target for video.")
                return
            }
        }

        val hasAudioPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (recordAudio && hasAudioPerm) {
            pending = pending.withAudioEnabled()
        }

        activeRecording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
            when (event) {
                is VideoRecordEvent.Start -> {
                    _hardwareState.value = _hardwareState.value.copy(
                        isRecording = true,
                        recordingDurationSec = 0L
                    )
                }
                is VideoRecordEvent.Status -> {
                    val sec = TimeUnit.NANOSECONDS.toSeconds(event.recordingStats.recordedDurationNanos)
                    _hardwareState.value = _hardwareState.value.copy(recordingDurationSec = sec)
                }
                is VideoRecordEvent.Finalize -> {
                    activeRecording = null
                    _hardwareState.value = _hardwareState.value.copy(
                        isRecording = false,
                        recordingDurationSec = 0L
                    )
                    if (!event.hasError()) {
                        val uri = event.outputResults.outputUri
                        onSaved(uri)
                    } else {
                        onError("Video recording failed (error ${event.error}).")
                    }
                }
            }
        }
    }

    fun cycleFlashMode(): Int {
        val next = when (_hardwareState.value.flashMode) {
            ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_AUTO
            ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
            else -> ImageCapture.FLASH_MODE_OFF
        }
        imageCapture?.flashMode = next
        _hardwareState.value = _hardwareState.value.copy(flashMode = next)
        return next
    }

    fun toggleTorch(): Boolean {
        val cam = camera ?: return false
        if (!cam.cameraInfo.hasFlashUnit()) return false
        val next = !_hardwareState.value.torchEnabled
        cam.cameraControl.enableTorch(next)
        _hardwareState.value = _hardwareState.value.copy(torchEnabled = next)
        return next
    }

    fun setZoomRatio(ratio: Float) {
        val cam = camera ?: return
        val clamped = ratio.coerceIn(_hardwareState.value.minZoomRatio, _hardwareState.value.maxZoomRatio)
        cam.cameraControl.setZoomRatio(clamped)
        _hardwareState.value = _hardwareState.value.copy(zoomRatio = clamped)
    }

    fun setExposureIndex(index: Int) {
        val cam = camera ?: return
        val range = _hardwareState.value.exposureRange
        val clamped = index.coerceIn(range.first, range.last)
        cam.cameraControl.setExposureCompensationIndex(clamped)
        _hardwareState.value = _hardwareState.value.copy(exposureIndex = clamped)
    }

    fun updateTargetRotation(rotation: Int) {
        runCatching {
            previewRef?.targetRotation = rotation
            imageCapture?.targetRotation = rotation
            videoCapture?.targetRotation = rotation
            imageAnalysis?.targetRotation = rotation
            Log.d(TAG, "Updated CameraX targetRotation=$rotation without restarting camera")
        }
    }

    fun tapToFocus(x: Float, y: Float) {
        val cam = camera ?: return
        val pv = previewViewRef ?: return
        val point = pv.meteringPointFactory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
            .setAutoCancelDuration(3, TimeUnit.SECONDS)
            .build()
        cam.cameraControl.startFocusAndMetering(action)
    }

    fun unbind() {
        runCatching {
            activeRecording?.stop()
            activeRecording = null
            cameraProvider?.unbindAll()
        }
        camera = null
        previewRef = null
        boundLifecycleRef = null
        boundUseBackCamera = null
        analysisFrameCount = 0L
        lastAnalyzedElapsedMs = 0L
        lastEmittedFrameW = 0
        lastEmittedFrameH = 0
        _hardwareState.value = _hardwareState.value.copy(isBound = false, isRecording = false)
    }

    fun shutdown() {
        unbind()
        runCatching { analysisExecutor.shutdown() }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun resolveSupportedVideoQualities(cameraInfo: CameraInfo): List<Quality> {
        val cameraId = runCatching { Camera2CameraInfo.from(cameraInfo).cameraId }.getOrNull()
        if (cameraId == null) {
            // Non-Camera2 CameraInfo wrapper: fall back to CameraX capability query.
            return runCatching {
                Recorder.getVideoCapabilities(cameraInfo).getSupportedQualities(DynamicRange.SDR)
            }.getOrDefault(emptyList())
        }

        val probeIds = PREFERRED_CAMCORDER_QUALITIES + listOf(
            CamcorderProfile.QUALITY_HIGH,
            CamcorderProfile.QUALITY_LOW
        )
        val availableIds = probeIds.filterTo(LinkedHashSet()) { qualityId ->
            hasUsableVideoProfile(cameraId, qualityId)
        }

        if (availableIds.isEmpty()) {
            return emptyList()
        }

        val mapped = orderSupportedProfileKeys(availableIds).mapNotNull(::mapProfileIdToQuality)
        if (mapped.isNotEmpty()) {
            return mapped
        }

        return if (hasAnyFallbackProfile(availableIds)) {
            runCatching {
                Recorder.getVideoCapabilities(cameraInfo).getSupportedQualities(DynamicRange.SDR)
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
    }

    private fun hasUsableVideoProfile(cameraId: String, qualityId: Int): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val profiles = CamcorderProfile.getAll(cameraId, qualityId)
                profiles?.videoProfiles?.any { it != null && it.width > 0 && it.height > 0 } == true
            }.getOrDefault(false)
        } else {
            val numericId = cameraId.toIntOrNull() ?: return false
            runCatching {
                CamcorderProfile.hasProfile(numericId, qualityId)
            }.getOrDefault(false)
        }
    }

    companion object {
        val PREFERRED_CAMCORDER_QUALITIES: List<Int> = listOf(
            CamcorderProfile.QUALITY_720P,
            CamcorderProfile.QUALITY_1080P,
            CamcorderProfile.QUALITY_480P,
            CamcorderProfile.QUALITY_2160P
        )

        internal fun orderSupportedProfileKeys(availableProfileIds: Set<Int>): List<Int> {
            return PREFERRED_CAMCORDER_QUALITIES.filter { it in availableProfileIds }
        }

        internal fun hasAnyFallbackProfile(availableProfileIds: Set<Int>): Boolean {
            return CamcorderProfile.QUALITY_HIGH in availableProfileIds ||
                CamcorderProfile.QUALITY_LOW in availableProfileIds
        }

        private fun mapProfileIdToQuality(profileId: Int): Quality? = when (profileId) {
            CamcorderProfile.QUALITY_720P -> Quality.HD
            CamcorderProfile.QUALITY_1080P -> Quality.FHD
            CamcorderProfile.QUALITY_480P -> Quality.SD
            CamcorderProfile.QUALITY_2160P -> Quality.UHD
            else -> null
        }
    }
}
