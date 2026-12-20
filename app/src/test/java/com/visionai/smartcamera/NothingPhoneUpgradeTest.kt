package com.visionai.smartcamera

import com.visionai.smartcamera.data.model.ModelRepository
import com.visionai.smartcamera.domain.logic.AlertPriority
import com.visionai.smartcamera.domain.logic.DashcamKinematicsEngine
import com.visionai.smartcamera.domain.logic.HorizonStabilizer
import com.visionai.smartcamera.domain.logic.LongRangeRoiMerger
import com.visionai.smartcamera.domain.logic.PerClassCooldowns
import com.visionai.smartcamera.domain.logic.VoiceAlertQueue
import com.visionai.smartcamera.domain.model.AppSettings
import com.visionai.smartcamera.domain.model.CameraCalibrationConfig
import com.visionai.smartcamera.domain.model.DetectedObject
import com.visionai.smartcamera.domain.model.NormalizedBox
import com.visionai.smartcamera.domain.model.ObjectCategory
import com.visionai.smartcamera.domain.model.PerformancePreset
import com.visionai.smartcamera.domain.model.SpeedReliability
import com.visionai.smartcamera.domain.model.TrackedObject
import com.visionai.smartcamera.domain.model.VehicleTelemetry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class NothingPhoneUpgradeTest {

    @Test
    fun appSettings_defaultsMatchBalancedAnd65PercentConfidence() {
        val defaults = AppSettings()
        assertEquals(PerformancePreset.BALANCED, defaults.performancePreset)
        assertEquals(5, defaults.inferenceFps)
        assertEquals(0.65f, defaults.confidenceThreshold, 0.001f)
        assertTrue(defaults.thermalAutoThrottle)
        assertTrue(defaults.laneGuidesEnabled)
    }

    @Test
    fun horizonStabilizer_smoothsSpikesAndRespectsAutoBaselineAndReset() {
        val stabilizer = HorizonStabilizer(emaAlpha = 0.2f, maxStepDegPerSample = 4f)
        val first = stabilizer.update(rawRollDeg = 1.0f, rawPitchDeg = 10.0f, isManuallyCalibrated = false)
        assertTrue(first.isSensorActive)
        assertEquals(1.0f, first.rollDeg, 0.01f)
        assertFalse(first.isLocked)

        stabilizer.captureAutoHorizonBaseline()
        // Sudden bump spike (+30 deg roll) must be clamped by maxStepDegPerSample and EMA
        val bumped = stabilizer.update(
            rawRollDeg = 31.0f,
            rawPitchDeg = 20.0f,
            opticalShiftYNorm = 0.08f,
            isManuallyCalibrated = true
        )
        assertTrue(bumped.isOpticalGuardActive)
        assertTrue("Roll should be damped well below 31 deg, got ${bumped.rollDeg}", bumped.rollDeg < 5f)
        assertTrue(bumped.isLocked)

        stabilizer.reset()
        val afterReset = stabilizer.update(rawRollDeg = 0f, rawPitchDeg = 0f, isManuallyCalibrated = false)
        assertFalse(afterReset.isLocked)
        assertEquals(0f, afterReset.rollDeg, 0.01f)
    }

    @Test
    fun longRangeRoiMerger_remapsCoordinatesAndDeduplicatesAgainstFullFrame() {
        val roi = LongRangeRoiMerger.defaultCenterRoi(horizonYRatio = 0.50f)
        assertEquals(0.25f, roi.left, 0.001f)
        assertEquals(0.75f, roi.right, 0.001f)

        val fullDet = DetectedObject(
            label = "car",
            category = ObjectCategory.CAR,
            confidence = 0.55f,
            boundingBox = NormalizedBox(0.40f, 0.40f, 0.60f, 0.60f),
            timestampMs = 1000L
        )
        // Same car seen inside the center ROI (mapped box == [0.40, 0.40, 0.60, 0.60]) with higher confidence
        val roiDetSame = DetectedObject(
            label = "car",
            category = ObjectCategory.CAR,
            confidence = 0.82f,
            boundingBox = NormalizedBox(0.30f, 0.30f, 0.70f, 0.70f),
            timestampMs = 1000L
        )
        // Distant truck missed by full frame, caught only by ROI
        val roiDetFarTruck = DetectedObject(
            label = "truck",
            category = ObjectCategory.TRUCK,
            confidence = 0.61f,
            boundingBox = NormalizedBox(0.10f, 0.10f, 0.25f, 0.30f),
            timestampMs = 1000L
        )

        val merged = LongRangeRoiMerger.mergeWithFullFrame(
            fullFrameDetections = listOf(fullDet),
            roiDetections = listOf(roiDetSame, roiDetFarTruck),
            roi = roi
        )
        assertEquals(2, merged.size)
        val mergedCar = merged.first { it.category == ObjectCategory.CAR }
        assertEquals(0.82f, mergedCar.confidence, 0.001f)
        val mergedTruck = merged.first { it.category == ObjectCategory.TRUCK }
        assertEquals(0.30f, mergedTruck.boundingBox.left, 0.01f)
    }

    @Test
    fun voiceAlertQueue_emitsStrictDevanagariHindiUrgentPriorityAndCooldowns() {
        val queue = VoiceAlertQueue()
        val cooldowns = PerClassCooldowns(vehicleCooldownSec = 6, pedestrianCooldownSec = 5, signCooldownSec = 12)
        val truck = TrackedObject(
            trackId = 1,
            label = "truck",
            category = ObjectCategory.TRUCK,
            confidence = 0.85f,
            boundingBox = NormalizedBox(0.40f, 0.35f, 0.60f, 0.65f),
            firstSeenMs = 0L,
            lastSeenMs = 1000L,
            consecutiveHits = 3
        )
        val truckTel = VehicleTelemetry(
            trackId = 1,
            label = "truck",
            category = ObjectCategory.TRUCK,
            confidence = 0.85f,
            boundingBox = truck.boundingBox,
            estimatedDistanceMeters = 14f,
            isDistanceEstimated = true,
            estimatedSpeedKmh = 48f,
            isSpeedAvailable = true,
            speedStatusNote = "Estimated"
        )

        val alert = queue.buildNextRoadAlert(listOf(truck), listOf(truckTel), cooldowns, nowMs = 1000L)
        assertNotNull(alert)
        assertEquals(AlertPriority.URGENT_ROAD, alert!!.priority)
        assertTrue(alert.hindiText.contains("ट्रक"))
        assertTrue(alert.hindiText.contains("14 मीटर"))
        assertTrue(alert.hindiText.contains("48 किलोमीटर प्रति घंटा"))

        // Within cooldown: must be suppressed
        assertNull(queue.buildNextRoadAlert(listOf(truck), listOf(truckTel), cooldowns, nowMs = 3000L))

        // Same trackId still visible at same distance after 7s: must NOT spam repeatedly
        assertNull(queue.buildNextRoadAlert(listOf(truck), listOf(truckTel), cooldowns, nowMs = 8000L))

        // After 25s AND >= 5m closer approach: allowed to re-alert urgently
        val closerTel = truckTel.copy(estimatedDistanceMeters = 8f)
        val second = queue.buildNextRoadAlert(listOf(truck), listOf(closerTel), cooldowns, nowMs = 27000L)
        assertNotNull(second)

        // Stationary traffic sign must NOT speak speed
        val sign = TrackedObject(
            trackId = 8,
            label = "stop sign",
            category = ObjectCategory.TRAFFIC_SIGN,
            confidence = 0.78f,
            boundingBox = NormalizedBox(0.75f, 0.20f, 0.85f, 0.35f),
            firstSeenMs = 0L,
            lastSeenMs = 8000L,
            consecutiveHits = 3
        )
        val signText = queue.formatHindiAlert(sign, distanceMeters = 31f, speedKmh = 0f)
        assertTrue(signText.contains("दाईं तरफ"))
        assertTrue(signText.contains("स्टॉप साइन"))
        assertFalse(signText.contains("किलोमीटर"))
    }

    @Test
    fun dashcamKinematics_clampsTrafficSignToZeroAndRespectsHoodMask() {
        val engine = DashcamKinematicsEngine()
        val cal = CameraCalibrationConfig(
            isCalibrated = true,
            focalLengthPx = 900f,
            cameraHeightMeters = 1.3f,
            frameWidthPx = 960,
            frameHeightPx = 1280,
            horizonYRatio = 0.50f,
            referenceFrameWidthPx = 960,
            hoodMaskRatio = 0.20f
        )
        val stopSign = TrackedObject(
            trackId = 8,
            label = "stop sign",
            category = ObjectCategory.TRAFFIC_SIGN,
            confidence = 0.80f,
            boundingBox = NormalizedBox(0.70f, 0.25f, 0.80f, 0.38f),
            firstSeenMs = 0L,
            lastSeenMs = 500L,
            consecutiveHits = 3
        )
        val hoodGlareFalseCar = TrackedObject(
            trackId = 9,
            label = "car",
            category = ObjectCategory.CAR,
            confidence = 0.55f,
            boundingBox = NormalizedBox(0.30f, 0.85f, 0.70f, 0.99f),
            firstSeenMs = 0L,
            lastSeenMs = 500L,
            consecutiveHits = 3
        )

        val (telemetries, _) = engine.analyze(listOf(stopSign, hoodGlareFalseCar), cal, timestampMs = 500L)
        assertEquals("Hood-masked detection must be ignored", 1, telemetries.size)
        val signTel = telemetries.first()
        assertEquals(8, signTel.trackId)
        assertEquals(0f, signTel.estimatedSpeedKmh ?: -1f, 0.001f)
        assertTrue(signTel.isStationary)
        assertTrue(signTel.isSpeedAvailable)
        assertEquals(SpeedReliability.CALIBRATED_ESTIMATE, signTel.speedReliability)
    }

    @Test
    fun modelRepository_computesRealSha256ForBundledModel() {
        val candidates = listOf(
            File("src/main/assets/models/efficientdet_lite0.tflite"),
            File("app/src/main/assets/models/efficientdet_lite0.tflite")
        )
        val modelFile = candidates.firstOrNull { it.exists() }
        assertNotNull("Bundled efficientdet_lite0.tflite must exist", modelFile)
        val sha = ModelRepository.computeSha256(modelFile!!)
        assertEquals(64, sha.length)
        assertTrue(sha.all { it in '0'..'9' || it in 'a'..'f' })
    }
}
