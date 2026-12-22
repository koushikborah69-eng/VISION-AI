package com.visionai.smartcamera.domain.logic

/**
 * Manual orientation lock options exposed on the Mark 85 camera HUD.
 */
enum class OrientationLockMode(val shortLabel: String) {
    AUTO("AUTO"),
    PORTRAIT("PORT"),
    LANDSCAPE("LAND")
}

/**
 * State for software-based Night Vision enhancement.
 * NOTE: Strictly software brightness/contrast/shadow-lift + supported camera exposure boost;
 * does NOT claim thermal or infrared imaging capability.
 */
data class NightVisionState(
    val enabled: Boolean = false,
    val isLowLightDetected: Boolean = false,
    val showSuggestion: Boolean = false,
    val exposureBoostApplied: Int = 0,
    val meanLuminance: Float = 128f,
    val modeLabel: String = "OFF"
)

object NightVisionEngine {
    const val LOW_LIGHT_SUGGESTION_COOLDOWN_MS = 45_000L
    const val LOW_LIGHT_LUMINANCE_THRESHOLD = 72f

    /**
     * Computes a safe upward CameraX exposure compensation target when software Night Vision
     * is turned ON. Never exceeds the camera's reported [exposureRange].
     */
    fun recommendedExposureIndex(
        exposureRange: IntRange,
        isLowLight: Boolean
    ): Int {
        if (exposureRange.last <= exposureRange.first) return 0
        val maxEv = exposureRange.last
        val fraction = if (isLowLight) 0.70f else 0.40f
        return (maxEv * fraction).toInt().coerceIn(exposureRange.first, maxEv)
    }

    /**
     * Returns true when a one-time low-light Night Vision suggestion voice/HUD prompt
     * should fire (respects cooldown so it never nags continuously).
     */
    fun shouldSuggestLowLight(
        isLowLight: Boolean,
        nightVisionEnabled: Boolean,
        nowMs: Long,
        lastSuggestedMs: Long
    ): Boolean {
        if (!isLowLight || nightVisionEnabled) return false
        return lastSuggestedMs == 0L || (nowMs - lastSuggestedMs) >= LOW_LIGHT_SUGGESTION_COOLDOWN_MS
    }

    fun buildState(
        enabled: Boolean,
        meanLuminance: Float,
        isLowLight: Boolean,
        exposureBoostApplied: Int
    ): NightVisionState = NightVisionState(
        enabled = enabled,
        isLowLightDetected = isLowLight || meanLuminance < LOW_LIGHT_LUMINANCE_THRESHOLD,
        showSuggestion = (isLowLight || meanLuminance < LOW_LIGHT_LUMINANCE_THRESHOLD) && !enabled,
        exposureBoostApplied = if (enabled) exposureBoostApplied else 0,
        meanLuminance = meanLuminance,
        modeLabel = when {
            enabled -> "NV ON (SW)"
            isLowLight || meanLuminance < LOW_LIGHT_LUMINANCE_THRESHOLD -> "LOW LIGHT"
            else -> "NV OFF"
        }
    )
}
