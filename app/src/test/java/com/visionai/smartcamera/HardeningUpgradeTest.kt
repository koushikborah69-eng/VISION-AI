package com.visionai.smartcamera

import com.visionai.smartcamera.domain.logic.CoordinateMapper
import com.visionai.smartcamera.domain.logic.DashcamKinematicsEngine
import com.visionai.smartcamera.domain.logic.ObjectTracker
import com.visionai.smartcamera.domain.model.CameraCalibrationConfig
import com.visionai.smartcamera.domain.model.DetectedObject
import com.visionai.smartcamera.domain.model.NormalizedBox
import com.visionai.smartcamera.domain.model.ObjectCategory
import com.visionai.smartcamera.domain.model.TrackedObject
import com.visionai.smartcamera.sensors.CompassState
import com.visionai.smartcamera.sensors.GpsLockStatus
import com.visionai.smartcamera.sensors.GpsTelemetryState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HardeningUpgradeTest {

    @Test
    fun gpsLockStatus_usesExactRequiredLabelsAndClearsStaleSpeed() {
        assertEquals("OFF", GpsLockStatus.PROVIDER_DISABLED.statusLabel)
        assertEquals("PERMISSION REQUIRED", GpsLockStatus.NO_PERMISSION.statusLabel)
        assertEquals("SEARCHING", GpsLockStatus.SEARCHING.statusLabel)
        assertEquals("GPS LOCKED", GpsLockStatus.LOCKED.statusLabel)

        val fresh = GpsTelemetryState(
            status = GpsLockStatus.LOCKED,
            hasPermission = true,
            speedMetersPerSec = 10f,
            accuracyMeters = 6f,
            lastFixTimestampMs = 100_000L,
            providerName = "GPS"
        )
        assertEquals(36f, fresh.speedKmh ?: -1f, 0.01f)
        assertEquals("36 km/h", fresh.formattedSpeed())

        // Still fresh at +10s
        val stillFresh = fresh.evaluateStaleness(nowMs = 110_000L)
        assertEquals(GpsLockStatus.LOCKED, stillFresh.status)
        assertEquals("36 km/h", stillFresh.formattedSpeed())

        // Stale at +20s -> drops to SEARCHING and clears speed to "-- km/h"
        val stale = fresh.evaluateStaleness(nowMs = 120_000L)
        assertEquals(GpsLockStatus.SEARCHING, stale.status)
        assertTrue(stale.isFixStale)
        assertNull(stale.speedKmh)
        assertEquals("-- km/h", stale.formattedSpeed())
    }

    @Test
    fun compassAzimuth_normalizesAndSmoothsShortestArcAcrossNorth() {
        assertEquals(350f, CompassState.normalizeAzimuth(-10f), 0.01f)
        assertEquals(15f, CompassState.normalizeAzimuth(375f), 0.01f)

        // Crossing 359° -> 2° must move clockwise by +0.6° (to 359.6°), NOT swing through 180°
        val smoothedNorth = CompassState.smoothAzimuth(prevDeg = 359f, rawDeg = 2f, alpha = 0.20f)
        assertEquals(359.6f, smoothedNorth, 0.05f)

        // Crossing 1° -> 358° must move counter-clockwise by -0.6° (to 0.4°)
        val smoothedSouthbound = CompassState.smoothAzimuth(prevDeg = 1f, rawDeg = 358f, alpha = 0.20f)
        assertEquals(0.4f, smoothedSouthbound, 0.05f)
    }

    @Test
    fun distanceFilter_clampsSingleFrameOutlierAndAcceptsSustainedChange() {
        // First sample accepted as-is
        val (d0, o0) = DashcamKinematicsEngine.filterDistanceSample(null, 20f, 0)
        assertEquals(20f, d0, 0.01f)
        assertEquals(0, o0)

        // Single wild jump 20m -> 45m (>55%) is clamped to +25% (25m) and flagged
        val (d1, o1) = DashcamKinematicsEngine.filterDistanceSample(d0, 45f, o0)
        assertEquals(25f, d1, 0.01f)
        assertEquals(1, o1)

        // Second consecutive high reading is accepted via responsive EMA (0.72 alpha)
        val (d2, o2) = DashcamKinematicsEngine.filterDistanceSample(d1, 45f, o1)
        assertEquals(25f * 0.28f + 45f * 0.72f, d2, 0.05f)
        assertEquals(0, o2)
    }

    @Test
    fun distanceEstimation_excludesGroundPlaneForElevatedTrafficSigns() {
        val cal = CameraCalibrationConfig(
            isCalibrated = true,
            focalLengthPx = 1200f,
            cameraHeightMeters = 1.4f,
            horizonYRatio = 0.45f,
            frameWidthPx = 1280,
            frameHeightPx = 960,
            referenceFrameWidthPx = 1280
        )
        // Tiny stop sign whose box bottom happens to sit below horizonYRatio
        val sign = TrackedObject(
            trackId = 1,
            label = "stop sign",
            category = ObjectCategory.TRAFFIC_SIGN,
            confidence = 0.85f,
            boundingBox = NormalizedBox(0.50f, 0.46f, 0.515f, 0.55f),
            firstSeenMs = 0L,
            lastSeenMs = 200L,
            consecutiveHits = 2
        )
        val engine = DashcamKinematicsEngine()
        val (_, method) = engine.estimateDistanceWithMethod(sign, cal)
        assertFalse("Elevated traffic sign must not use ground-plane contact math, got: $method", method.contains("ground"))
        assertFalse("Elevated traffic sign must not blend perspective ground-plane, got: $method", method.contains("persp"))
    }

    @Test
    fun objectTracker_expiresStaleCoastedBoxesByWallClockAge() {
        val tracker = ObjectTracker(
            iouMatchThreshold = 0.25f,
            maxMissedFrames = 10,
            maxCoastFrames = 4,
            minHitsToCoast = 2,
            maxCoastAgeMs = 800L
        )
        val det1 = DetectedObject("car", ObjectCategory.CAR, 0.85f, NormalizedBox(0.4f, 0.4f, 0.6f, 0.6f), timestampMs = 1000L)
        val det2 = DetectedObject("car", ObjectCategory.CAR, 0.85f, NormalizedBox(0.4f, 0.4f, 0.6f, 0.6f), timestampMs = 1200L)
        assertEquals(1, tracker.update(listOf(det1), 1000L).size)
        val established = tracker.update(listOf(det2), 1200L)
        assertEquals(1, established.size)
        val trackId = established.single().trackId

        // Brief miss at +300ms (within 800ms coast age): coasts safely with same track ID
        val coasted = tracker.update(emptyList(), 1500L)
        assertEquals(1, coasted.size)
        assertEquals(trackId, coasted.single().trackId)
        assertTrue(coasted.single().isCoasted)

        // Low-FPS stall at +950ms (past 800ms coast age): must drop stale ghost box
        val expired = tracker.update(emptyList(), 2150L)
        assertTrue("Stale coasted box must expire after maxCoastAgeMs", expired.isEmpty())
    }

    @Test
    fun coordinateMapper_portraitFillCenterMapsAndDropsCroppedBoxes() {
        // Portrait 9:16 screen (1080x2400) displaying upright 3:4 frame (960x1280)
        // scale = 2400/1280 = 1.875, scaledW = 1800, offsetX = (1080 - 1800)/2 = -360
        val centerBox = NormalizedBox(0.4f, 0.25f, 0.6f, 0.75f)
        val mapped = CoordinateMapper.mapFillCenterBox(
            box = centerBox,
            frameWidth = 960,
            frameHeight = 1280,
            viewWidth = 1080f,
            viewHeight = 2400f
        )
        assertTrue(mapped.isVisible)
        assertEquals(360f, mapped.left, 0.5f)
        assertEquals(720f, mapped.right, 0.5f)
        assertEquals(600f, mapped.top, 0.5f)
        assertEquals(1800f, mapped.bottom, 0.5f)

        // Far-left box completely outside symmetric side crop must not be visible
        val croppedOut = NormalizedBox(0.01f, 0.3f, 0.15f, 0.6f) // rawR = 0.15*1800 - 360 = -90
        val croppedMapped = CoordinateMapper.mapFillCenterBox(
            box = croppedOut,
            frameWidth = 960,
            frameHeight = 1280,
            viewWidth = 1080f,
            viewHeight = 2400f
        )
        assertFalse(croppedMapped.isVisible)

        // Zero viewport safety
        val zeroView = CoordinateMapper.mapFillCenterBox(centerBox, 960, 1280, 0f, 0f)
        assertFalse(zeroView.isVisible)

        // Horizontal mirror sanity (e.g., if caller passes unmirrored selfie coordinates)
        val rightSide = NormalizedBox(0.7f, 0.3f, 0.8f, 0.5f)
        val mirrored = CoordinateMapper.mapFillCenterBox(
            box = rightSide,
            frameWidth = 1080,
            frameHeight = 2400,
            viewWidth = 1080f,
            viewHeight = 2400f,
            mirrorHorizontally = true
        )
        assertTrue(mirrored.isVisible)
        assertEquals(0.2f * 1080f, mirrored.left, 0.5f)
        assertEquals(0.3f * 1080f, mirrored.right, 0.5f)
    }
}
