package com.visionai.smartcamera.ui.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.camera.view.PreviewView
import com.visionai.smartcamera.camera.CameraControllerManager
import com.visionai.smartcamera.camera.CameraHardwareState
import com.visionai.smartcamera.data.ai.CloudAiRepository
import com.visionai.smartcamera.data.ai.CloudAiResult
import com.visionai.smartcamera.data.ai.DisabledCloudAiRepository
import com.visionai.smartcamera.data.media.MediaStoreRepository
import com.visionai.smartcamera.data.memory.BackupImportSummary
import com.visionai.smartcamera.data.memory.MemoryImageStorage
import com.visionai.smartcamera.data.memory.MemorySettings
import com.visionai.smartcamera.data.memory.StorageUsageInfo
import com.visionai.smartcamera.data.memory.VisionMemoryDatabase
import com.visionai.smartcamera.data.memory.VisualMemoryRecord
import com.visionai.smartcamera.data.memory.VisualMemoryRepository
import com.visionai.smartcamera.data.model.LiteRtObjectDetector
import com.visionai.smartcamera.data.model.ModelRepository
import com.visionai.smartcamera.data.ocr.MlKitOcrEngine
import com.visionai.smartcamera.data.ocr.RoadSignScanner
import com.visionai.smartcamera.data.preferences.SettingsRepository
import com.visionai.smartcamera.data.voice.HindiVoiceAssistant
import com.visionai.smartcamera.data.voice.VoiceAssistantState
import com.visionai.smartcamera.data.voice.VoiceProfile
import com.visionai.smartcamera.domain.logic.AlertPriority
import com.visionai.smartcamera.domain.logic.AnnouncementDeduplicator
import com.visionai.smartcamera.domain.logic.CameraMotionEstimator
import com.visionai.smartcamera.domain.logic.DashcamKinematicsEngine
import com.visionai.smartcamera.domain.logic.DetectionVerifier
import com.visionai.smartcamera.domain.logic.HorizonState
import com.visionai.smartcamera.domain.logic.LongRangeRoiMerger
import com.visionai.smartcamera.domain.logic.MemoryEventRecorder
import com.visionai.smartcamera.domain.logic.MemoryQueryEngine
import com.visionai.smartcamera.domain.logic.MemoryQueryResult
import com.visionai.smartcamera.domain.logic.NightVisionEngine
import com.visionai.smartcamera.domain.logic.NightVisionState
import com.visionai.smartcamera.domain.logic.ObjectTracker
import com.visionai.smartcamera.domain.logic.OrientationLockMode
import com.visionai.smartcamera.domain.logic.PerClassCooldowns
import com.visionai.smartcamera.domain.logic.SceneUnderstandingEngine
import com.visionai.smartcamera.domain.logic.SpeedLimitSignDetector
import com.visionai.smartcamera.domain.logic.SpeedLimitState
import com.visionai.smartcamera.domain.logic.VoiceAlertQueue
import com.visionai.smartcamera.domain.logic.VoiceCommand
import com.visionai.smartcamera.domain.logic.VoiceCommandParser
import com.visionai.smartcamera.domain.model.AppSettings
import com.visionai.smartcamera.domain.model.CameraCalibrationConfig
import com.visionai.smartcamera.domain.model.CapturedMediaItem
import com.visionai.smartcamera.domain.model.DashcamHazard
import com.visionai.smartcamera.domain.model.DetectionDiagnosticEntry
import com.visionai.smartcamera.domain.model.HudMode
import com.visionai.smartcamera.domain.model.InstalledModelInfo
import com.visionai.smartcamera.domain.model.ModelStatus
import com.visionai.smartcamera.domain.model.OcrScanResult
import com.visionai.smartcamera.domain.model.OcrScriptFilter
import com.visionai.smartcamera.domain.model.PerformancePreset
import com.visionai.smartcamera.domain.model.PrivacySettings
import com.visionai.smartcamera.domain.model.SceneAnalysis
import com.visionai.smartcamera.domain.model.SceneConditionMetrics
import com.visionai.smartcamera.domain.model.SceneEnvironment
import com.visionai.smartcamera.domain.model.TrackedObject
import com.visionai.smartcamera.domain.model.VehicleTelemetry
import com.visionai.smartcamera.domain.model.VoiceSettings
import com.visionai.smartcamera.sensors.CompassState
import com.visionai.smartcamera.sensors.DeviceHealthMonitor
import com.visionai.smartcamera.sensors.DeviceHealthState
import com.visionai.smartcamera.sensors.DeviceLocationMonitor
import com.visionai.smartcamera.sensors.DeviceSensorMonitor
import com.visionai.smartcamera.sensors.GpsTelemetryState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "VisionViewModel"

sealed interface NavigationCommand {
    data object OpenCamera : NavigationCommand
    data object OpenDashcam : NavigationCommand
    data object OpenOcr : NavigationCommand
    data object OpenMemory : NavigationCommand
}

data class LiveDetectionFrame(
    val tracks: List<TrackedObject> = emptyList(),
    val telemetries: List<VehicleTelemetry> = emptyList(),
    val hazards: List<DashcamHazard> = emptyList(),
    val frameWidth: Int = 0,
    val frameHeight: Int = 0,
    val timestampMs: Long = 0L
)

class VisionViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext: Context = application.applicationContext
    val settingsRepository = SettingsRepository(appContext)
    val modelRepository = ModelRepository(appContext)
    val mediaStoreRepository = MediaStoreRepository(appContext)
    private val objectDetector = LiteRtObjectDetector()
    private val ocrEngine = MlKitOcrEngine()
    private val cloudAiRepository: CloudAiRepository = DisabledCloudAiRepository()
    private val voiceAssistant = HindiVoiceAssistant(appContext)
    private val cameraManager = CameraControllerManager(appContext, mediaStoreRepository)
    private val sensorMonitor = DeviceSensorMonitor(appContext)
    private val healthMonitor = DeviceHealthMonitor(appContext)
    private val locationMonitor = DeviceLocationMonitor(appContext)
    private val voiceAlertQueue = VoiceAlertQueue()

    private val tracker = ObjectTracker(
        iouMatchThreshold = 0.25f,
        maxMissedFrames = 5,
        maxCoastFrames = 2,
        minHitsToCoast = 2,
        maxCoastAgeMs = 450L
    )
    private val deduplicator = AnnouncementDeduplicator()
    private val dashcamEngine = DashcamKinematicsEngine()
    private val cameraMotionEstimator = CameraMotionEstimator()

    private val memoryDb = VisionMemoryDatabase.getInstance(appContext)
    private val memoryImageStorage = MemoryImageStorage(appContext)
    val memoryRepository = VisualMemoryRepository(appContext, memoryDb.visualMemoryDao(), memoryImageStorage)
    private val memoryEventRecorder = MemoryEventRecorder()
    private val sessionId: String = "sess_${UUID.randomUUID().toString().take(8)}"
    private val sessionLabel: String = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date())
    @Volatile
    private var activeSourceMode: String = "CAMERA"

    val appSettings: StateFlow<AppSettings> = settingsRepository.appSettings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val voiceSettings: StateFlow<VoiceSettings> = settingsRepository.voiceSettings
        .stateIn(viewModelScope, SharingStarted.Eagerly, VoiceSettings())

    val privacySettings: StateFlow<PrivacySettings> = settingsRepository.privacySettings
        .stateIn(viewModelScope, SharingStarted.Eagerly, PrivacySettings())

    val calibrationConfig: StateFlow<CameraCalibrationConfig> = settingsRepository.calibrationConfig
        .stateIn(viewModelScope, SharingStarted.Eagerly, CameraCalibrationConfig())

    val memorySettings: StateFlow<MemorySettings> = settingsRepository.memorySettings
        .stateIn(viewModelScope, SharingStarted.Eagerly, MemorySettings())

    val memoryRecords: StateFlow<List<VisualMemoryRecord>> = memoryRepository.allRecordsNewest
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val cameraState: StateFlow<CameraHardwareState> = cameraManager.hardwareState
    val voiceState: StateFlow<VoiceAssistantState> = voiceAssistant.state
    val horizonState: StateFlow<HorizonState> = sensorMonitor.horizonState
    val compassState: StateFlow<CompassState> = sensorMonitor.compassState
    val deviceHealth: StateFlow<DeviceHealthState> = healthMonitor.healthState
    val gpsState: StateFlow<GpsTelemetryState> = locationMonitor.gpsState

    val previousModelId: StateFlow<String?> = settingsRepository.previousModelId
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val perModeModels: StateFlow<Triple<String?, String?, String?>> = settingsRepository.perModeModelIds
        .stateIn(viewModelScope, SharingStarted.Eagerly, Triple(null, null, null))

    private val _activeHudMode = MutableStateFlow(HudMode.DASHCAM)
    val activeHudMode: StateFlow<HudMode> = _activeHudMode.asStateFlow()

    private val _benchmarkResultMs = MutableStateFlow<Long?>(null)
    val benchmarkResultMs: StateFlow<Long?> = _benchmarkResultMs.asStateFlow()

    private val _benchmarkRunning = MutableStateFlow(false)
    val benchmarkRunning: StateFlow<Boolean> = _benchmarkRunning.asStateFlow()

    @Volatile
    private var lastOcrTickMs: Long = 0L
    @Volatile
    private var lastSpeedLimitScanMs: Long = 0L
    private val isSpeedLimitScanBusy = AtomicBoolean(false)

    private val _speedLimitState = MutableStateFlow(SpeedLimitState())
    val speedLimitState: StateFlow<SpeedLimitState> = _speedLimitState.asStateFlow()
    private var lastAnnouncedSpeedLimitKmh: Int? = null

    private val _nightVisionState = MutableStateFlow(NightVisionState())
    val nightVisionState: StateFlow<NightVisionState> = _nightVisionState.asStateFlow()
    private var savedExposureBeforeNightVision: Int = 0
    @Volatile
    private var lastLowLightSuggestedMs: Long = 0L

    private val _orientationLockMode = MutableStateFlow(OrientationLockMode.AUTO)
    val orientationLockMode: StateFlow<OrientationLockMode> = _orientationLockMode.asStateFlow()

    private val _modelStatus = MutableStateFlow<ModelStatus>(ModelStatus.NotInstalled)
    val modelStatus: StateFlow<ModelStatus> = _modelStatus.asStateFlow()

    private val _installedModels = MutableStateFlow<List<InstalledModelInfo>>(emptyList())
    val installedModels: StateFlow<List<InstalledModelInfo>> = _installedModels.asStateFlow()

    private val _isScanningEnabled = MutableStateFlow(true)
    val isScanningEnabled: StateFlow<Boolean> = _isScanningEnabled.asStateFlow()

    private val _liveFrame = MutableStateFlow(LiveDetectionFrame())
    val liveFrame: StateFlow<LiveDetectionFrame> = _liveFrame.asStateFlow()

    private val _trackedObjects = MutableStateFlow<List<TrackedObject>>(emptyList())
    val trackedObjects: StateFlow<List<TrackedObject>> = _trackedObjects.asStateFlow()

    private val _sceneAnalysis = MutableStateFlow(
        SceneAnalysis(
            environment = SceneEnvironment.UNKNOWN,
            peopleCount = 0,
            vehicleCount = 0,
            totalObjects = 0,
            visibleLabels = emptyList(),
            spatialRelationships = emptyList(),
            activityHypotheses = emptyList(),
            isModelActive = false,
            timestampMs = 0L
        )
    )
    val sceneAnalysis: StateFlow<SceneAnalysis> = _sceneAnalysis.asStateFlow()

    private val _vehicleTelemetries = MutableStateFlow<List<VehicleTelemetry>>(emptyList())
    val vehicleTelemetries: StateFlow<List<VehicleTelemetry>> = _vehicleTelemetries.asStateFlow()

    private val _dashcamHazards = MutableStateFlow<List<DashcamHazard>>(emptyList())
    val dashcamHazards: StateFlow<List<DashcamHazard>> = _dashcamHazards.asStateFlow()

    private val _sceneConditions = MutableStateFlow(SceneConditionMetrics())
    val sceneConditions: StateFlow<SceneConditionMetrics> = _sceneConditions.asStateFlow()

    private val _measuredFps = MutableStateFlow(0f)
    val measuredFps: StateFlow<Float> = _measuredFps.asStateFlow()

    private val _analysisFrameSize = MutableStateFlow(0 to 0)
    val analysisFrameSize: StateFlow<Pair<Int, Int>> = _analysisFrameSize.asStateFlow()

    private val _lastInferenceError = MutableStateFlow<String?>(null)
    val lastInferenceError: StateFlow<String?> = _lastInferenceError.asStateFlow()

    private val _lastInferenceMs = MutableStateFlow(0L)
    val lastInferenceMs: StateFlow<Long> = _lastInferenceMs.asStateFlow()

    private val _framesAnalyzed = MutableStateFlow(0L)
    val framesAnalyzed: StateFlow<Long> = _framesAnalyzed.asStateFlow()

    private val _topRawScore = MutableStateFlow(0f)
    val topRawScore: StateFlow<Float> = _topRawScore.asStateFlow()

    private val _topRawLabel = MutableStateFlow("")
    val topRawLabel: StateFlow<String> = _topRawLabel.asStateFlow()

    private val _detectionDiagnostics = MutableStateFlow<List<DetectionDiagnosticEntry>>(emptyList())
    val detectionDiagnostics: StateFlow<List<DetectionDiagnosticEntry>> = _detectionDiagnostics.asStateFlow()

    private val _ocrResult = MutableStateFlow<OcrScanResult?>(null)
    val ocrResult: StateFlow<OcrScanResult?> = _ocrResult.asStateFlow()

    private val _ocrScriptFilter = MutableStateFlow(OcrScriptFilter.BOTH)
    val ocrScriptFilter: StateFlow<OcrScriptFilter> = _ocrScriptFilter.asStateFlow()

    private val _ocrBusy = MutableStateFlow(false)
    val ocrBusy: StateFlow<Boolean> = _ocrBusy.asStateFlow()

    private val _ocrLiveMode = MutableStateFlow(false)
    val ocrLiveMode: StateFlow<Boolean> = _ocrLiveMode.asStateFlow()

    private val _mediaItems = MutableStateFlow<List<CapturedMediaItem>>(emptyList())
    val mediaItems: StateFlow<List<CapturedMediaItem>> = _mediaItems.asStateFlow()

    private val _cloudAiMessage = MutableStateFlow<String?>(null)
    val cloudAiMessage: StateFlow<String?> = _cloudAiMessage.asStateFlow()

    private val _statusToast = MutableStateFlow<String?>(null)
    val statusToast: StateFlow<String?> = _statusToast.asStateFlow()

    private val _memoryQueryResult = MutableStateFlow<MemoryQueryResult?>(null)
    val memoryQueryResult: StateFlow<MemoryQueryResult?> = _memoryQueryResult.asStateFlow()

    private val _storageUsage = MutableStateFlow(StorageUsageInfo())
    val storageUsage: StateFlow<StorageUsageInfo> = _storageUsage.asStateFlow()

    private val _memoryBusy = MutableStateFlow(false)
    val memoryBusy: StateFlow<Boolean> = _memoryBusy.asStateFlow()

    private val _navCommands = MutableSharedFlow<NavigationCommand>(extraBufferCapacity = 4)
    val navCommands: SharedFlow<NavigationCommand> = _navCommands.asSharedFlow()

    private val frameLock = Any()
    private val isProcessingFrame = AtomicBoolean(false)
    private var latestFrameBitmap: Bitmap? = null
    @Volatile
    private var latestFrameRotation: Int = 0
    @Volatile
    private var lastFrameElapsedMs: Long = 0L
    @Volatile
    private var wasTrackingEnabled: Boolean = true

    init {
        sensorMonitor.start()
        healthMonitor.start()
        locationMonitor.start()
        viewModelScope.launch(Dispatchers.Default) {
            while (true) {
                delay(2000L)
                healthMonitor.refreshSystemMetrics()
                locationMonitor.refreshStaleness()
            }
        }
        viewModelScope.launch {
            combine(
                settingsRepository.activeModelId,
                appSettings,
                deviceHealth,
                _activeHudMode,
                perModeModels
            ) { globalModelId, settings, health, hudMode, modeModels ->
                val effectiveFps = if (settings.thermalAutoThrottle) {
                    minOf(settings.inferenceFps, health.recommendedMaxFps)
                } else {
                    settings.inferenceFps
                }
                cameraManager.targetInferenceFps = effectiveFps.coerceIn(1, 15)
                val effectiveModelId = when (hudMode) {
                    HudMode.DASHBOARD -> modeModels.first ?: globalModelId
                    HudMode.DASHCAM -> modeModels.second ?: globalModelId
                    HudMode.OCR_SCAN -> modeModels.third ?: globalModelId
                }
                val allowGpu = settings.useGpuAcceleration && !(settings.thermalAutoThrottle && health.forceCpuFallback)
                effectiveModelId to allowGpu
            }
                .distinctUntilChanged()
                .collect { (modelId, useGpu) ->
                    refreshAndLoadModels(modelId, useGpu)
                }
        }
        viewModelScope.launch {
            voiceSettings
                .collect { vs ->
                    voiceAssistant.applyConfiguration(
                        profile = vs.voiceProfile,
                        pitch = vs.voicePitch,
                        speechRate = vs.speechRate,
                        roboticCharacterEnabled = vs.roboticCharacterEnabled,
                        preferHindi = vs.preferHindiLanguage,
                        preferredVoiceName = vs.preferredVoiceName,
                        preferredEnginePackage = vs.preferredEnginePackage
                    )
                }
        }
        refreshGallery()
        setupCameraFrameCallback()
        viewModelScope.launch(Dispatchers.IO) {
            val ms = settingsRepository.memorySettings.first()
            if (ms.autoCleanupEnabled) {
                val removed = runCatching {
                    memoryRepository.runCleanupOlderThanDays(ms.autoCleanupDays)
                }.getOrDefault(0)
                if (removed > 0) {
                    Log.i(TAG, "Auto-cleanup removed $removed visual memory record(s)")
                }
            }
            refreshStorageUsageInternal()
        }
    }

    private fun setupCameraFrameCallback() {
        cameraManager.canAcceptFrame = { !isProcessingFrame.get() }
        cameraManager.onFrameAvailable = { bitmap, rotation, timestampMs ->
            if (!isProcessingFrame.compareAndSet(false, true)) {
                if (!bitmap.isRecycled) bitmap.recycle()
            } else {
                val elapsedNow = SystemClock.elapsedRealtime()
                val prevElapsed = lastFrameElapsedMs
                if (prevElapsed > 0L && elapsedNow > prevElapsed) {
                    val instantFps = 1000f / (elapsedNow - prevElapsed)
                    _measuredFps.value = (_measuredFps.value * 0.7f) + (instantFps * 0.3f)
                }
                lastFrameElapsedMs = elapsedNow

                synchronized(frameLock) {
                    val oldBitmap = latestFrameBitmap
                    latestFrameBitmap = bitmap
                    latestFrameRotation = rotation
                    if (oldBitmap != null && oldBitmap !== bitmap && !oldBitmap.isRecycled) {
                        oldBitmap.recycle()
                    }
                }
                val frameW = bitmap.width
                val frameH = bitmap.height

                viewModelScope.launch {
                    try {
                        processFrame(bitmap, rotation, timestampMs, frameW, frameH)
                    } finally {
                        isProcessingFrame.set(false)
                    }
                }
            }
        }
    }

    private suspend fun processFrame(
        bitmap: Bitmap,
        rotation: Int,
        timestampMs: Long,
        frameWidth: Int = bitmap.width,
        frameHeight: Int = bitmap.height
    ) {
        val shouldRunLiveOcr = (_ocrLiveMode.value || _activeHudMode.value == HudMode.OCR_SCAN) &&
            !_ocrBusy.value && (timestampMs - lastOcrTickMs) >= 950L
        if (shouldRunLiveOcr) {
            lastOcrTickMs = timestampMs
            runOcrOnBitmap(bitmap, 0)
        } else if (_isScanningEnabled.value &&
            !_ocrBusy.value &&
            (timestampMs - lastSpeedLimitScanMs) >= 1200L &&
            isSpeedLimitScanBusy.compareAndSet(false, true)
        ) {
            lastSpeedLimitScanMs = timestampMs
            val signBitmapCopy = runCatching {
                if (!bitmap.isRecycled) bitmap.copy(Bitmap.Config.ARGB_8888, false) else null
            }.getOrNull()
            if (signBitmapCopy != null) {
                val signBoxesSnapshot = _trackedObjects.value
                    .filter { it.category == com.visionai.smartcamera.domain.model.ObjectCategory.TRAFFIC_SIGN }
                    .map { it.boundingBox }
                viewModelScope.launch(Dispatchers.Default) {
                    try {
                        scanSpeedLimitSignFromBitmap(signBitmapCopy, signBoxesSnapshot, timestampMs)
                    } finally {
                        if (!signBitmapCopy.isRecycled) signBitmapCopy.recycle()
                        isSpeedLimitScanBusy.set(false)
                    }
                }
            } else {
                isSpeedLimitScanBusy.set(false)
            }
        }

        val currentStatus = _modelStatus.value
        val modelReady = currentStatus is ModelStatus.Ready
        if (!_isScanningEnabled.value || !modelReady) {
            clearLiveDetections()
            _sceneAnalysis.value = SceneUnderstandingEngine.analyze(
                tracks = emptyList(),
                isModelActive = modelReady,
                timestampMs = timestampMs
            )
            return
        }

        val settings = appSettings.value
        val motionMetrics = sampleSceneConditions(bitmap, timestampMs)
        val nvEnabled = _nightVisionState.value.enabled
        val nvBoost = if (nvEnabled) {
            NightVisionEngine.recommendedExposureIndex(cameraState.value.exposureRange, motionMetrics.isLowLight)
        } else {
            0
        }
        _nightVisionState.value = NightVisionEngine.buildState(
            enabled = nvEnabled,
            meanLuminance = motionMetrics.meanLuminance,
            isLowLight = motionMetrics.isLowLight,
            exposureBoostApplied = nvBoost
        )
        if (NightVisionEngine.shouldSuggestLowLight(
                isLowLight = motionMetrics.isLowLight,
                nightVisionEnabled = nvEnabled,
                nowMs = timestampMs,
                lastSuggestedMs = lastLowLightSuggestedMs
            )
        ) {
            lastLowLightSuggestedMs = timestampMs
            val vs = voiceSettings.value
            if (vs.ttsEnabled) {
                voiceAssistant.speakAlert(
                    text = VoiceAlertQueue.formatLowLightSuggestion(),
                    priority = AlertPriority.NORMAL_SCENE,
                    speechRate = vs.speechRate,
                    preferHindi = vs.preferHindiLanguage
                )
            }
        }

        val rawFloor = (settings.confidenceThreshold - DetectionVerifier.POSSIBLE_FLOOR_MARGIN)
            .coerceAtLeast(0.45f)
        val earlyFloor = (settings.confidenceThreshold - 0.12f).coerceAtLeast(0.50f)
        val fullResult = objectDetector.detect(
            bitmap = bitmap,
            confidenceThreshold = rawFloor,
            earlyVehicleThreshold = earlyFloor,
            maxDetections = settings.maxDetections,
            timestampMs = timestampMs,
            enhanceContrast = motionMetrics.isLowLight && !nvEnabled,
            nightVisionEnabled = nvEnabled
        )
        var combinedDetections = fullResult.detections
        var totalInferenceMs = fullResult.inferenceTimeMs

        // Long-Range horizon-ROI zoomed crop (~2.4x magnification) for distant vehicles up to ~50m
        if (settings.longRangeRoiEnabled && fullResult.errorMessage == null && !bitmap.isRecycled && bitmap.width >= 320 && bitmap.height >= 240) {
            val roi = LongRangeRoiMerger.longRangeHorizonRoi(horizonState.value.horizonYRatio)
            val cropLeft = (roi.left * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
            val cropTop = (roi.top * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
            val cropW = (roi.width * bitmap.width).toInt().coerceIn(1, bitmap.width - cropLeft)
            val cropH = (roi.height * bitmap.height).toInt().coerceIn(1, bitmap.height - cropTop)
            val cropBitmap = runCatching { Bitmap.createBitmap(bitmap, cropLeft, cropTop, cropW, cropH) }.getOrNull()
            if (cropBitmap != null) {
                try {
                    val roiThr = (settings.confidenceThreshold - 0.08f).coerceAtLeast(0.50f)
                    val roiRes = objectDetector.detect(
                        bitmap = cropBitmap,
                        confidenceThreshold = roiThr,
                        earlyVehicleThreshold = roiThr,
                        maxDetections = settings.maxDetections,
                        timestampMs = timestampMs,
                        enhanceContrast = !nvEnabled,
                        nightVisionEnabled = nvEnabled
                    )
                    totalInferenceMs += roiRes.inferenceTimeMs
                    if (roiRes.errorMessage == null) {
                        combinedDetections = LongRangeRoiMerger.mergeWithFullFrame(
                            fullFrameDetections = fullResult.detections,
                            roiDetections = roiRes.detections,
                            roi = roi,
                            maxDetections = settings.maxDetections
                        )
                    }
                } finally {
                    if (!cropBitmap.isRecycled) cropBitmap.recycle()
                }
            }
        }

        _lastInferenceMs.value = totalInferenceMs
        _framesAnalyzed.value = _framesAnalyzed.value + 1L
        _topRawScore.value = fullResult.topRawScore
        _topRawLabel.value = fullResult.topRawLabel
        _lastInferenceError.value = fullResult.errorMessage

        if (fullResult.errorMessage != null) {
            clearLiveDetections()
            return
        }

        val verification = DetectionVerifier.verifyFrameDetections(
            rawDetections = combinedDetections,
            baseThreshold = settings.confidenceThreshold,
            isLowLight = motionMetrics.isLowLight,
            maxDetections = settings.maxDetections
        )

        val tracks = if (settings.objectTrackingEnabled) {
            wasTrackingEnabled = true
            tracker.update(verification.acceptedDetections, timestampMs)
        } else {
            if (wasTrackingEnabled) {
                wasTrackingEnabled = false
                tracker.reset()
                dashcamEngine.reset()
            }
            verification.acceptedDetections.mapIndexed { idx, d ->
                TrackedObject(
                    trackId = idx + 1,
                    label = d.label,
                    category = d.category,
                    confidence = d.confidence,
                    boundingBox = d.boundingBox,
                    firstSeenMs = timestampMs,
                    lastSeenMs = timestampMs,
                    consecutiveHits = 1
                )
            }
        }

        val diagnosticsWithIds = DetectionVerifier.attachTrackingIds(verification.diagnostics, tracks)
        _detectionDiagnostics.value = diagnosticsWithIds
        if (diagnosticsWithIds.isNotEmpty()) {
            val rejectedCount = diagnosticsWithIds.count { it.rejectionReason != null }
            val verifiedCount = diagnosticsWithIds.count { it.isVerified }
            Log.d(
                TAG,
                "Verify ts=$timestampMs lowLight=${motionMetrics.isLowLight}: " +
                    "raw=${combinedDetections.size} accepted=${verification.acceptedDetections.size} " +
                    "verified=$verifiedCount rejected=$rejectedCount"
            )
        }

        val verifiedTracks = DetectionVerifier.filterVerifiedTracks(
            tracks = tracks,
            baseThreshold = settings.confidenceThreshold,
            isLowLight = motionMetrics.isLowLight
        )
        val rawCal = calibrationConfig.value
        sensorMonitor.latestOpticalShiftYNorm = motionMetrics.cameraShiftYNorm
        sensorMonitor.isCalibrated = rawCal.isCalibrated
        sensorMonitor.baseHorizonYRatio = rawCal.horizonYRatio
        val activeHorizonY = if (horizonState.value.isSensorActive) horizonState.value.horizonYRatio else rawCal.horizonYRatio
        val liveGpsSpeedMps = gpsState.value.speedMetersPerSec

        val cal = rawCal.copy(
            frameWidthPx = frameWidth,
            frameHeightPx = frameHeight,
            horizonYRatio = activeHorizonY,
            egoSpeedMetersPerSec = liveGpsSpeedMps ?: rawCal.egoSpeedMetersPerSec
        )
        // Expire old road speed-limit sign cleanly back to SPEED LIMIT UNKNOWN if unseen past TTL
        val activeSpeedLimit = SpeedLimitSignDetector.mergeWithPrevious(
            previous = _speedLimitState.value,
            detected = null,
            nowMs = timestampMs
        )
        if (activeSpeedLimit != _speedLimitState.value) {
            _speedLimitState.value = activeSpeedLimit
        }

        val (telemetries, hazards) = dashcamEngine.analyze(
            tracks = tracks,
            calibration = cal,
            timestampMs = timestampMs,
            cameraShiftXNorm = motionMetrics.cameraShiftXNorm,
            activeSpeedLimitKmh = activeSpeedLimit.limitKmh
        )

        // Publish tracks, telemetries, hazards, and frame size together so overlays never render mismatched IDs
        _analysisFrameSize.value = frameWidth to frameHeight
        _sceneConditions.value = motionMetrics
        _liveFrame.value = LiveDetectionFrame(
            tracks = tracks,
            telemetries = telemetries,
            hazards = hazards,
            frameWidth = frameWidth,
            frameHeight = frameHeight,
            timestampMs = timestampMs
        )
        _trackedObjects.value = tracks
        _vehicleTelemetries.value = telemetries
        _dashcamHazards.value = hazards
        _sceneAnalysis.value = SceneUnderstandingEngine.analyze(
            tracks = verifiedTracks,
            isModelActive = true,
            timestampMs = timestampMs
        )

        val vSettings = voiceSettings.value
        if (vSettings.ttsEnabled && vSettings.autoAnnounceScene) {
            val roadAlert = voiceAlertQueue.buildNextRoadAlert(
                tracks = verifiedTracks,
                telemetries = telemetries,
                cooldowns = PerClassCooldowns(
                    vehicleCooldownSec = vSettings.vehicleCooldownSec,
                    pedestrianCooldownSec = vSettings.pedestrianCooldownSec,
                    signCooldownSec = vSettings.signCooldownSec,
                    generalCooldownSec = vSettings.announcementCooldownSec
                ),
                nowMs = timestampMs,
                minVerifiedConfidence = settings.confidenceThreshold,
                isLowLight = motionMetrics.isLowLight,
                activeSpeedLimitKmh = activeSpeedLimit.limitKmh
            )
            if (roadAlert != null) {
                val effectivePriority = if (vSettings.urgentRoadInterruptsOcr) {
                    roadAlert.priority
                } else {
                    AlertPriority.NORMAL_SCENE
                }
                voiceAssistant.speakAlert(
                    text = roadAlert.hindiText,
                    priority = effectivePriority,
                    speechRate = vSettings.speechRate,
                    preferHindi = vSettings.preferHindiLanguage
                )
            } else {
                val freshTracks = deduplicator.filterForAnnouncement(
                    tracks = verifiedTracks,
                    nowMs = timestampMs,
                    cooldownMs = vSettings.announcementCooldownSec * 1000L,
                    minVerifiedConfidence = settings.confidenceThreshold,
                    isLowLight = motionMetrics.isLowLight
                )
                if (freshTracks.isNotEmpty()) {
                    val sentence = VoiceCommandParser.buildHindiSceneAnnouncement(freshTracks, isModelActive = true)
                    voiceAssistant.speakAlert(
                        text = sentence,
                        priority = AlertPriority.NORMAL_SCENE,
                        speechRate = vSettings.speechRate,
                        preferHindi = vSettings.preferHindiLanguage
                    )
                }
            }
        }

        if (memorySettings.value.saveMemoryEnabled && verifiedTracks.isNotEmpty()) {
            val pendingEvents = memoryEventRecorder.evaluate(
                tracks = verifiedTracks,
                timestampMs = timestampMs,
                confidenceThreshold = settings.confidenceThreshold
            )
            if (pendingEvents.isNotEmpty()) {
                val telemetryByLabel = telemetries.groupBy { it.label.lowercase() }
                val enrichedEvents = pendingEvents.map { evt ->
                    val matchingTel = telemetryByLabel[evt.objectName.trim().lowercase()]?.firstOrNull()
                    if (matchingTel != null) {
                        val dStr = matchingTel.estimatedDistanceMeters?.let {
                            String.format(Locale.US, "%.1fm", it)
                        } ?: "-- m"
                        val sStr = if (matchingTel.isSpeedAvailable && matchingTel.estimatedSpeedKmh != null) {
                            "${matchingTel.estimatedSpeedKmh.toInt()} km/h"
                        } else {
                            "-- km/h"
                        }
                        val note = "${evt.voiceAnnouncement} [DIST: $dStr | SPD: $sStr | ${matchingTel.motionDirection.shortLabel}]".trim()
                        evt.copy(voiceAnnouncement = note)
                    } else {
                        evt
                    }
                }
                val snapshotCopy = runCatching {
                    if (!bitmap.isRecycled) bitmap.copy(Bitmap.Config.ARGB_8888, false) else null
                }.getOrNull()
                val sourceModeSnapshot = activeSourceMode
                viewModelScope.launch(Dispatchers.IO) {
                    try {
                        memoryRepository.recordDetectionEvents(
                            events = enrichedEvents,
                            sessionId = sessionId,
                            sessionLabel = sessionLabel,
                            sourceMode = sourceModeSnapshot,
                            snapshotBitmap = snapshotCopy
                        )
                        refreshStorageUsageInternal()
                    } catch (t: Throwable) {
                        Log.w(TAG, "Failed persisting visual memory events", t)
                    } finally {
                        if (snapshotCopy != null && !snapshotCopy.isRecycled) {
                            snapshotCopy.recycle()
                        }
                    }
                }
            }
        }
    }

    fun refreshAndLoadModels(activeModelId: String? = null, useGpu: Boolean = appSettings.value.useGpuAcceleration) {
        viewModelScope.launch {
            _modelStatus.value = ModelStatus.Loading
            val models = modelRepository.listModels(activeModelId)
            _installedModels.value = models
            val active = models.firstOrNull { it.isActive } ?: models.firstOrNull()
            if (active == null) {
                _modelStatus.value = ModelStatus.NotInstalled
                _trackedObjects.value = emptyList()
                return@launch
            }
            if (!active.isValidFlatBuffer) {
                _modelStatus.value = ModelStatus.Error("Selected model '${active.fileName}' is not a valid TFLite FlatBuffer.")
                return@launch
            }
            _lastInferenceError.value = null
            _framesAnalyzed.value = 0L
            _modelStatus.value = objectDetector.loadModel(
                modelPath = active.path,
                preferGpu = useGpu,
                targetInputWidth = active.inputWidth,
                targetInputHeight = active.inputHeight,
                targetInputType = active.inputType,
                labels = active.labels,
                modelName = active.name,
                modelVersion = active.version
            )
        }
    }

    fun importModel(uri: Uri) {
        viewModelScope.launch {
            modelRepository.importModelFromUri(uri)
                .onSuccess { imported ->
                    settingsRepository.setActiveModelId(imported.id)
                    _statusToast.value = "Model imported: ${imported.fileName}"
                }
                .onFailure { err ->
                    _statusToast.value = err.localizedMessage ?: "Failed to import model."
                }
        }
    }

    fun selectActiveModel(model: InstalledModelInfo) {
        viewModelScope.launch {
            settingsRepository.setActiveModelId(model.id)
        }
    }

    fun assignModelForMode(mode: HudMode, modelId: String?) {
        viewModelScope.launch {
            settingsRepository.setModelForMode(mode, modelId)
            _statusToast.value = if (modelId == null) {
                "${mode.displayLabel} set to default model"
            } else {
                "Assigned model for ${mode.displayLabel}"
            }
        }
    }

    fun rollbackToPreviousModel() {
        val prevId = previousModelId.value ?: run {
            _statusToast.value = "No previous model available to roll back."
            return
        }
        viewModelScope.launch {
            settingsRepository.setActiveModelId(prevId)
            _statusToast.value = "Rolled back to previous model"
        }
    }

    fun benchmarkActiveModel() {
        if (_benchmarkRunning.value) return
        if (_modelStatus.value !is ModelStatus.Ready) {
            _statusToast.value = "Load a model before running benchmark."
            return
        }
        viewModelScope.launch {
            _benchmarkRunning.value = true
            try {
                val avgMs = objectDetector.benchmarkCurrentModel(iterations = 5)
                _benchmarkResultMs.value = avgMs
                _statusToast.value = if (avgMs != null) {
                    "Benchmark complete: ${avgMs} ms/frame avg (5 runs)"
                } else {
                    "Benchmark failed."
                }
            } finally {
                _benchmarkRunning.value = false
            }
        }
    }

    fun deleteModel(model: InstalledModelInfo) {
        viewModelScope.launch {
            if (modelRepository.deleteLocalModel(model)) {
                if (model.isActive) {
                    settingsRepository.setActiveModelId(null)
                }
                refreshAndLoadModels()
                _statusToast.value = "Deleted ${model.fileName}"
            } else {
                _statusToast.value = "Cannot delete bundled model."
            }
        }
    }

    fun bindCamera(lifecycleOwner: LifecycleOwner, previewView: PreviewView, useBackCamera: Boolean = cameraState.value.isBackCamera) {
        cameraManager.bindCamera(lifecycleOwner, previewView, useBackCamera)
    }

    fun unbindCamera() {
        cameraManager.unbind()
        clearLiveDetections()
    }

    fun clearLiveDetections() {
        _liveFrame.value = LiveDetectionFrame(
            frameWidth = _analysisFrameSize.value.first,
            frameHeight = _analysisFrameSize.value.second
        )
        _trackedObjects.value = emptyList()
        _vehicleTelemetries.value = emptyList()
        _dashcamHazards.value = emptyList()
        _detectionDiagnostics.value = emptyList()
        voiceAlertQueue.syncVisibleTracks(emptySet())
        tracker.reset()
        dashcamEngine.reset()
        cameraMotionEstimator.reset()
    }

    private fun sampleSceneConditions(bitmap: Bitmap, timestampMs: Long): SceneConditionMetrics {
        if (bitmap.isRecycled || bitmap.width < 32 || bitmap.height < 24) {
            return SceneConditionMetrics(timestampMs = timestampMs)
        }
        val gw = CameraMotionEstimator.DEFAULT_GRID_W
        val gh = CameraMotionEstimator.DEFAULT_GRID_H
        val luma = IntArray(gw * gh)
        return runCatching {
            val tiny = Bitmap.createScaledBitmap(bitmap, gw, gh, true)
            try {
                val px = IntArray(gw * gh)
                tiny.getPixels(px, 0, gw, 0, 0, gw, gh)
                for (i in px.indices) {
                    val c = px[i]
                    val r = (c shr 16) and 0xFF
                    val g = (c shr 8) and 0xFF
                    val b = c and 0xFF
                    luma[i] = (r * 77 + g * 150 + b * 29) shr 8
                }
            } finally {
                if (tiny !== bitmap && !tiny.isRecycled) tiny.recycle()
            }
            cameraMotionEstimator.analyzeLuminance(luma, gw, gh, timestampMs)
        }.getOrElse {
            SceneConditionMetrics(timestampMs = timestampMs)
        }
    }

    fun switchCamera(lifecycleOwner: LifecycleOwner, previewView: PreviewView) {
        val nextBack = !cameraState.value.isBackCamera
        cameraManager.bindCamera(lifecycleOwner, previewView, nextBack)
    }

    fun cycleFlash() {
        cameraManager.cycleFlashMode()
    }

    fun setZoom(ratio: Float) {
        cameraManager.setZoomRatio(ratio)
    }

    fun setExposure(index: Int) {
        cameraManager.setExposureIndex(index)
    }

    fun tapToFocus(x: Float, y: Float) {
        cameraManager.tapToFocus(x, y)
    }

    fun toggleScanning(enabled: Boolean = !_isScanningEnabled.value) {
        _isScanningEnabled.value = enabled
        if (!enabled) {
            _lastInferenceError.value = null
            clearLiveDetections()
        }
    }

    fun capturePhoto() {
        captureFrameWithMetadata()
    }

    fun captureFrameWithMetadata() {
        val frameSnapshot = _liveFrame.value
        val horizonSnapshot = horizonState.value
        val statusSnapshot = _modelStatus.value
        val modeSnapshot = _activeHudMode.value
        val fpsSnapshot = _measuredFps.value
        cameraManager.capturePhoto(
            onSuccess = { uri ->
                saveCaptureMetadataJson(uri, frameSnapshot, horizonSnapshot, statusSnapshot, modeSnapshot, fpsSnapshot)
                _statusToast.value = "Frame + metadata JSON saved"
                refreshGallery()
                if (voiceSettings.value.ttsEnabled) {
                    voiceAssistant.speakAlert(
                        "फ़ोटो और डेटा सेव हो गया।",
                        AlertPriority.NORMAL_SCENE,
                        voiceSettings.value.speechRate,
                        voiceSettings.value.preferHindiLanguage
                    )
                }
                Log.d(TAG, "Captured photo: $uri")
            },
            onError = { err ->
                _statusToast.value = err
            }
        )
    }

    private fun saveCaptureMetadataJson(
        imageUri: Uri,
        frame: LiveDetectionFrame,
        horizon: HorizonState,
        status: ModelStatus,
        mode: HudMode,
        fps: Float
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val dir = File(appContext.filesDir, "captures").apply { mkdirs() }
                val ts = System.currentTimeMillis()
                val telemetryById = frame.telemetries.associateBy { it.trackId }
                val objectsArr = JSONArray()
                for (t in frame.tracks) {
                    val tel = telemetryById[t.trackId]
                    objectsArr.put(
                        JSONObject().apply {
                            put("trackId", t.trackId)
                            put("label", t.label)
                            put("category", t.category.name)
                            put("confidence", t.confidence.toDouble())
                            put("distanceMeters", tel?.estimatedDistanceMeters?.toDouble() ?: JSONObject.NULL)
                            put("speedKmh", tel?.estimatedSpeedKmh?.toDouble() ?: JSONObject.NULL)
                            put("stationary", tel?.isStationary ?: false)
                            put("box", JSONArray(listOf(t.boundingBox.left, t.boundingBox.top, t.boundingBox.right, t.boundingBox.bottom)))
                        }
                    )
                }
                val root = JSONObject().apply {
                    put("timestampMs", ts)
                    put("imageUri", imageUri.toString())
                    put("hudMode", mode.name)
                    put("fps", fps.toDouble())
                    put("delegate", (status as? ModelStatus.Ready)?.accelerator ?: "NONE")
                    put("horizonRollDeg", horizon.rollDeg.toDouble())
                    put("horizonYRatio", horizon.horizonYRatio.toDouble())
                    put("horizonLocked", horizon.isLocked)
                    put("detections", objectsArr)
                }
                File(dir, "capture_$ts.json").writeText(root.toString(2))
            }.onFailure { e ->
                Log.w(TAG, "Failed writing capture metadata JSON", e)
            }
        }
    }

    fun toggleVideoRecording() {
        cameraManager.toggleVideoRecording(
            recordAudio = privacySettings.value.recordAudioInVideo,
            onSaved = {
                _statusToast.value = "Video saved to VISION AI gallery"
                refreshGallery()
            },
            onError = { err ->
                _statusToast.value = err
            }
        )
    }

    fun setOcrScriptFilter(filter: OcrScriptFilter) {
        _ocrScriptFilter.value = filter
    }

    fun toggleLiveOcr(enabled: Boolean) {
        _ocrLiveMode.value = enabled
    }

    fun scanLatestFrameOcr() {
        val snapshot = copyLatestFrameBitmap()
        if (snapshot == null) {
            _statusToast.value = "No live camera frame available yet. Point camera or pick a photo."
            return
        }
        viewModelScope.launch {
            try {
                runOcrOnBitmap(snapshot, 0)
            } finally {
                if (!snapshot.isRecycled) snapshot.recycle()
            }
        }
    }

    private fun copyLatestFrameBitmap(): Bitmap? = synchronized(frameLock) {
        val current = latestFrameBitmap ?: return@synchronized null
        if (current.isRecycled) return@synchronized null
        runCatching { current.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
    }

    fun scanPhotoUriOcr(uri: Uri) {
        viewModelScope.launch {
            _ocrBusy.value = true
            ocrEngine.recognizeFromUri(appContext, uri, _ocrScriptFilter.value)
                .onSuccess { result ->
                    _ocrResult.value = result
                    if (result.fullText.isBlank()) {
                        _statusToast.value = "No readable Hindi or English text detected in photo."
                    }
                }
                .onFailure { err ->
                    _statusToast.value = err.localizedMessage ?: "OCR failed."
                }
            _ocrBusy.value = false
        }
    }

    private suspend fun runOcrOnBitmap(bitmap: Bitmap, rotation: Int) {
        _ocrBusy.value = true
        val signBoxes = _trackedObjects.value
            .filter { it.category == com.visionai.smartcamera.domain.model.ObjectCategory.TRAFFIC_SIGN }
            .map { it.boundingBox }
        ocrEngine.recognizeFromBitmap(bitmap, rotation, _ocrScriptFilter.value)
            .onSuccess { result ->
                _ocrResult.value = result
                val redBorders = result.blocks.mapIndexedNotNull { idx, blk ->
                    if (RoadSignScanner.hasRedSignBorder(bitmap, blk.boundingBox)) idx to true else null
                }.toMap()
                val detected = SpeedLimitSignDetector.detectFromOcrBlocks(
                    blocks = result.blocks,
                    timestampMs = result.timestampMs,
                    hasRedSignBorderByIndex = redBorders,
                    trafficSignBoxes = signBoxes
                )
                val merged = SpeedLimitSignDetector.mergeWithPrevious(
                    previous = _speedLimitState.value,
                    detected = detected,
                    nowMs = result.timestampMs
                )
                _speedLimitState.value = merged
                maybeAnnounceSpeedLimit(merged)
            }
            .onFailure { err ->
                Log.e(TAG, "OCR error", err)
            }
        _ocrBusy.value = false
    }

    private suspend fun scanSpeedLimitSignFromBitmap(
        bitmap: Bitmap,
        signBoxes: List<com.visionai.smartcamera.domain.model.NormalizedBox>,
        timestampMs: Long
    ) {
        ocrEngine.recognizeFromBitmap(bitmap, 0, OcrScriptFilter.BOTH)
            .onSuccess { result ->
                val redBorders = result.blocks.mapIndexedNotNull { idx, blk ->
                    if (RoadSignScanner.hasRedSignBorder(bitmap, blk.boundingBox)) idx to true else null
                }.toMap()
                val detected = SpeedLimitSignDetector.detectFromOcrBlocks(
                    blocks = result.blocks,
                    timestampMs = timestampMs,
                    hasRedSignBorderByIndex = redBorders,
                    trafficSignBoxes = signBoxes
                )
                val merged = SpeedLimitSignDetector.mergeWithPrevious(
                    previous = _speedLimitState.value,
                    detected = detected,
                    nowMs = timestampMs
                )
                _speedLimitState.value = merged
                maybeAnnounceSpeedLimit(merged)
            }
            .onFailure { err ->
                Log.d(TAG, "Speed-limit scan skipped: ${err.localizedMessage}")
            }
    }

    private fun maybeAnnounceSpeedLimit(state: SpeedLimitState) {
        val limit = state.limitKmh
        if (limit == null) {
            lastAnnouncedSpeedLimitKmh = null
            return
        }
        if (limit == lastAnnouncedSpeedLimitKmh) return
        lastAnnouncedSpeedLimitKmh = limit
        val vs = voiceSettings.value
        if (vs.ttsEnabled) {
            voiceAssistant.speakAlert(
                text = VoiceAlertQueue.formatSpeedLimitAlert(limit),
                priority = AlertPriority.URGENT_ROAD,
                speechRate = vs.speechRate,
                preferHindi = vs.preferHindiLanguage
            )
        }
    }

    fun toggleNightVision() {
        val current = _nightVisionState.value
        val nextEnabled = !current.enabled
        val hw = cameraState.value
        val boostEv = if (nextEnabled) {
            savedExposureBeforeNightVision = hw.exposureIndex
            val rec = NightVisionEngine.recommendedExposureIndex(hw.exposureRange, current.isLowLightDetected)
            if (hw.exposureRange.last > hw.exposureRange.first) {
                cameraManager.setExposureIndex(rec)
            }
            rec
        } else {
            if (hw.exposureRange.last > hw.exposureRange.first) {
                cameraManager.setExposureIndex(savedExposureBeforeNightVision)
            }
            0
        }
        _nightVisionState.value = NightVisionEngine.buildState(
            enabled = nextEnabled,
            meanLuminance = current.meanLuminance,
            isLowLight = current.isLowLightDetected,
            exposureBoostApplied = boostEv
        )
        _statusToast.value = if (nextEnabled) {
            "Night Vision ON (software enhancement)"
        } else {
            "Night Vision OFF"
        }
    }

    fun toggleTorch() {
        if (!cameraState.value.hasFlashUnit) {
            _statusToast.value = "Flashlight not available on this camera lens."
            return
        }
        cameraManager.toggleTorch()
    }

    fun cycleOrientationLock() {
        val next = when (_orientationLockMode.value) {
            OrientationLockMode.AUTO -> OrientationLockMode.PORTRAIT
            OrientationLockMode.PORTRAIT -> OrientationLockMode.LANDSCAPE
            OrientationLockMode.LANDSCAPE -> OrientationLockMode.AUTO
        }
        _orientationLockMode.value = next
        _statusToast.value = "Orientation: ${next.shortLabel}"
    }

    fun updateCameraDisplayRotation(rotation: Int) {
        cameraManager.updateTargetRotation(rotation)
        sensorMonitor.displayRotation = rotation
    }

    fun speakOcrResult() {
        val text = _ocrResult.value?.fullText.orEmpty()
        if (text.isBlank()) {
            _statusToast.value = "No extracted text to read aloud."
            return
        }
        voiceAssistant.speakAlert(
            text = text,
            priority = AlertPriority.LOW_OCR,
            speechRate = voiceSettings.value.speechRate,
            preferHindi = voiceSettings.value.preferHindiLanguage
        )
    }

    fun announceSceneInHindi() {
        val isReady = _modelStatus.value is ModelStatus.Ready
        val verified = DetectionVerifier.filterVerifiedTracks(
            tracks = _trackedObjects.value,
            baseThreshold = appSettings.value.confidenceThreshold,
            isLowLight = _sceneConditions.value.isLowLight
        )
        val message = VoiceCommandParser.buildHindiSceneAnnouncement(verified, isReady)
        voiceAssistant.speakAlert(
            text = message,
            priority = AlertPriority.NORMAL_SCENE,
            speechRate = voiceSettings.value.speechRate,
            preferHindi = voiceSettings.value.preferHindiLanguage
        )
        _statusToast.value = message
    }

    fun testHindiVoice() {
        voiceAssistant.speakAlert(
            text = "नमस्ते। विज़न एआई ऑनलाइन है। आगे 24 मीटर पर ट्रक है। सभी सिस्टम सामान्य हैं।",
            priority = AlertPriority.URGENT_ROAD,
            speechRate = voiceSettings.value.speechRate,
            preferHindi = true
        )
    }

    fun selectVoiceProfile(profile: VoiceProfile) {
        viewModelScope.launch {
            settingsRepository.updateVoiceSettings { current ->
                val clearOverride = current.voiceProfile.wantsMale != profile.wantsMale
                current.copy(
                    voiceProfile = profile,
                    voicePitch = profile.defaultPitch,
                    speechRate = profile.defaultRate,
                    roboticCharacterEnabled = profile.wantsSubtleDsp,
                    preferredVoiceName = if (clearOverride) "" else current.preferredVoiceName
                )
            }
        }
    }

    fun selectPreferredTtsVoice(voiceName: String) {
        viewModelScope.launch {
            settingsRepository.updateVoiceSettings { it.copy(preferredVoiceName = voiceName) }
        }
    }

    fun selectTtsEngine(enginePackage: String) {
        viewModelScope.launch {
            settingsRepository.updateVoiceSettings {
                it.copy(
                    preferredEnginePackage = enginePackage,
                    preferredVoiceName = ""
                )
            }
        }
    }

    fun createInstallTtsDataIntent(): Intent = voiceAssistant.createInstallVoiceDataIntent()

    fun createTtsSettingsIntent(): Intent = voiceAssistant.createTtsSettingsIntent()

    fun startVoiceCommandListening(
        onSwitchCameraRequested: () -> Unit
    ) {
        voiceAssistant.startListening(voiceSettings.value.preferHindiLanguage) { spoken ->
            if (MemoryQueryEngine.isMemoryVoiceQuery(spoken)) {
                _navCommands.tryEmit(NavigationCommand.OpenMemory)
                askMemoryQuestion(spoken, speakAnswer = true)
            } else {
                handleParsedVoiceCommand(VoiceCommandParser.parse(spoken), onSwitchCameraRequested)
            }
        }
    }

    fun stopVoiceCommandListening() {
        voiceAssistant.stopListening()
    }

    private fun handleParsedVoiceCommand(
        command: VoiceCommand,
        onSwitchCameraRequested: () -> Unit
    ) {
        val vs = voiceSettings.value
        val isReady = _modelStatus.value is ModelStatus.Ready
        when (command) {
            VoiceCommand.OpenCamera -> {
                _navCommands.tryEmit(NavigationCommand.OpenCamera)
                voiceAssistant.speak("कैमरा खुल रहा है।", vs.speechRate, true)
            }
            VoiceCommand.CapturePhoto -> captureFrameWithMetadata()
            VoiceCommand.StartVideoRecording -> {
                if (!cameraState.value.isRecording) toggleVideoRecording()
                voiceAssistant.speak("वीडियो रिकॉर्डिंग शुरू हो रही है।", vs.speechRate, true)
            }
            VoiceCommand.StopVideoRecording -> {
                if (cameraState.value.isRecording) toggleVideoRecording()
                voiceAssistant.speak("वीडियो रिकॉर्डिंग बंद कर दी गई है।", vs.speechRate, true)
            }
            VoiceCommand.DescribeFrontScene -> announceSceneInHindi()
            VoiceCommand.CountVehicles -> {
                val verified = DetectionVerifier.filterVerifiedTracks(
                    tracks = _trackedObjects.value,
                    baseThreshold = appSettings.value.confidenceThreshold,
                    isLowLight = _sceneConditions.value.isLowLight
                )
                val reply = VoiceCommandParser.buildHindiVehicleCountResponse(verified, isReady)
                voiceAssistant.speak(reply, vs.speechRate, true)
                _statusToast.value = reply
            }
            VoiceCommand.EnableDashcamMode -> {
                _navCommands.tryEmit(NavigationCommand.OpenDashcam)
                voiceAssistant.speak("डैशकैम मोड चालू किया जा रहा है।", vs.speechRate, true)
            }
            VoiceCommand.OpenOcrScanner -> {
                _navCommands.tryEmit(NavigationCommand.OpenOcr)
                voiceAssistant.speak("ओसीआर टेक्स्ट स्कैनर खुल रहा है।", vs.speechRate, true)
            }
            VoiceCommand.StopScanning -> {
                toggleScanning(false)
                voiceAssistant.speak("लाइव स्कैनिंग बंद कर दी गई है।", vs.speechRate, true)
            }
            VoiceCommand.StartScanning -> {
                toggleScanning(true)
                voiceAssistant.speak("लाइव स्कैनिंग शुरू हो गई है।", vs.speechRate, true)
            }
            VoiceCommand.SwitchCamera -> {
                onSwitchCameraRequested()
                voiceAssistant.speak("कैमरा बदला जा रहा है।", vs.speechRate, true)
            }
            VoiceCommand.ToggleFlash -> {
                cycleFlash()
                voiceAssistant.speak("फ्लैश मोड बदल दिया गया है।", vs.speechRate, true)
            }
            VoiceCommand.OpenMemory -> {
                _navCommands.tryEmit(NavigationCommand.OpenMemory)
                voiceAssistant.speak("विज़ुअल मेमोरी खुल रही है।", vs.speechRate, true)
            }
            VoiceCommand.SystemStatus -> {
                val health = deviceHealth.value
                val gpsText = when (gpsState.value.status) {
                    com.visionai.smartcamera.sensors.GpsLockStatus.LOCKED -> "जीपीएस लॉक है"
                    com.visionai.smartcamera.sensors.GpsLockStatus.SEARCHING -> "जीपीएस खोज रहा है"
                    com.visionai.smartcamera.sensors.GpsLockStatus.NO_PERMISSION -> "जीपीएस के लिए लोकेशन अनुमति आवश्यक है"
                    com.visionai.smartcamera.sensors.GpsLockStatus.PROVIDER_DISABLED -> "जीपीएस बंद है"
                }
                val cpuText = health.appCpuPercent?.let { ", ऐप सीपीयू $it प्रतिशत" }.orEmpty()
                val ramText = if (health.ramTotalMb > 0L) ", रैम ${health.ramPercent} प्रतिशत" else ""
                val msg = "बैटरी ${health.batteryPercent} प्रतिशत$cpuText$ramText, और $gpsText।"
                voiceAssistant.speak(msg, vs.speechRate, vs.preferHindiLanguage)
                _statusToast.value = msg
            }
            VoiceCommand.ReportNearestSpeed -> {
                val cal = calibrationConfig.value
                val nearest = _liveFrame.value.telemetries
                    .filter { it.estimatedDistanceMeters != null }
                    .minByOrNull { it.estimatedDistanceMeters ?: Float.MAX_VALUE }
                val msg = when {
                    !cal.isCalibrated -> "दूरी और गति के लिए पहले कैमरा कैलिब्रेशन चालू करें।"
                    nearest == null -> "अभी किसी वाहन या व्यक्ति की कैलिब्रेटेड दूरी उपलब्ध नहीं है।"
                    nearest.isSpeedAvailable && nearest.estimatedSpeedKmh != null -> {
                        val d = String.format(Locale.US, "%.1f", nearest.estimatedDistanceMeters)
                        "सबसे नज़दीकी ${nearest.label} $d मीटर पर है, गति ${nearest.estimatedSpeedKmh.toInt()} किलोमीटर प्रति घंटा।"
                    }
                    else -> {
                        val d = String.format(Locale.US, "%.1f", nearest.estimatedDistanceMeters)
                        "सबसे नज़दीकी ${nearest.label} $d मीटर पर है, गति अभी मापी नहीं गई है।"
                    }
                }
                voiceAssistant.speak(msg, vs.speechRate, vs.preferHindiLanguage)
                _statusToast.value = msg
            }
            VoiceCommand.ToggleHudPanels -> {
                val next = !appSettings.value.showTelemetryPanels
                updateAppSettings { it.copy(showTelemetryPanels = next) }
                voiceAssistant.speak(
                    if (next) "एचयूडी पैनल चालू हो गए हैं।" else "एचयूडी पैनल छुप गए हैं।",
                    vs.speechRate,
                    vs.preferHindiLanguage
                )
            }
            VoiceCommand.ToggleScanningAnimation -> {
                val next = !appSettings.value.scanningAnimationEnabled
                updateAppSettings { it.copy(scanningAnimationEnabled = next) }
                voiceAssistant.speak(
                    if (next) "स्कैनिंग एनीमेशन चालू है।" else "स्कैनिंग एनीमेशन बंद है।",
                    vs.speechRate,
                    vs.preferHindiLanguage
                )
            }
            VoiceCommand.ToggleOrangeHighlight -> {
                val next = !appSettings.value.hudOrangeHighlights
                updateAppSettings { it.copy(hudOrangeHighlights = next) }
                voiceAssistant.speak(
                    if (next) "ऑरेंज टारगेट हाईलाइट चालू है।" else "कैटेगरी रंग चालू हैं।",
                    vs.speechRate,
                    vs.preferHindiLanguage
                )
            }
            is VoiceCommand.Unrecognized -> {
                _statusToast.value = "Command not matched: \"${command.rawText}\""
            }
        }
    }

    fun requestCloudSceneDescription() {
        viewModelScope.launch {
            val snapshot = copyLatestFrameBitmap()
            try {
                val res = cloudAiRepository.describeScene(
                    context = appContext,
                    optIn = privacySettings.value.cloudAiOptIn,
                    sceneAnalysis = _sceneAnalysis.value,
                    frameBitmap = snapshot
                )
                _cloudAiMessage.value = when (res) {
                    is CloudAiResult.Available -> res.responseText
                    is CloudAiResult.Disabled -> res.reason
                    is CloudAiResult.Error -> res.message
                }
            } finally {
                if (snapshot != null && !snapshot.isRecycled) snapshot.recycle()
            }
        }
    }

    fun askCloudQuestion(question: String) {
        if (question.isBlank()) return
        viewModelScope.launch {
            val res = cloudAiRepository.askQuestion(
                context = appContext,
                optIn = privacySettings.value.cloudAiOptIn,
                prompt = question,
                sceneAnalysis = _sceneAnalysis.value
            )
            _cloudAiMessage.value = when (res) {
                is CloudAiResult.Available -> res.responseText
                is CloudAiResult.Disabled -> res.reason
                is CloudAiResult.Error -> res.message
            }
        }
    }

    fun refreshGallery() {
        viewModelScope.launch {
            _mediaItems.value = mediaStoreRepository.loadCapturedMedia()
        }
    }

    fun deleteMediaItem(item: CapturedMediaItem) {
        viewModelScope.launch {
            if (mediaStoreRepository.deleteMedia(item)) {
                _statusToast.value = "Deleted ${item.displayName}"
                refreshGallery()
            } else {
                _statusToast.value = "Unable to delete ${item.displayName}"
            }
        }
    }

    fun createShareMediaIntent(item: CapturedMediaItem): Intent =
        mediaStoreRepository.buildShareIntent(item)

    fun createShareTextIntent(text: String): Intent =
        mediaStoreRepository.buildShareTextIntent(text)

    fun updateAppSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { settingsRepository.updateAppSettings(transform) }
    }

    fun updateVoiceSettings(transform: (VoiceSettings) -> VoiceSettings) {
        viewModelScope.launch { settingsRepository.updateVoiceSettings(transform) }
    }

    fun updatePrivacySettings(transform: (PrivacySettings) -> PrivacySettings) {
        viewModelScope.launch { settingsRepository.updatePrivacySettings(transform) }
    }

    fun updateCalibration(config: CameraCalibrationConfig) {
        viewModelScope.launch { settingsRepository.updateCalibration(config) }
    }

    fun setHudMode(mode: HudMode) {
        _activeHudMode.value = mode
        activeSourceMode = when (mode) {
            HudMode.DASHBOARD -> "DASHBOARD"
            HudMode.DASHCAM -> "DASHCAM"
            HudMode.OCR_SCAN -> "OCR"
        }
    }

    fun applyPerformancePreset(preset: PerformancePreset) {
        viewModelScope.launch {
            settingsRepository.updateAppSettings {
                it.copy(
                    performancePreset = preset,
                    inferenceFps = preset.fps
                )
            }
        }
    }

    fun toggleLongRangeRoi() {
        viewModelScope.launch {
            settingsRepository.updateAppSettings { it.copy(longRangeRoiEnabled = !it.longRangeRoiEnabled) }
        }
    }

    fun toggleHindiVoice() {
        viewModelScope.launch {
            settingsRepository.updateVoiceSettings { it.copy(ttsEnabled = !it.ttsEnabled) }
        }
    }

    fun autoCalibrateHorizon() {
        sensorMonitor.calibrateAutoHorizon()
        val capturedY = horizonState.value.horizonYRatio.coerceIn(0.30f, 0.70f)
        viewModelScope.launch {
            settingsRepository.updateCalibration(calibrationConfig.value.copy(horizonYRatio = capturedY))
        }
        _statusToast.value = "Horizon locked at ${"%.2f".format(capturedY)}"
    }

    fun resetHorizonCalibration() {
        sensorMonitor.resetCalibration()
        viewModelScope.launch {
            settingsRepository.updateCalibration(
                CameraCalibrationConfig(
                    isCalibrated = false,
                    focalLengthPx = 0f,
                    cameraHeightMeters = 1.25f,
                    egoSpeedMetersPerSec = 0f,
                    horizonYRatio = 0.50f,
                    referenceFrameWidthPx = 0,
                    hoodMaskRatio = 0f
                )
            )
        }
        _statusToast.value = "Calibration reset"
    }

    fun exportDiagnosticsJson(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val ready = _modelStatus.value as? ModelStatus.Ready
                val activeModel = _installedModels.value.firstOrNull { it.isActive }
                val health = deviceHealth.value
                val horizon = horizonState.value
                val cal = calibrationConfig.value
                val records = memoryRepository.getAllSnapshot().take(20)
                val eventsArr = JSONArray()
                for (r in records) {
                    eventsArr.put(
                        JSONObject().apply {
                            put("id", r.id)
                            put("label", r.objectName)
                            put("category", r.category)
                            put("confidence", (r.confidence * 100).toInt())
                            put("timestampMs", r.timestampMs)
                            put("sourceMode", r.sourceMode)
                        }
                    )
                }
                val json = JSONObject().apply {
                    put("app", "VISION AI")
                    put("exportedAtMs", System.currentTimeMillis())
                    put("deviceModel", "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
                    put("sdkInt", android.os.Build.VERSION.SDK_INT)
                    put("activeDelegate", ready?.accelerator ?: "NONE")
                    put("measuredFps", _measuredFps.value.toDouble())
                    put("lastInferenceMs", _lastInferenceMs.value)
                    put("framesAnalyzed", _framesAnalyzed.value)
                    put("benchmarkMs", _benchmarkResultMs.value ?: JSONObject.NULL)
                    put("sensorName", sensorMonitor.sensorName)
                    put("horizonLocked", horizon.isLocked)
                    put("horizonRollDeg", horizon.rollDeg.toDouble())
                    put("horizonYRatio", horizon.horizonYRatio.toDouble())
                    put("thermalStatus", health.thermalStatusName)
                    put("batteryPercent", health.batteryPercent)
                    put("isThrottled", health.isThrottled)
                    put("activeModelName", activeModel?.name ?: "NONE")
                    put("activeModelSha256", activeModel?.sha256 ?: "")
                    put("calibrated", cal.isCalibrated)
                    put("hoodMaskRatio", cal.hoodMaskRatio.toDouble())
                    put("roomRecordCount", memoryRecords.value.size)
                    put("recentEventsMetadataOnly", eventsArr)
                }
                appContext.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toString(2).toByteArray(Charsets.UTF_8))
                } ?: error("Unable to open destination file.")
                _statusToast.value = "Diagnostics JSON exported"
            }.onFailure { err ->
                _statusToast.value = err.localizedMessage ?: "Failed exporting diagnostics JSON."
            }
        }
    }

    fun setActiveSourceMode(mode: String) {
        activeSourceMode = mode
    }

    fun askMemoryQuestion(query: String, speakAnswer: Boolean = true) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _memoryQueryResult.value = null
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val snapshot = memoryRepository.getAllSnapshot()
            val result = MemoryQueryEngine.execute(trimmed, snapshot)
            _memoryQueryResult.value = result
            if (speakAnswer && voiceSettings.value.ttsEnabled) {
                voiceAssistant.speak(
                    result.answerText,
                    voiceSettings.value.speechRate,
                    voiceSettings.value.preferHindiLanguage
                )
            }
        }
    }

    fun clearMemoryQuery() {
        _memoryQueryResult.value = null
    }

    fun startMemoryVoiceQuery() {
        voiceAssistant.startListening(voiceSettings.value.preferHindiLanguage) { spoken ->
            askMemoryQuestion(spoken, speakAnswer = true)
        }
    }

    fun speakMemoryText(text: String) {
        if (text.isBlank()) return
        voiceAssistant.speak(text, voiceSettings.value.speechRate, voiceSettings.value.preferHindiLanguage)
    }

    fun deleteMemoryRecord(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            memoryRepository.deleteRecord(id)
            refreshActiveQueryIfPresent()
            refreshStorageUsageInternal()
            _statusToast.value = "Deleted memory record."
        }
    }

    fun deleteMemoryRecords(ids: List<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            memoryRepository.deleteRecords(ids)
            refreshActiveQueryIfPresent()
            refreshStorageUsageInternal()
            _statusToast.value = "Deleted ${ids.size} memory record(s)."
        }
    }

    fun runMemoryCleanupNow() {
        viewModelScope.launch(Dispatchers.IO) {
            _memoryBusy.value = true
            try {
                val days = memorySettings.value.autoCleanupDays
                val deleted = memoryRepository.runCleanupOlderThanDays(days)
                refreshActiveQueryIfPresent()
                refreshStorageUsageInternal()
                _statusToast.value = if (deleted > 0) {
                    "Cleaned up $deleted record(s) older than $days days."
                } else {
                    "No records older than $days days to remove."
                }
            } finally {
                _memoryBusy.value = false
            }
        }
    }

    fun exportMemoryBackup(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _memoryBusy.value = true
            try {
                memoryRepository.exportBackupToUri(uri)
                    .onSuccess { count ->
                        _statusToast.value = "Backup exported ($count records)."
                    }
                    .onFailure { err ->
                        _statusToast.value = err.localizedMessage ?: "Failed to export backup."
                    }
            } finally {
                _memoryBusy.value = false
            }
        }
    }

    fun importMemoryBackup(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _memoryBusy.value = true
            try {
                memoryRepository.importBackupFromUri(uri)
                    .onSuccess { summary: BackupImportSummary ->
                        refreshActiveQueryIfPresent()
                        refreshStorageUsageInternal()
                        _statusToast.value = "Restored ${summary.importedCount} record(s), " +
                            "${summary.restoredImages} image(s) (${summary.skippedDuplicates} duplicates skipped)."
                    }
                    .onFailure { err ->
                        _statusToast.value = err.localizedMessage ?: "Failed to import backup."
                    }
            } finally {
                _memoryBusy.value = false
            }
        }
    }

    fun refreshStorageUsage() {
        viewModelScope.launch(Dispatchers.IO) {
            refreshStorageUsageInternal()
        }
    }

    private suspend fun refreshStorageUsageInternal() {
        _storageUsage.value = memoryRepository.getStorageUsage()
    }

    private suspend fun refreshActiveQueryIfPresent() {
        val current = _memoryQueryResult.value ?: return
        val snapshot = memoryRepository.getAllSnapshot()
        _memoryQueryResult.value = MemoryQueryEngine.execute(current.query.rawQuery, snapshot)
    }

    fun updateMemorySettings(transform: (MemorySettings) -> MemorySettings) {
        viewModelScope.launch { settingsRepository.updateMemorySettings(transform) }
    }

    fun clearToast() {
        _statusToast.value = null
    }

    fun refreshLocationPermissionState() {
        locationMonitor.start()
    }

    override fun onCleared() {
        super.onCleared()
        sensorMonitor.stop()
        healthMonitor.stop()
        locationMonitor.stop()
        cameraManager.shutdown()
        voiceAssistant.shutdown()
        ocrEngine.close()
        objectDetector.shutdown()
        synchronized(frameLock) {
            if (!isProcessingFrame.get()) {
                latestFrameBitmap?.let { if (!it.isRecycled) it.recycle() }
            }
            latestFrameBitmap = null
        }
    }
}
