package com.visionai.smartcamera

import com.visionai.smartcamera.domain.logic.CameraMotionEstimator
import com.visionai.smartcamera.domain.logic.DashcamKinematicsEngine
import com.visionai.smartcamera.domain.logic.ObjectTracker
import com.visionai.smartcamera.domain.model.CameraCalibrationConfig
import com.visionai.smartcamera.domain.model.DetectedObject
import com.visionai.smartcamera.domain.model.NormalizedBox
import com.visionai.smartcamera.domain.model.ObjectCategory
import com.visionai.smartcamera.domain.model.SpeedReliability
import com.visionai.smartcamera.domain.model.TrackedObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class LongDistanceSpeedAndTrackingTest {

    private fun makeCalibration(
        widthPx: Int = 1280,
        heightPx: Int = 960,
        focalLengthPx: Float = 1440f,
        cameraHeightMeters: Float = 1.4f,
        horizonYRatio: Float = 0.50f,
        egoSpeedMps: Float = 0f
    ) = CameraCalibrationConfig(
        isCalibrated = true,
        focalLengthPx = focalLengthPx,
        cameraHeightMeters = cameraHeightMeters,
        frameWidthPx = widthPx,
        frameHeightPx = heightPx,
        egoSpeedMetersPerSec = egoSpeedMps,
        horizonYRatio = horizonYRatio
    )

    private fun buildTexturedLuma(width: Int, height: Int, shiftX: Int = 0, baseLevel: Int = 120): IntArray {
        val out = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val sx = (x - shiftX).coerceIn(0, width - 1)
                // Distinct non-periodic vertical landmarks in upper scene so SAD shift is unambiguous
                val feature = when (sx) {
                    in 7..8 -> 90
                    in 13..15 -> -70
                    in 21..22 -> 80
                    else -> ((sx * 7 + y * 5) % 24) - 12
                }
                out[y * width + x] = (baseLevel + feature).coerceIn(0, 255)
            }
        }
        return out
    }

    @Test
    fun motionEstimator_flagsLowLightAndNormalScene() {
        val estimator = CameraMotionEstimator()
        val dark = IntArray(32 * 24) { 20 }
        val darkMetrics = estimator.analyzeLuminance(dark, 32, 24, 100L)
        assertTrue(darkMetrics.isLowLight)
        assertEquals(20f, darkMetrics.meanLuminance, 0.01f)

        val bright = buildTexturedLuma(32, 24, shiftX = 0, baseLevel = 140)
        val brightMetrics = estimator.analyzeLuminance(bright, 32, 24, 250L)
        assertFalse(brightMetrics.isLowLight)
        assertFalse(brightMetrics.isMotionBlurred)
    }

    @Test
    fun motionEstimator_flagsFlatBlurredScene() {
        val estimator = CameraMotionEstimator()
        val flat = IntArray(32 * 24) { 128 }
        val metrics = estimator.analyzeLuminance(flat, 32, 24, 100L)
        assertTrue(metrics.isMotionBlurred)
        assertEquals(0f, metrics.sharpnessScore, 0.01f)
    }

    @Test
    fun motionEstimator_detectsHorizontalCameraPanDirection() {
        val estimator = CameraMotionEstimator(gridWidth = 32, gridHeight = 24, maxShiftCells = 3)
        val frame1 = buildTexturedLuma(32, 24, shiftX = 0)
        val frame2 = buildTexturedLuma(32, 24, shiftX = 2)

        estimator.analyzeLuminance(frame1, 32, 24, 1000L)
        val m2 = estimator.analyzeLuminance(frame2, 32, 24, 1150L)
        // Content moved +2 cells right in frame2 => positive cameraShiftXNorm
        assertTrue("Expected positive shift, got ${m2.cameraShiftXNorm}", m2.cameraShiftXNorm > 0.04f)
        assertEquals(2f / 32f, m2.cameraShiftXNorm, 0.005f)
    }

    @Test
    fun kinematics_estimatesLongDistanceCarAndTruckBeyond10m() {
        val engine = DashcamKinematicsEngine()
        // Use 640x480 with focal 720 so very small distant widths (<32px) exercise perspective+pinhole blend
        val cal = makeCalibration(widthPx = 640, heightPx = 480, focalLengthPx = 720f, cameraHeightMeters = 1.4f)

        // Car width 1.8m at ~45m => widthPx ~= 28.8px => normWidth ~= 0.045f
        val distantCar = TrackedObject(
            trackId = 1,
            label = "Car",
            category = ObjectCategory.CAR,
            confidence = 0.62f,
            boundingBox = NormalizedBox(0.47f, 0.48f, 0.515f, 0.55f),
            firstSeenMs = 0L,
            lastSeenMs = 0L,
            consecutiveHits = 1
        )
        val (carDist, carMethod) = engine.estimateDistanceWithMethod(distantCar, cal)
        assertNotNull(carDist)
        assertTrue("Expected > 20m car distance, got $carDist", carDist!! > 20f)
        assertEquals("perspective+pinhole", carMethod)

        // Truck width 2.5m at ~35m on 1280x960 focal 1440
        val calHi = makeCalibration(widthPx = 1280, heightPx = 960, focalLengthPx = 1440f)
        val distantTruck = distantCar.copy(
            trackId = 2,
            label = "Truck",
            category = ObjectCategory.TRUCK,
            boundingBox = NormalizedBox(0.46f, 0.43f, 0.54f, 0.57f) // width 0.08 -> 102.4px -> ~35.15m
        )
        val (truckDist, truckMethod) = engine.estimateDistanceWithMethod(distantTruck, calHi)
        assertNotNull(truckDist)
        assertEquals(34.45f, truckDist!!, 1.0f)
        assertEquals("pinhole", truckMethod)
    }

    @Test
    fun kinematics_estimatesCrossingPedestrianSpeed() {
        val engine = DashcamKinematicsEngine()
        val cal = makeCalibration(widthPx = 1280, heightPx = 960, focalLengthPx = 1440f)

        // Person width 0.5m at ~12m => pixelWidth = 60px => normWidth = 0.046875f
        val widthNorm = (0.5f * 1440f / 12f) / 1280f
        var lastResult = emptyList<com.visionai.smartcamera.domain.model.VehicleTelemetry>()

        for (step in 0..4) {
            val t = step * 200L // 0..800ms
            // Lateral shift: ~1.5 m/s (~5.4 km/h) => dxNorm per sec = (1.5 * 1440 / 12) / 1280 = 0.140625
            val centerX = 0.35f + (0.140625f * (t / 1000f))
            val track = TrackedObject(
                trackId = 10,
                label = "Person",
                category = ObjectCategory.HUMAN,
                confidence = 0.78f,
                boundingBox = NormalizedBox(centerX - widthNorm / 2f, 0.45f, centerX + widthNorm / 2f, 0.65f),
                firstSeenMs = 0L,
                lastSeenMs = t,
                consecutiveHits = step + 1
            )
            lastResult = engine.analyze(listOf(track), cal, timestampMs = t, cameraShiftXNorm = 0f).first
        }

        val ped = lastResult.single()
        assertFalse("Pedestrian speed must stay disabled", ped.isSpeedAvailable)
        assertEquals(SpeedReliability.UNAVAILABLE, ped.speedReliability)
        assertNull(ped.estimatedSpeedKmh)
        assertNotNull("Pedestrian distance should still be computed for warnings", ped.estimatedDistanceMeters)
    }

    @Test
    fun kinematics_cameraMotionCompensationKeepsStationaryObjectAtZero() {
        val engine = DashcamKinematicsEngine()
        val cal = makeCalibration(widthPx = 1280, heightPx = 960, focalLengthPx = 1440f)
        val widthNorm = (1.8f * 1440f / 20f) / 1280f
        val panStep = 0.03f // camera pans each frame, shifting image content right by +0.03

        var lastResult = emptyList<com.visionai.smartcamera.domain.model.VehicleTelemetry>()
        for (step in 0..4) {
            val t = step * 200L
            val centerX = 0.40f + step * panStep
            val track = TrackedObject(
                trackId = 5,
                label = "Car",
                category = ObjectCategory.CAR,
                confidence = 0.85f,
                boundingBox = NormalizedBox(centerX - widthNorm / 2f, 0.48f, centerX + widthNorm / 2f, 0.60f),
                firstSeenMs = 0L,
                lastSeenMs = t,
                consecutiveHits = step + 1
            )
            val camShift = if (step == 0) 0f else panStep
            lastResult = engine.analyze(listOf(track), cal, timestampMs = t, cameraShiftXNorm = camShift).first
        }

        val car = lastResult.single()
        assertTrue(car.isSpeedAvailable)
        assertTrue("Expected stationary car after pan compensation, got ${car.estimatedSpeedKmh}", car.isStationary)
        assertEquals(0f, car.estimatedSpeedKmh!!, 0.01f)
    }

    @Test
    fun kinematics_tracksMultipleSimultaneousObjectsIndependentlyAndResets() {
        val engine = DashcamKinematicsEngine()
        val cal = makeCalibration(widthPx = 1280, heightPx = 960, focalLengthPx = 1440f, egoSpeedMps = 0f)

        var lastTelemetries = emptyList<com.visionai.smartcamera.domain.model.VehicleTelemetry>()
        for (step in 0..5) {
            val t = step * 200L
            // Car moving toward camera from 20m -> 10m (10 m/s = 36 km/h)
            val carDist = 20f - (step * 2.0f)
            val carW = (1.8f * 1440f / carDist) / 1280f
            val car = TrackedObject(
                trackId = 1,
                label = "Car",
                category = ObjectCategory.CAR,
                confidence = 0.9f,
                boundingBox = NormalizedBox(0.30f - carW / 2f, 0.5f, 0.30f + carW / 2f, 0.62f),
                firstSeenMs = 0L,
                lastSeenMs = t,
                consecutiveHits = step + 1
            )
            // Stationary bike at 15m
            val bikeW = (0.7f * 1440f / 15f) / 1280f
            val bike = TrackedObject(
                trackId = 2,
                label = "Motorcycle",
                category = ObjectCategory.BIKE,
                confidence = 0.8f,
                boundingBox = NormalizedBox(0.70f - bikeW / 2f, 0.52f, 0.70f + bikeW / 2f, 0.62f),
                firstSeenMs = 0L,
                lastSeenMs = t,
                consecutiveHits = step + 1
            )
            // Walking person at 12m (static box here -> 0 km/h)
            val pedW = (0.5f * 1440f / 12f) / 1280f
            val ped = TrackedObject(
                trackId = 3,
                label = "Person",
                category = ObjectCategory.HUMAN,
                confidence = 0.75f,
                boundingBox = NormalizedBox(0.85f - pedW / 2f, 0.45f, 0.85f + pedW / 2f, 0.65f),
                firstSeenMs = 0L,
                lastSeenMs = t,
                consecutiveHits = step + 1
            )
            lastTelemetries = engine.analyze(listOf(car, bike, ped), cal, timestampMs = t).first
        }

        val byId = lastTelemetries.associateBy { it.trackId }
        assertEquals(3, byId.size)
        val carSpeed = byId.getValue(1).estimatedSpeedKmh!!
        val bikeSpeed = byId.getValue(2).estimatedSpeedKmh!!
        val pedTel = byId.getValue(3)
        assertTrue("Expected moving car speed near 36 km/h, got $carSpeed", carSpeed in 28f..44f)
        assertEquals(0f, bikeSpeed, 0.01f)
        assertFalse("Pedestrian speed must be disabled", pedTel.isSpeedAvailable)
        assertNull(pedTel.estimatedSpeedKmh)

        engine.reset()
        // After reset, first frame must return ACQUIRING with null speed (no leftover history)
        val postReset = engine.analyze(
            tracks = listOf(
                TrackedObject(
                    trackId = 1,
                    label = "Car",
                    category = ObjectCategory.CAR,
                    confidence = 0.9f,
                    boundingBox = NormalizedBox(0.25f, 0.5f, 0.35f, 0.62f),
                    firstSeenMs = 2000L,
                    lastSeenMs = 2000L,
                    consecutiveHits = 1
                )
            ),
            calibration = cal,
            timestampMs = 2000L
        ).first.single()
        assertEquals(SpeedReliability.ACQUIRING, postReset.speedReliability)
        assertFalse(postReset.isSpeedAvailable)
    }

    @Test
    fun tracker_reidentifiesSmallDistantObjectAndHandlesOcclusionWithoutStaleBoxes() {
        val tracker = ObjectTracker(iouMatchThreshold = 0.25f, maxMissedFrames = 5)
        val det1 = DetectedObject("Car", ObjectCategory.CAR, 0.7f, NormalizedBox(0.40f, 0.48f, 0.44f, 0.52f), 0L)
        val t1 = tracker.update(listOf(det1), 0L).single()

        // Moves right by 0.05 (zero IoU overlap with previous 0.04-wide box!)
        val det2 = DetectedObject("Car", ObjectCategory.CAR, 0.72f, NormalizedBox(0.45f, 0.48f, 0.49f, 0.52f), 200L)
        val t2 = tracker.update(listOf(det2), 200L).single()
        assertEquals(t1.trackId, t2.trackId)

        // Occluded for 2 frames: must emit NO stale boxes!
        assertTrue(tracker.update(emptyList(), 400L).isEmpty())
        assertTrue(tracker.update(emptyList(), 600L).isEmpty())

        // Reappears near velocity-predicted position with same label -> keeps trackId
        val det5 = DetectedObject("Car", ObjectCategory.CAR, 0.74f, NormalizedBox(0.51f, 0.48f, 0.55f, 0.52f), 800L)
        val t5 = tracker.update(listOf(det5), 800L).single()
        assertEquals(t1.trackId, t5.trackId)
    }

    @Test
    fun tracker_keepsDistinctIdsForNearbyCarAndTruck() {
        val tracker = ObjectTracker(iouMatchThreshold = 0.25f, maxMissedFrames = 5)
        val car = DetectedObject("Car", ObjectCategory.CAR, 0.85f, NormalizedBox(0.30f, 0.48f, 0.42f, 0.60f), 0L)
        val truck = DetectedObject("Truck", ObjectCategory.TRUCK, 0.80f, NormalizedBox(0.36f, 0.42f, 0.54f, 0.62f), 0L)

        val frame1 = tracker.update(listOf(car, truck), 0L)
        val carId = frame1.first { it.label == "Car" }.trackId
        val truckId = frame1.first { it.label == "Truck" }.trackId
        assertNotEquals(carId, truckId)

        val car2 = car.copy(boundingBox = NormalizedBox(0.32f, 0.48f, 0.44f, 0.60f), timestampMs = 150L)
        val truck2 = truck.copy(boundingBox = NormalizedBox(0.38f, 0.42f, 0.56f, 0.62f), timestampMs = 150L)
        val frame2 = tracker.update(listOf(car2, truck2), 150L)
        assertEquals(carId, frame2.first { it.label == "Car" }.trackId)
        assertEquals(truckId, frame2.first { it.label == "Truck" }.trackId)
    }
}
