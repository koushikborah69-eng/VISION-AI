package com.visionai.smartcamera

import com.visionai.smartcamera.domain.logic.DashcamKinematicsEngine
import com.visionai.smartcamera.domain.logic.TrackingLineHelper
import com.visionai.smartcamera.domain.logic.VehicleSpeedCalloutKind
import com.visionai.smartcamera.domain.logic.ViewBox
import com.visionai.smartcamera.domain.model.CameraCalibrationConfig
import com.visionai.smartcamera.domain.model.NormalizedBox
import com.visionai.smartcamera.domain.model.ObjectCategory
import com.visionai.smartcamera.domain.model.SpeedReliability
import com.visionai.smartcamera.domain.model.TrackedObject
import com.visionai.smartcamera.domain.model.VehicleTelemetry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM verification suite for Mark 85 Ultra (v2.1):
 * - Crossing-free independent tracking lines for every visible object (Portrait & Landscape)
 * - Ground-contact anchor (vehicles/humans/animals) vs center anchor (other classes)
 * - Moving vehicle KM/H + EST display vs CALIBRATE vs SPEED UNAVAILABLE
 * - Zero speed shown for pedestrians, non-vehicles, and stationary vehicles
 * - End-to-end kinematics speed estimate integration (camera-motion compensated)
 */
class Mark85UltraTrackingAndSpeedTest {

    private fun makeTrack(
        id: Int,
        label: String,
        cat: ObjectCategory,
        box: NormalizedBox = NormalizedBox(0.3f, 0.4f, 0.5f, 0.6f),
        hits: Int = 5
    ) = TrackedObject(
        trackId = id,
        label = label,
        category = cat,
        confidence = 0.85f,
        boundingBox = box,
        firstSeenMs = 1000L,
        lastSeenMs = 2000L,
        consecutiveHits = hits
    )

    private fun makeTel(
        track: TrackedObject,
        reliability: SpeedReliability,
        speedKmh: Float?,
        isSpeedAvailable: Boolean,
        isStationary: Boolean = false
    ) = VehicleTelemetry(
        trackId = track.trackId,
        label = track.label,
        category = track.category,
        confidence = track.confidence,
        boundingBox = track.boundingBox,
        estimatedDistanceMeters = 18f,
        isDistanceEstimated = true,
        estimatedSpeedKmh = speedKmh,
        isSpeedAvailable = isSpeedAvailable,
        speedStatusNote = "test",
        speedReliability = reliability,
        isStationary = isStationary
    )

    @Test
    fun orderedTrackingLinesNeverCrossInPortraitOrLandscape() {
        val scenarios = listOf(
            Triple(1080f, 2400f, 1980f), // Portrait
            Triple(2400f, 1080f, 920f)   // Landscape
        )

        for ((w, h, baselineY) in scenarios) {
            // Deliberately unsorted X positions across 8 objects
            val items = listOf(
                makeTrack(8, "truck", ObjectCategory.TRUCK) to ViewBox(w * 0.78f, h * 0.35f, w * 0.94f, h * 0.62f, true),
                makeTrack(2, "car", ObjectCategory.CAR) to ViewBox(w * 0.12f, h * 0.42f, w * 0.28f, h * 0.60f, true),
                makeTrack(5, "person", ObjectCategory.HUMAN) to ViewBox(w * 0.46f, h * 0.48f, w * 0.54f, h * 0.70f, true),
                makeTrack(9, "stop sign", ObjectCategory.TRAFFIC_SIGN) to ViewBox(w * 0.88f, h * 0.22f, w * 0.96f, h * 0.34f, true),
                makeTrack(1, "motorcycle", ObjectCategory.BIKE) to ViewBox(w * 0.04f, h * 0.46f, w * 0.11f, h * 0.64f, true),
                makeTrack(4, "chair", ObjectCategory.FURNITURE) to ViewBox(w * 0.34f, h * 0.52f, w * 0.44f, h * 0.68f, true),
                makeTrack(6, "car", ObjectCategory.CAR) to ViewBox(w * 0.56f, h * 0.40f, w * 0.70f, h * 0.58f, true),
                makeTrack(7, "bus", ObjectCategory.BUS) to ViewBox(w * 0.26f, h * 0.36f, w * 0.36f, h * 0.58f, true)
            )

            val lines = TrackingLineHelper.computeOrderedTrackingLines(items, w, h, baselineY)
            assertEquals(8, lines.size)
            assertEquals(8, lines.map { it.trackId }.toSet().size)
            assertEquals(8, lines.map { it.originX }.toSet().size)

            // Strictly non-crossing: origins and targets are monotonically non-decreasing together
            for (i in 0 until lines.size - 1) {
                assertTrue("Origin order violated at $i", lines[i].originX < lines[i + 1].originX)
                assertTrue("Target order violated at $i", lines[i].targetX <= lines[i + 1].targetX)
                assertEquals(baselineY, lines[i].originY, 0.01f)
            }

            // Ground-contact anchor for vehicle (track 2) vs center anchor for non-ground (track 9 sign)
            val carLine = lines.first { it.trackId == 2 }
            val carBox = items.first { it.first.trackId == 2 }.second
            assertEquals(carBox.bottom, carLine.targetY, 0.01f)

            val signLine = lines.first { it.trackId == 9 }
            val signBox = items.first { it.first.trackId == 9 }.second
            assertEquals((signBox.top + signBox.bottom) * 0.5f, signLine.targetY, 0.01f)
        }
    }

    @Test
    fun zeroAndInvisibleObjectsProduceNoFakeLines() {
        assertTrue(TrackingLineHelper.computeOrderedTrackingLines(emptyList(), 1080f, 2400f, 2000f).isEmpty())
        val hidden = listOf(makeTrack(1, "car", ObjectCategory.CAR) to ViewBox(0f, 0f, 100f, 100f, isVisible = false))
        assertTrue(TrackingLineHelper.computeOrderedTrackingLines(hidden, 1080f, 2400f, 2000f).isEmpty())
    }

    @Test
    fun vehicleSpeedCalloutShowsEstOnlyForMovingCalibratedVehicles() {
        val car = makeTrack(12, "car", ObjectCategory.CAR)
        val bike = makeTrack(15, "motorcycle", ObjectCategory.BIKE)
        val ped = makeTrack(22, "person", ObjectCategory.HUMAN)
        val chair = makeTrack(31, "chair", ObjectCategory.FURNITURE)

        val movingCar = TrackingLineHelper.resolveVehicleSpeedCallout(
            car, makeTel(car, SpeedReliability.CALIBRATED_ESTIMATE, 42.4f, isSpeedAvailable = true, isStationary = false)
        )
        assertNotNull(movingCar)
        assertEquals(VehicleSpeedCalloutKind.ESTIMATED_MOVING, movingCar!!.kind)
        assertEquals("42", movingCar.primaryText)
        assertEquals("KM/H", movingCar.unitText)
        assertEquals("EST", movingCar.badgeText)

        val movingBike = TrackingLineHelper.resolveVehicleSpeedCallout(
            bike, makeTel(bike, SpeedReliability.CALIBRATED_ESTIMATE, 36.7f, isSpeedAvailable = true, isStationary = false)
        )
        assertNotNull(movingBike)
        assertEquals("37", movingBike!!.primaryText)
        assertEquals("EST", movingBike.badgeText)

        // Stationary car -> NO speed readout
        assertNull(
            TrackingLineHelper.resolveVehicleSpeedCallout(
                car, makeTel(car, SpeedReliability.CALIBRATED_ESTIMATE, 0f, isSpeedAvailable = true, isStationary = true)
            )
        )
        // Below stationary threshold -> NO speed readout
        assertNull(
            TrackingLineHelper.resolveVehicleSpeedCallout(
                car, makeTel(car, SpeedReliability.CALIBRATED_ESTIMATE, 1.2f, isSpeedAvailable = true, isStationary = false)
            )
        )
        // Pedestrian & furniture -> NEVER show speed
        assertNull(
            TrackingLineHelper.resolveVehicleSpeedCallout(
                ped, makeTel(ped, SpeedReliability.CALIBRATED_ESTIMATE, 12f, isSpeedAvailable = true)
            )
        )
        assertNull(TrackingLineHelper.resolveVehicleSpeedCallout(chair, null))

        // Uncalibrated -> CALIBRATE (never fake numbers)
        val uncal = TrackingLineHelper.resolveVehicleSpeedCallout(
            car, makeTel(car, SpeedReliability.UNCALIBRATED, null, isSpeedAvailable = false)
        )
        assertEquals(VehicleSpeedCalloutKind.CALIBRATE_REQUIRED, uncal!!.kind)
        assertEquals("CALIBRATE", uncal.primaryText)

        // Acquiring / unavailable -> SPEED UNAVAILABLE (never fake numbers)
        val acq = TrackingLineHelper.resolveVehicleSpeedCallout(
            bike, makeTel(bike, SpeedReliability.ACQUIRING, null, isSpeedAvailable = false)
        )
        assertEquals(VehicleSpeedCalloutKind.UNAVAILABLE, acq!!.kind)
        assertEquals("SPEED UNAVAILABLE", acq.primaryText)
    }

    @Test
    fun formatTrackBadgeMatchesCompactIdAndLabelSpec() {
        assertEquals("#12 CAR", TrackingLineHelper.formatTrackBadge(12, "car", ObjectCategory.CAR))
        assertEquals("#15 BIKE", TrackingLineHelper.formatTrackBadge(15, "motorcycle", ObjectCategory.BIKE))
        assertEquals("#16 BIKE", TrackingLineHelper.formatTrackBadge(16, "bicycle", ObjectCategory.BIKE))
        assertEquals("#22 PERSON", TrackingLineHelper.formatTrackBadge(22, "person", ObjectCategory.HUMAN))
        assertEquals("#30 TRUCK", TrackingLineHelper.formatTrackBadge(30, "truck", ObjectCategory.TRUCK))
        assertEquals("#41 BUS", TrackingLineHelper.formatTrackBadge(41, "bus", ObjectCategory.BUS))
        assertEquals("#55 DOG", TrackingLineHelper.formatTrackBadge(55, "dog", ObjectCategory.ANIMAL))
    }

    @Test
    fun kinematicsProducesMovingEstCalloutForApproachingCalibratedCar() {
        val engine = DashcamKinematicsEngine()
        val cal = CameraCalibrationConfig(
            isCalibrated = true,
            focalLengthPx = 640f,
            cameraHeightMeters = 1.3f,
            egoSpeedMetersPerSec = 0f,
            frameWidthPx = 640,
            frameHeightPx = 480,
            horizonYRatio = 0.45f
        )

        // Simulate car approaching across 4 frames spanning 600ms (width grows from 0.08 to 0.14)
        var lastCallout = null as com.visionai.smartcamera.domain.logic.VehicleSpeedCallout?
        val widths = listOf(0.08f, 0.10f, 0.12f, 0.14f)
        widths.forEachIndexed { i, w ->
            val t = makeTrack(
                id = 7,
                label = "car",
                cat = ObjectCategory.CAR,
                box = NormalizedBox(0.5f - w * 0.5f, 0.45f, 0.5f + w * 0.5f, 0.62f),
                hits = i + 1
            )
            val (tels, _) = engine.analyze(listOf(t), cal, timestampMs = 1000L + i * 200L)
            lastCallout = TrackingLineHelper.resolveVehicleSpeedCallout(t, tels.firstOrNull())
        }

        assertNotNull(lastCallout)
        assertEquals(VehicleSpeedCalloutKind.ESTIMATED_MOVING, lastCallout!!.kind)
        assertEquals("KM/H", lastCallout!!.unitText)
        assertEquals("EST", lastCallout!!.badgeText)
        assertTrue(lastCallout!!.primaryText.toInt() > 10)
    }
}
