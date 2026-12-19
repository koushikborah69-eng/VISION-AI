package com.visionai.smartcamera.domain.logic

import kotlin.math.abs

data class HorizonState(
    val rollDeg: Float = 0f,
    val pitchDeg: Float = 0f,
    val horizonYRatio: Float = 0.50f,
    val isLocked: Boolean = false,
    val isSensorActive: Boolean = false,
    val isOpticalGuardActive: Boolean = false
)

/**
 * Pure-Kotlin IMU + optical-flow tilt guard stabilizer for Dashcam/HUD horizon lock.
 * Smooths raw gravity/rotation-vector roll and pitch using EMA filtering and suppresses
 * sudden transient spikes from braking, acceleration, or road bumps.
 */
class HorizonStabilizer(
    private val emaAlpha: Float = 0.14f,
    private val maxStepDegPerSample: Float = 4.5f,
    private val verticalFovDeg: Float = 56f
) {
    private var smoothedRollDeg: Float = 0f
    private var smoothedPitchDeg: Float = 0f
    private var calibratedPitchBaselineDeg: Float = 0f
    private var hasSample: Boolean = false
    private var hasCalibrationBaseline: Boolean = false

    @Synchronized
    fun update(
        rawRollDeg: Float,
        rawPitchDeg: Float,
        opticalShiftYNorm: Float = 0f,
        isManuallyCalibrated: Boolean = false,
        baseHorizonYRatio: Float = 0.50f
    ): HorizonState {
        if (!rawRollDeg.isFinite() || !rawPitchDeg.isFinite()) {
            return HorizonState(
                rollDeg = smoothedRollDeg,
                pitchDeg = smoothedPitchDeg,
                horizonYRatio = baseHorizonYRatio.coerceIn(0.28f, 0.72f),
                isLocked = hasSample && (isManuallyCalibrated || hasCalibrationBaseline),
                isSensorActive = hasSample
            )
        }

        // Optical-flow tilt guard: if frame jumps sharply vertically while IMU is quiet, damp alpha strongly
        val opticalBump = abs(opticalShiftYNorm) > 0.045f
        val effectiveAlpha = if (opticalBump) emaAlpha * 0.35f else emaAlpha

        if (!hasSample) {
            smoothedRollDeg = rawRollDeg.coerceIn(-45f, 45f)
            smoothedPitchDeg = rawPitchDeg.coerceIn(-45f, 45f)
            calibratedPitchBaselineDeg = smoothedPitchDeg
            hasSample = true
        } else {
            val clampedRollTarget = smoothedRollDeg +
                (rawRollDeg - smoothedRollDeg).coerceIn(-maxStepDegPerSample, maxStepDegPerSample)
            val clampedPitchTarget = smoothedPitchDeg +
                (rawPitchDeg - smoothedPitchDeg).coerceIn(-maxStepDegPerSample, maxStepDegPerSample)

            smoothedRollDeg = (smoothedRollDeg * (1f - effectiveAlpha) + clampedRollTarget * effectiveAlpha)
                .coerceIn(-45f, 45f)
            smoothedPitchDeg = (smoothedPitchDeg * (1f - effectiveAlpha) + clampedPitchTarget * effectiveAlpha)
                .coerceIn(-45f, 45f)
        }

        val deltaPitch = smoothedPitchDeg - calibratedPitchBaselineDeg
        val pitchOffsetNorm = (deltaPitch / verticalFovDeg.coerceAtLeast(25f)).coerceIn(-0.18f, 0.18f)
        val stabilizedHorizonY = (baseHorizonYRatio + pitchOffsetNorm).coerceIn(0.28f, 0.72f)
        val rollSmallEnough = abs(smoothedRollDeg) <= 18f

        return HorizonState(
            rollDeg = smoothedRollDeg,
            pitchDeg = smoothedPitchDeg,
            horizonYRatio = stabilizedHorizonY,
            isLocked = (isManuallyCalibrated || hasCalibrationBaseline) && rollSmallEnough,
            isSensorActive = true,
            isOpticalGuardActive = opticalBump
        )
    }

    @Synchronized
    fun captureAutoHorizonBaseline(): Float {
        calibratedPitchBaselineDeg = smoothedPitchDeg
        hasCalibrationBaseline = hasSample
        return calibratedPitchBaselineDeg
    }

    @Synchronized
    fun reset() {
        smoothedRollDeg = 0f
        smoothedPitchDeg = 0f
        calibratedPitchBaselineDeg = 0f
        hasSample = false
        hasCalibrationBaseline = false
    }
}
