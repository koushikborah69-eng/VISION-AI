package com.visionai.smartcamera

import com.visionai.smartcamera.domain.logic.CoordinateMapper
import com.visionai.smartcamera.domain.logic.DashcamKinematicsEngine
import com.visionai.smartcamera.domain.logic.ObjectTracker
import com.visionai.smartcamera.domain.logic.ViewBox
import com.visionai.smartcamera.domain.model.CameraCalibrationConfig
import com.visionai.smartcamera.domain.model.DetectedObject
import com.visionai.smartcamera.domain.model.NormalizedBox
import com.visionai.smartcamera.domain.model.ObjectCategory
import com.visionai.smartcamera.domain.model.SpeedReliability
import com.visionai.smartcamera.domain.model.TrackedObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SpeedDisplayBugFixTest {

    private fun makeCalibration(
        isCalibrated: Boolean = true,
        focalLengthPx: Float = 1440f,
        frameWidthPx: Int = 1280,
        frameHeightPx: Int = 960,
        referenceFrameWidthPx: Int = 1280
    ) = CameraCalibrationConfig(
        isCalibrated = isCalibrated,
        focalLengthPx = focalLengthPx,
        cameraHeightMeters = 1.4f,
        egoSpeedMetersPerSec = 0f,
        frameWidthPx = frameWidthPx,
        frameHeightPx = frameHeightPx,
        horizonYRatio = 0.50f,
        referenceFrameWidthPx = referenceFrameWidthPx
    )

    @Test
    fun uncalibratedTrack_showsCalibrateBadgeAndLogsReason() {
        val logs = mutableListOf<String>()
        val engine = DashcamKinematicsEngine(diagnosticLogger = { logs += it })
        val uncal = makeCalibration(isCalibrated = false, focalLengthPx = 0f)
        val track = TrackedObject(
            trackId = 7,
            label = "Car",
            category = ObjectCategory.CAR,
            confidence = 0.80f,
            boundingBox = NormalizedBox(0.35f, 0.48f, 0.55f, 0.62f),
            firstSeenMs = 0L,
            lastSeenMs = 0L,
            consecutiveHits = 5
        )

        val telemetry = engine.analyze(listOf(track), uncal, timestampMs = 500L).first.single()
        assertFalse(telemetry.isSpeedAvailable)
        assertNull(telemetry.estimatedSpeedKmh)
        assertEquals(SpeedReliability.UNCALIBRATED, telemetry.speedReliability)
        assertEquals("CALIBRATE", telemetry.speedReliability.badgeLabel)
        assertTrue(logs.any { it.contains("track=#7") && it.contains("cat=CAR") && it.contains("calibrated=false") && it.contains("calibration-disabled") })
    }

    @Test
    fun briefSingleFrameDrop_preservesTrackHistoryAndResumesSpeedImmediately() {
        val tracker = ObjectTracker(iouMatchThreshold = 0.25f, maxMissedFrames = 8)
        val engine = DashcamKinematicsEngine()
        val cal = makeCalibration()

        var latestSpeed: Float? = null
        // Build 4-frame baseline (0..600ms) for a car approaching from 24m -> 18m (10 m/s = 36 km/h)
        for (step in 0..3) {
            val t = step * 200L
            val dist = 24f - step * 2f
            val w = (1.8f * 1440f / dist) / 1280f
            val det = DetectedObject("Car", ObjectCategory.CAR, 0.75f, NormalizedBox(0.5f - w / 2f, 0.48f, 0.5f + w / 2f, 0.60f), t)
            val tracks = tracker.update(listOf(det), t)
            latestSpeed = engine.analyze(tracks, cal, timestampMs = t).first.single().estimatedSpeedKmh
        }
        assertNotNull("Speed should be computed after 4 frames", latestSpeed)

        // Simulate 1-frame occlusion/detector drop at t=800ms: NO stale boxes/telemetry emitted
        val droppedTracks = tracker.update(emptyList(), 800L)
        assertTrue(droppedTracks.isEmpty())
        val droppedTel = engine.analyze(droppedTracks, cal, timestampMs = 800L).first
        assertTrue(droppedTel.isEmpty())

        // Car reappears at t=1000ms with same trackId: speed MUST resume immediately (not reset to ACQUIRING!)
        val distReappear = 14f
        val wReappear = (1.8f * 1440f / distReappear) / 1280f
        val detReappear = DetectedObject("Car", ObjectCategory.CAR, 0.78f, NormalizedBox(0.5f - wReappear / 2f, 0.48f, 0.5f + wReappear / 2f, 0.60f), 1000L)
        val resumedTracks = tracker.update(listOf(detReappear), 1000L)
        val resumedTel = engine.analyze(resumedTracks, cal, timestampMs = 1000L).first.single()
        assertEquals(1, resumedTel.trackId)
        assertTrue("Speed must resume immediately after 1-frame drop, was ${resumedTel.speedReliability}", resumedTel.isSpeedAvailable)
        assertEquals(SpeedReliability.CALIBRATED_ESTIMATE, resumedTel.speedReliability)
        assertNotNull(resumedTel.estimatedSpeedKmh)
    }

    @Test
    fun lowConfidenceDetection_stillReceivesSpeedEstimateWithoutUnnecessaryFiltering() {
        val engine = DashcamKinematicsEngine()
        val cal = makeCalibration()

        var lastTel: com.visionai.smartcamera.domain.model.VehicleTelemetry? = null
        for (step in 0..4) {
            val t = step * 200L
            val dist = 20f - step * 1.5f
            val w = (1.8f * 1440f / dist) / 1280f
            val lowConfTrack = TrackedObject(
                trackId = 3,
                label = "Car",
                category = ObjectCategory.CAR,
                confidence = 0.25f, // low confidence from detector — must NOT be suppressed here
                boundingBox = NormalizedBox(0.45f - w / 2f, 0.48f, 0.45f + w / 2f, 0.60f),
                firstSeenMs = 0L,
                lastSeenMs = t,
                consecutiveHits = step + 1
            )
            lastTel = engine.analyze(listOf(lowConfTrack), cal, timestampMs = t).first.single()
        }

        assertNotNull(lastTel)
        assertTrue(lastTel!!.isSpeedAvailable)
        assertNotNull(lastTel.estimatedSpeedKmh)
        assertTrue("Expected positive moving speed, got ${lastTel.estimatedSpeedKmh}", lastTel.estimatedSpeedKmh!! > 10f)
    }

    @Test
    fun stationaryObject_confirmsZeroKmh() {
        val engine = DashcamKinematicsEngine()
        val cal = makeCalibration()

        var lastTel: com.visionai.smartcamera.domain.model.VehicleTelemetry? = null
        for (step in 0..4) {
            val t = step * 200L
            val stationaryPed = TrackedObject(
                trackId = 9,
                label = "Person",
                category = ObjectCategory.HUMAN,
                confidence = 0.72f,
                boundingBox = NormalizedBox(0.48f, 0.45f, 0.53f, 0.68f),
                firstSeenMs = 0L,
                lastSeenMs = t,
                consecutiveHits = step + 1
            )
            lastTel = engine.analyze(listOf(stationaryPed), cal, timestampMs = t).first.single()
        }

        assertNotNull(lastTel)
        assertTrue(lastTel!!.isSpeedAvailable)
        assertTrue(lastTel.isStationary)
        assertEquals(0f, lastTel.estimatedSpeedKmh!!, 0.01f)
    }

    @Test
    fun referenceFrameWidth_scalesFocalLengthAcrossResolutionChange() {
        val cal640 = CameraCalibrationConfig(
            isCalibrated = true,
            focalLengthPx = 720f,
            frameWidthPx = 640,
            frameHeightPx = 480,
            referenceFrameWidthPx = 640
        )
        val cal1280 = cal640.copy(frameWidthPx = 1280, frameHeightPx = 960)
        assertEquals(720f, cal640.effectiveFocalLengthPx(), 0.01f)
        assertEquals(1440f, cal1280.effectiveFocalLengthPx(), 0.01f)

        val engine = DashcamKinematicsEngine()
        val box = NormalizedBox(0.40f, 0.45f, 0.60f, 0.65f) // width = 0.20 normalized
        val track = TrackedObject(1, "Car", ObjectCategory.CAR, 0.9f, box, 0L, 0L, 1)
        val d640 = engine.estimateDistanceMeters(track, cal640)!!
        val d1280 = engine.estimateDistanceMeters(track, cal1280)!!
        assertEquals(d640, d1280, 0.05f)
    }

    @Test
    fun diagnosticLogger_recordsAcquiringAndUnavailableReasons() {
        val logs = mutableListOf<String>()
        val engine = DashcamKinematicsEngine(diagnosticLogger = { logs += it })
        val cal = makeCalibration()

        // Frame 1: insufficient frames
        val t1 = TrackedObject(12, "Person", ObjectCategory.HUMAN, 0.6f, NormalizedBox(0.4f, 0.4f, 0.46f, 0.6f), 0L, 0L, 1)
        engine.analyze(listOf(t1), cal, timestampMs = 0L)
        assertTrue(logs.any { it.contains("track=#12") && it.contains("cat=HUMAN") && it.contains("insufficient-frames") })

        // Frame 2 & 3 very close in time: insufficient dt
        logs.clear()
        engine.analyze(listOf(t1.copy(lastSeenMs = 50L, consecutiveHits = 2)), cal, timestampMs = 50L)
        engine.analyze(listOf(t1.copy(lastSeenMs = 100L, consecutiveHits = 3)), cal, timestampMs = 100L)
        assertTrue(logs.any { it.contains("track=#12") && it.contains("insufficient-dt") })

        // Tiny object above horizon: distance unavailable
        logs.clear()
        val tiny = TrackedObject(15, "Car", ObjectCategory.CAR, 0.5f, NormalizedBox(0.50f, 0.20f, 0.501f, 0.21f), 0L, 0L, 1)
        val tinyTel = engine.analyze(listOf(tiny), cal, timestampMs = 150L).first.single()
        assertEquals(SpeedReliability.UNAVAILABLE, tinyTel.speedReliability)
        assertTrue(logs.any { it.contains("track=#15") && it.contains("distance-unavailable(too-small)") })
    }

    @Test
    fun labelPlacement_staysAnchoredToOwnBoundingBoxOnCollision() {
        val box1 = ViewBox(left = 200f, top = 300f, right = 420f, bottom = 520f)
        val box2 = ViewBox(left = 220f, top = 310f, right = 460f, bottom = 560f)

        val p1 = CoordinateMapper.computeLabelPlacement(
            box = box1,
            pillWidth = 180f,
            pillHeight = 64f,
            viewWidth = 1080f,
            viewHeight = 1920f,
            safeTopPx = 100f,
            safeBottomPx = 200f
        )
        val p2 = CoordinateMapper.computeLabelPlacement(
            box = box2,
            pillWidth = 180f,
            pillHeight = 64f,
            viewWidth = 1080f,
            viewHeight = 1920f,
            safeTopPx = 100f,
            safeBottomPx = 200f,
            occupied = listOf(p1)
        )
        assertFalse("Labels should not overlap", p1.overlaps(p2))
        // p2 must remain attached near box2's vertical extent (above top, inside, or right below bottom)
        assertTrue(
            "Expected p2 near box2 [${box2.top}..${box2.bottom}], got top=${p2.top}",
            abs(p2.top - box2.top) < 280f
        )
    }
}
