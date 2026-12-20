package com.visionai.smartcamera.domain.model

data class NormalizedBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
    val area: Float get() = width * height

    fun clamped(): NormalizedBox = NormalizedBox(
        left = left.coerceIn(0f, 1f),
        top = top.coerceIn(0f, 1f),
        right = right.coerceIn(0f, 1f),
        bottom = bottom.coerceIn(0f, 1f)
    )

    fun iou(other: NormalizedBox): Float {
        val interLeft = maxOf(left, other.left)
        val interTop = maxOf(top, other.top)
        val interRight = minOf(right, other.right)
        val interBottom = minOf(bottom, other.bottom)
        val interArea = (interRight - interLeft).coerceAtLeast(0f) *
            (interBottom - interTop).coerceAtLeast(0f)
        val unionArea = area + other.area - interArea
        return if (unionArea > 0f) interArea / unionArea else 0f
    }
}

data class DetectedObject(
    val label: String,
    val category: ObjectCategory,
    val confidence: Float,
    val boundingBox: NormalizedBox,
    val timestampMs: Long
)

data class TrackedObject(
    val trackId: Int,
    val label: String,
    val category: ObjectCategory,
    val confidence: Float,
    val boundingBox: NormalizedBox,
    val firstSeenMs: Long,
    val lastSeenMs: Long,
    val consecutiveHits: Int,
    val missedFrames: Int = 0,
    val velocityXPerSec: Float = 0f,
    val velocityYPerSec: Float = 0f,
    val isCoasted: Boolean = false
)

enum class SceneEnvironment(val displayLabel: String, val hindiLabel: String) {
    INDOOR("Indoor Environment", "band kamra ya indoor vatavaran"),
    OUTDOOR("Outdoor Environment", "khula bahari vatavaran"),
    ROAD_TRAFFIC("Road & Traffic", "sadak aur traffic"),
    UNKNOWN("Unclassified Scene", "aspasht drishya")
}

data class SceneAnalysis(
    val environment: SceneEnvironment,
    val peopleCount: Int,
    val vehicleCount: Int,
    val totalObjects: Int,
    val visibleLabels: List<String>,
    val spatialRelationships: List<String>,
    val activityHypotheses: List<String>,
    val isModelActive: Boolean,
    val timestampMs: Long
)

enum class HazardSeverity { INFO, WARNING, CRITICAL }

data class DashcamHazard(
    val id: String,
    val title: String,
    val description: String,
    val severity: HazardSeverity,
    val trackId: Int? = null,
    val estimatedDistanceMeters: Float? = null
)

enum class SpeedReliability(val badgeLabel: String) {
    CALIBRATED_ESTIMATE("ESTIMATED"),
    ACQUIRING("ACQUIRING"),
    UNCALIBRATED("CALIBRATE"),
    UNAVAILABLE("N/A")
}

enum class MotionDirection(val shortLabel: String) {
    APPROACHING("APPROACHING"),
    DEPARTING("DEPARTING"),
    MOVING_LEFT("LEFT"),
    MOVING_RIGHT("RIGHT"),
    STATIONARY("STATIONARY"),
    UNKNOWN("UNKNOWN")
}

data class VehicleTelemetry(
    val trackId: Int,
    val label: String,
    val category: ObjectCategory,
    val confidence: Float,
    val boundingBox: NormalizedBox,
    val estimatedDistanceMeters: Float?,
    val isDistanceEstimated: Boolean,
    val estimatedSpeedKmh: Float?,
    val isSpeedAvailable: Boolean,
    val speedStatusNote: String,
    val speedReliability: SpeedReliability = if (isSpeedAvailable) SpeedReliability.CALIBRATED_ESTIMATE else SpeedReliability.UNCALIBRATED,
    val isStationary: Boolean = false,
    val distanceMethod: String = "unavailable",
    val motionDirection: MotionDirection = MotionDirection.UNKNOWN
) {
    fun reliabilityLabel(): String = when (speedReliability) {
        SpeedReliability.CALIBRATED_ESTIMATE -> when {
            confidence >= 0.72f -> "HIGH"
            confidence >= 0.48f -> "MEDIUM"
            else -> "LOW"
        }
        SpeedReliability.ACQUIRING -> "ACQUIRING"
        SpeedReliability.UNCALIBRATED -> "UNCALIBRATED"
        SpeedReliability.UNAVAILABLE -> "UNAVAILABLE"
    }
}

data class DetectionDiagnosticEntry(
    val rawPrediction: String,
    val category: ObjectCategory,
    val confidence: Float,
    val boundingBox: NormalizedBox,
    val frameTimestampMs: Long,
    val trackingId: Int?,
    val finalClassification: String,
    val isVerified: Boolean,
    val rejectionReason: String? = null
)

object DetectionLabelHelper {
    const val UNKNOWN_LABEL = "UNKNOWN OBJECT"
    const val POSSIBLE_LABEL = "POSSIBLE OBJECT"

    /**
     * Returns "UNKNOWN OBJECT" when identification confidence is too low or the raw label
     * is unrecognized/blank, and "POSSIBLE OBJECT" for borderline predictions, preventing
     * overconfident false identifications on the HUD.
     */
    fun displayName(
        rawLabel: String,
        category: ObjectCategory,
        confidence: Float,
        minCertainty: Float = 0.65f
    ): String {
        val cleaned = rawLabel.trim()
        if (cleaned.isEmpty() || cleaned.equals("unknown", true) || cleaned == "???") {
            return UNKNOWN_LABEL
        }
        val possibleFloor = (minCertainty - 0.14f).coerceAtLeast(0.45f)
        if (confidence < possibleFloor || (category == ObjectCategory.OTHER && confidence < 0.65f)) {
            return UNKNOWN_LABEL
        }
        if (confidence < minCertainty) {
            return POSSIBLE_LABEL
        }
        return if (category == ObjectCategory.TRAFFIC_SIGN) {
            when (cleaned.lowercase()) {
                "traffic light" -> "LIGHT"
                "stop sign" -> "STOP SIGN"
                "fire hydrant" -> "HYDRANT"
                else -> "SIGN"
            }
        } else {
            cleaned.uppercase()
        }
    }
}

data class CameraCalibrationConfig(
    val isCalibrated: Boolean = false,
    val focalLengthPx: Float = 0f,
    val cameraHeightMeters: Float = 1.25f,
    val egoSpeedMetersPerSec: Float = 0f,
    val frameWidthPx: Int = 640,
    val frameHeightPx: Int = 480,
    val horizonYRatio: Float = 0.50f,
    val referenceFrameWidthPx: Int = 0,
    val hoodMaskRatio: Float = 0.0f
) {
    /**
     * Scales the saved focal length when the active camera analysis frame width changes
     * (e.g., portrait vs landscape or 640w preset applied to a 1280w frame).
     */
    fun effectiveFocalLengthPx(): Float {
        if (focalLengthPx <= 0f) return 0f
        if (referenceFrameWidthPx <= 0 || frameWidthPx <= 0) return focalLengthPx
        return focalLengthPx * (frameWidthPx.toFloat() / referenceFrameWidthPx.toFloat())
    }
}

enum class HudMode(val displayLabel: String) {
    DASHBOARD("DASHBOARD"),
    DASHCAM("DASHCAM"),
    OCR_SCAN("OCR SCAN")
}

enum class PerformancePreset(val displayName: String, val fps: Int) {
    BATTERY_SAVER("Battery Saver", 1),
    BALANCED("Balanced", 5),
    DASHCAM("Dashcam", 9),
    CUSTOM("Custom", 6)
}

data class SceneConditionMetrics(
    val meanLuminance: Float = 128f,
    val sharpnessScore: Float = 40f,
    val cameraShiftXNorm: Float = 0f,
    val cameraShiftYNorm: Float = 0f,
    val isLowLight: Boolean = false,
    val isMotionBlurred: Boolean = false,
    val timestampMs: Long = 0L
)

enum class OcrScriptFilter(val displayName: String) {
    ENGLISH("English"),
    HINDI("Hindi"),
    BOTH("Hindi + English")
}

data class OcrTextBlock(
    val text: String,
    val languageHint: String,
    val boundingBox: NormalizedBox? = null
)

data class OcrScanResult(
    val fullText: String,
    val blocks: List<OcrTextBlock>,
    val scriptFilter: OcrScriptFilter,
    val timestampMs: Long
)

sealed interface ModelStatus {
    data object NotInstalled : ModelStatus
    data object Loading : ModelStatus
    data class Ready(
        val accelerator: String,
        val inputWidth: Int,
        val inputHeight: Int,
        val modelName: String = "",
        val modelVersion: String = "1.0",
        val inputType: String = "UINT8",
        val tensorSummary: String = ""
    ) : ModelStatus
    data class Error(val message: String) : ModelStatus
}

data class InferenceResult(
    val detections: List<DetectedObject>,
    val inferenceTimeMs: Long = 0L,
    val rawDetectionCount: Int = 0,
    val topRawScore: Float = 0f,
    val topRawLabel: String = "",
    val inputSpec: String = "",
    val outputSpec: String = "",
    val errorMessage: String? = null
)

data class InstalledModelInfo(
    val id: String,
    val name: String,
    val fileName: String,
    val path: String,
    val source: String,
    val sizeBytes: Long,
    val version: String = "1.0",
    val inputWidth: Int = 320,
    val inputHeight: Int = 320,
    val inputType: String = "UINT8",
    val outputCount: Int = 4,
    val isQuantized: Boolean = true,
    val labels: List<String> = emptyList(),
    val isActive: Boolean = false,
    val isValidFlatBuffer: Boolean = false,
    val sha256: String = ""
)

data class AppSettings(
    val inferenceFps: Int = 5,
    val confidenceThreshold: Float = 0.65f,
    val maxDetections: Int = 20,
    val useGpuAcceleration: Boolean = true,
    val autoSaveDashcamAlerts: Boolean = false,
    val hudGridEnabled: Boolean = true,
    val laneGuidesEnabled: Boolean = true,
    val thermalAutoThrottle: Boolean = true,
    val longRangeRoiEnabled: Boolean = false,
    val performancePreset: PerformancePreset = PerformancePreset.BALANCED,
    val hudOrangeHighlights: Boolean = true,
    val scanningAnimationEnabled: Boolean = true,
    val showFpsDisplay: Boolean = true,
    val objectTrackingEnabled: Boolean = true,
    val detectionSensitivity: Float = 0.50f,
    val showTelemetryPanels: Boolean = true
)

data class VoiceSettings(
    val ttsEnabled: Boolean = true,
    val autoAnnounceScene: Boolean = false,
    val announcementCooldownSec: Int = 8,
    val voiceCommandsEnabled: Boolean = false,
    val speechRate: Float = 0.92f,
    val preferHindiLanguage: Boolean = true,
    val vehicleCooldownSec: Int = 6,
    val pedestrianCooldownSec: Int = 5,
    val signCooldownSec: Int = 12,
    val urgentRoadInterruptsOcr: Boolean = true,
    val voiceProfile: com.visionai.smartcamera.data.voice.VoiceProfile =
        com.visionai.smartcamera.data.voice.VoiceProfile.DEEP_JARVIS_MALE,
    val voicePitch: Float = 0.78f,
    val roboticCharacterEnabled: Boolean = true,
    val preferredVoiceName: String = "",
    val preferredEnginePackage: String = ""
)

data class PrivacySettings(
    val cloudAiOptIn: Boolean = false,
    val saveTelemetryOverlays: Boolean = false,
    val recordAudioInVideo: Boolean = true,
    val retainDebugLogs: Boolean = false
)

data class CapturedMediaItem(
    val uriString: String,
    val displayName: String,
    val isVideo: Boolean,
    val dateAddedSec: Long,
    val sizeBytes: Long,
    val durationMs: Long = 0L
)
