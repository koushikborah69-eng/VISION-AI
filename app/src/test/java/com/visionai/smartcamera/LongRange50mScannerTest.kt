package com.visionai.smartcamera

import com.visionai.smartcamera.domain.logic.DashcamKinematicsEngine
import com.visionai.smartcamera.domain.logic.DetectionVerifier
import com.visionai.smartcamera.domain.logic.LabelPlacement
import com.visionai.smartcamera.domain.logic.LongRangeRoiMerger
import com.visionai.smartcamera.domain.logic.ObjectTracker
import com.visionai.smartcamera.domain.logic.PerClassCooldowns
import com.visionai.smartcamera.domain.logic.TrackingLineHelper
import com.visionai.smartcamera.domain.logic.ViewBox
import com.visionai.smartcamera.domain.logic.VoiceAlertQueue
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

/**
 * Synthetic unit verification for the 50m long-range JARVIS scanner upgrade.
 * NOTE: These are deterministic geometry/logic unit tests; real optical 5m-50m camera
 * detection still requires physical-device outdoor road testing.
 */
class LongRange50mScannerTest {

    private val roadCal = CameraCalibrationConfig(
        isCalibrated = true,
        focalLengthPx = 900f,
        cameraHeightMeters = 1.3f,
        frameWidthPx = 1080,
        frameHeightPx = 1920,
        horizonYRatio = 0.48f,
        referenceFrameWidthPx = 1080
    )

    @Test
    fun syntheticVehicles_at5mTo50m_passGeometryAndEstimateAccurateDistance() {
        val engine = DashcamKinematicsEngine()
        val targetDistances = listOf(5f, 10f, 20f, 30f, 40f, 50f)
        val carWidthMeters = ObjectCategory.typicalWidthMeters(ObjectCategory.CAR)!!

        for ((idx, distM) in targetDistances.withIndex()) {
            val normW = (carWidthMeters * roadCal.focalLengthPx) / (distM * roadCal.frameWidthPx)
            val normH = (normW * 0.72f).coerceAtLeast(0.014f)
            val bottom = (roadCal.horizonYRatio + (roadCal.cameraHeightMeters * roadCal.focalLengthPx) / (distM * roadCal.frameHeightPx))
                .coerceIn(roadCal.horizonYRatio + 0.01f, 0.96f)
            val box = NormalizedBox(
                left = (0.5f - normW * 0.5f).coerceAtLeast(0.02f),
                top = (bottom - normH).coerceAtLeast(0.02f),
                right = (0.5f + normW * 0.5f).coerceAtMost(0.98f),
                bottom = bottom
            )
            val geomRejection = DetectionVerifier.checkGeometrySanity("car", ObjectCategory.CAR, 0.68f, box)
            assertNull("Car at ${distM}m should pass geometry check (got $geomRejection, box=$box)", geomRejection)

            val track = TrackedObject(
                trackId = idx + 1,
                label = "car",
                category = ObjectCategory.CAR,
                confidence = 0.68f,
                boundingBox = box,
                firstSeenMs = 0L,
                lastSeenMs = 0L,
                consecutiveHits = 3
            )
            val estimated = engine.estimateDistanceMeters(track, roadCal)
            assertNotNull("Expected calibrated distance for ${distM}m car", estimated)
            assertEquals("Distance estimate drift too high at ${distM}m", distM, estimated!!, distM * 0.20f)
        }
    }

    @Test
    fun longRangeHorizonRoi_zoomsHorizonAndDeduplicatesMergedVehicles() {
        val roi = LongRangeRoiMerger.longRangeHorizonRoi(horizonYRatio = 0.48f)
        assertTrue("ROI should magnify by > 2x width", roi.width <= 0.45f)
        assertTrue("ROI should magnify by > 2x height", roi.height <= 0.45f)

        val fullFrameCar = DetectedObject(
            label = "car",
            category = ObjectCategory.CAR,
            confidence = 0.62f,
            boundingBox = NormalizedBox(0.45f, 0.44f, 0.55f, 0.52f),
            timestampMs = 1000L
        )
        // Same distant car seen with higher confidence inside the zoomed ROI crop
        val roiCarLocal = DetectedObject(
            label = "car",
            category = ObjectCategory.CAR,
            confidence = 0.84f,
            boundingBox = NormalizedBox(
                left = (0.45f - roi.left) / roi.width,
                top = (0.44f - roi.top) / roi.height,
                right = (0.55f - roi.left) / roi.width,
                bottom = (0.52f - roi.top) / roi.height
            ),
            timestampMs = 1000L
        )
        val merged = LongRangeRoiMerger.mergeWithFullFrame(
            fullFrameDetections = listOf(fullFrameCar),
            roiDetections = listOf(roiCarLocal),
            roi = roi
        )
        assertEquals("Duplicate full-frame + ROI vehicle must merge into 1 box", 1, merged.size)
        assertEquals(0.84f, merged.first().confidence, 0.01f)
    }

    @Test
    fun speedCalloutLinks_bindEachOverlappingVehicleStrictlyToItsOwnPill() {
        val carABox = ViewBox(left = 200f, top = 500f, right = 380f, bottom = 640f, isVisible = true)
        val carBBox = ViewBox(left = 340f, top = 510f, right = 520f, bottom = 650f, isVisible = true)

        val pillA = LabelPlacement(left = 230f, top = 420f, width = 120f, height = 42f, placedAbove = true)
        val pillB = LabelPlacement(left = 370f, top = 365f, width = 120f, height = 42f, placedAbove = true) // shifted up to avoid overlap

        val linkA = TrackingLineHelper.computeSpeedCalloutLink(1, ObjectCategory.CAR, "car", carABox, pillA)
        val linkB = TrackingLineHelper.computeSpeedCalloutLink(2, ObjectCategory.TRUCK, "truck", carBBox, pillB)

        assertNotNull(linkA)
        assertNotNull(linkB)
        assertEquals(1, linkA!!.trackId)
        assertEquals(290f, linkA.originX, 0.01f)
        assertEquals(500f, linkA.originY, 0.01f)
        assertEquals(290f, linkA.targetX, 0.01f)
        assertEquals(462f, linkA.targetY, 0.01f)

        assertEquals(2, linkB!!.trackId)
        assertEquals(430f, linkB.originX, 0.01f)
        assertEquals(510f, linkB.originY, 0.01f)
        assertEquals(430f, linkB.targetX, 0.01f)
        assertEquals(407f, linkB.targetY, 0.01f)
    }

    @Test
    fun pedestriansNeverReportSpeed_andUncalibratedVehiclesStayUnavailable() {
        val engine = DashcamKinematicsEngine()
        val pedestrian = TrackedObject(
            trackId = 1,
            label = "person",
            category = ObjectCategory.HUMAN,
            confidence = 0.85f,
            boundingBox = NormalizedBox(0.45f, 0.40f, 0.52f, 0.65f),
            firstSeenMs = 0L,
            lastSeenMs = 0L,
            consecutiveHits = 4
        )
        var lastPedTel = engine.analyze(listOf(pedestrian), roadCal, timestampMs = 0L).first.first()
        for (step in 1..6) {
            val shifted = pedestrian.copy(
                boundingBox = NormalizedBox(
                    0.45f + step * 0.03f,
                    0.40f,
                    0.52f + step * 0.03f,
                    0.65f
                ),
                lastSeenMs = step * 200L,
                consecutiveHits = 4 + step
            )
            lastPedTel = engine.analyze(listOf(shifted), roadCal, timestampMs = step * 200L).first.first()
        }
        assertFalse("Pedestrian speed must NEVER be enabled", lastPedTel.isSpeedAvailable)
        assertNull("Pedestrian speed must be null", lastPedTel.estimatedSpeedKmh)
        assertEquals(SpeedReliability.UNAVAILABLE, lastPedTel.speedReliability)
        assertNotNull("Pedestrian distance remains available for safety warnings", lastPedTel.estimatedDistanceMeters)

        // Uncalibrated vehicle must report unavailable (displayed as "-- km/h" on HUD)
        val car = pedestrian.copy(trackId = 2, label = "car", category = ObjectCategory.CAR)
        val uncalTel = engine.analyze(listOf(car), CameraCalibrationConfig(isCalibrated = false), timestampMs = 100L).first.first()
        assertFalse(uncalTel.isSpeedAvailable)
        assertNull(uncalTel.estimatedSpeedKmh)
    }

    @Test
    fun staleVehiclesClearPromptly_andHindiVoiceMatchesNaturalJarvisFormat() {
        val tracker = ObjectTracker(maxMissedFrames = 5, maxCoastFrames = 2, minHitsToCoast = 2, maxCoastAgeMs = 450L)
        val carDet = DetectedObject("car", ObjectCategory.CAR, 0.85f, NormalizedBox(0.42f, 0.46f, 0.54f, 0.56f), 0L)
        tracker.update(listOf(carDet), 0L)
        val established = tracker.update(listOf(carDet.copy(timestampMs = 150L)), 150L)
        assertEquals(1, established.size)

        // Missing frames within coast window remain briefly coasted; after TTL they vanish cleanly
        val coasted = tracker.update(emptyList(), 300L)
        assertTrue(coasted.isEmpty() || coasted.first().isCoasted)
        val expired = tracker.update(emptyList(), 1000L)
        assertTrue("Stale vehicle must be cleared immediately past coast TTL", expired.isEmpty())

        // Exact Hindi JARVIS phrasing matching requested example
        val queue = VoiceAlertQueue()
        val msg = queue.formatHindiAlert(established.first(), distanceMeters = 25f, speedKmh = null)
        assertEquals("सर, सामने एक कार है, लगभग 25 मीटर दूर है।", msg)

        // Repeated calls for same track ID do not spam
        val verifiedCar = established.first().copy(consecutiveHits = 4)
        assertNotNull(queue.buildNextRoadAlert(listOf(verifiedCar), emptyList(), PerClassCooldowns(), nowMs = 1000L))
        assertNull(queue.buildNextRoadAlert(listOf(verifiedCar), emptyList(), PerClassCooldowns(), nowMs = 4000L))
    }
}
