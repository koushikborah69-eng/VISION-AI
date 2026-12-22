package com.visionai.smartcamera

import com.visionai.smartcamera.domain.logic.AlertPriority
import com.visionai.smartcamera.domain.logic.DashcamKinematicsEngine
import com.visionai.smartcamera.domain.logic.ObjectTracker
import com.visionai.smartcamera.domain.logic.PerClassCooldowns
import com.visionai.smartcamera.domain.logic.SpeedLimitSignDetector
import com.visionai.smartcamera.domain.logic.SpeedLimitState
import com.visionai.smartcamera.domain.logic.TrackingLineColorKey
import com.visionai.smartcamera.domain.logic.TrackingLineHelper
import com.visionai.smartcamera.domain.logic.ViewBox
import com.visionai.smartcamera.domain.logic.VoiceAlertQueue
import com.visionai.smartcamera.domain.model.CameraCalibrationConfig
import com.visionai.smartcamera.domain.model.DetectedObject
import com.visionai.smartcamera.domain.model.HazardSeverity
import com.visionai.smartcamera.domain.model.NormalizedBox
import com.visionai.smartcamera.domain.model.ObjectCategory
import com.visionai.smartcamera.domain.model.OcrTextBlock
import com.visionai.smartcamera.domain.model.SpeedReliability
import com.visionai.smartcamera.domain.model.TrackedObject
import com.visionai.smartcamera.domain.model.VehicleTelemetry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartTrackingAndSpeedLimitTest {

    @Test
    fun trackingLineColors_matchExactRequiredMapping() {
        assertEquals(TrackingLineColorKey.GREEN_CAR, TrackingLineHelper.resolveColorKey(ObjectCategory.CAR, "car"))
        assertEquals(TrackingLineColorKey.BLUE_BIKE, TrackingLineHelper.resolveColorKey(ObjectCategory.BIKE, "motorcycle"))
        assertEquals(TrackingLineColorKey.BLUE_BIKE, TrackingLineHelper.resolveColorKey(ObjectCategory.BIKE, "bicycle"))
        assertEquals(TrackingLineColorKey.PINK_PERSON, TrackingLineHelper.resolveColorKey(ObjectCategory.HUMAN, "person"))
        assertEquals(TrackingLineColorKey.YELLOW_AUTO, TrackingLineHelper.resolveColorKey(ObjectCategory.CAR, "auto rickshaw"))
        assertEquals(TrackingLineColorKey.YELLOW_AUTO, TrackingLineHelper.resolveColorKey(ObjectCategory.OTHER, "Auto"))
        assertEquals(TrackingLineColorKey.YELLOW_AUTO, TrackingLineHelper.resolveColorKey(ObjectCategory.OTHER, "tuk-tuk"))
        assertEquals(TrackingLineColorKey.ORANGE_TRUCK, TrackingLineHelper.resolveColorKey(ObjectCategory.TRUCK, "truck"))
        assertEquals(TrackingLineColorKey.CYAN_DEFAULT, TrackingLineHelper.resolveColorKey(ObjectCategory.BUS, "bus"))
    }

    @Test
    fun trackingLineEndpoints_workInPortraitAndLandscapeAndHideWhenInvisible() {
        val box = ViewBox(left = 200f, top = 400f, right = 400f, bottom = 700f, isVisible = true)

        val portrait = TrackingLineHelper.computeEndpoints(
            trackId = 1,
            category = ObjectCategory.CAR,
            rawLabel = "car",
            mappedBox = box,
            viewWidth = 1080f,
            viewHeight = 2400f,
            bottomOriginInsetPx = 220f
        )
        assertNotNull(portrait)
        assertEquals(540f, portrait!!.originX, 0.01f)
        assertEquals(2180f, portrait.originY, 0.01f)
        assertEquals(300f, portrait.targetX, 0.01f)
        assertEquals(700f, portrait.targetY, 0.01f) // ground-contact bottom anchor
        assertEquals(TrackingLineColorKey.GREEN_CAR, portrait.colorKey)

        val landscape = TrackingLineHelper.computeEndpoints(
            trackId = 2,
            category = ObjectCategory.TRAFFIC_SIGN,
            rawLabel = "stop sign",
            mappedBox = box,
            viewWidth = 2400f,
            viewHeight = 1080f,
            bottomOriginInsetPx = 120f
        )
        assertNotNull(landscape)
        assertEquals(1200f, landscape!!.originX, 0.01f)
        assertEquals(960f, landscape.originY, 0.01f)
        assertEquals(300f, landscape.targetX, 0.01f)
        assertEquals(550f, landscape.targetY, 0.01f) // non-ground center anchor

        val invisible = TrackingLineHelper.computeEndpoints(
            trackId = 3,
            category = ObjectCategory.HUMAN,
            rawLabel = "person",
            mappedBox = box.copy(isVisible = false),
            viewWidth = 1080f,
            viewHeight = 2400f
        )
        assertNull(invisible)
    }

    @Test
    fun movingObjects_keepStableTrackIdsAndRemoveLineWhenGone() {
        val tracker = ObjectTracker(maxCoastFrames = 0)
        val frame1 = listOf(
            DetectedObject("car", ObjectCategory.CAR, 0.85f, NormalizedBox(0.20f, 0.45f, 0.40f, 0.65f), 1000L),
            DetectedObject("person", ObjectCategory.HUMAN, 0.82f, NormalizedBox(0.70f, 0.50f, 0.78f, 0.72f), 1000L)
        )
        val tracks1 = tracker.update(frame1, timestampMs = 1000L)
        assertEquals(2, tracks1.size)
        val carId = tracks1.first { it.category == ObjectCategory.CAR }.trackId
        val personId = tracks1.first { it.category == ObjectCategory.HUMAN }.trackId

        // Both move slightly in frame 2; IDs must remain identical and line targets follow
        val frame2 = listOf(
            DetectedObject("car", ObjectCategory.CAR, 0.86f, NormalizedBox(0.22f, 0.46f, 0.42f, 0.66f), 1200L),
            DetectedObject("person", ObjectCategory.HUMAN, 0.84f, NormalizedBox(0.69f, 0.50f, 0.77f, 0.72f), 1200L)
        )
        val tracks2 = tracker.update(frame2, timestampMs = 1200L)
        assertEquals(2, tracks2.size)
        val car2 = tracks2.first { it.trackId == carId }
        val person2 = tracks2.first { it.trackId == personId }
        assertTrue(car2.boundingBox.centerX > tracks1.first { it.trackId == carId }.boundingBox.centerX)
        assertTrue(person2.boundingBox.centerX < tracks1.first { it.trackId == personId }.boundingBox.centerX)

        // When person leaves frame, only the car line remains
        val frame3 = listOf(
            DetectedObject("car", ObjectCategory.CAR, 0.86f, NormalizedBox(0.24f, 0.47f, 0.44f, 0.67f), 1400L)
        )
        val tracks3 = tracker.update(frame3, timestampMs = 1400L)
        assertEquals(1, tracks3.size)
        assertEquals(carId, tracks3.first().trackId)
    }

    @Test
    fun dashcamKinematics_handlesUncalibratedStationaryAndOverspeedHazard() {
        val engine = DashcamKinematicsEngine()
        val car = TrackedObject(
            trackId = 7,
            label = "car",
            category = ObjectCategory.CAR,
            confidence = 0.90f,
            boundingBox = NormalizedBox(0.40f, 0.52f, 0.56f, 0.66f),
            firstSeenMs = 0L,
            lastSeenMs = 0L,
            consecutiveHits = 4
        )

        // 1. Uncalibrated must clearly report UNCALIBRATED and NEVER emit overspeed hazard
        val uncal = CameraCalibrationConfig(isCalibrated = false)
        val (uncalTel, uncalHaz) = engine.analyze(listOf(car), uncal, timestampMs = 100L, activeSpeedLimitKmh = 30)
        assertEquals(1, uncalTel.size)
        assertEquals(SpeedReliability.UNCALIBRATED, uncalTel.first().speedReliability)
        assertFalse(uncalTel.first().isSpeedAvailable)
        assertTrue(uncalHaz.none { it.id.startsWith("overspeed_") })

        // 2. Stationary calibrated object confirms 0 km/h and no overspeed
        val cal = CameraCalibrationConfig(
            isCalibrated = true,
            focalLengthPx = 900f,
            cameraHeightMeters = 1.3f,
            frameWidthPx = 1080,
            frameHeightPx = 1920,
            horizonYRatio = 0.48f,
            referenceFrameWidthPx = 1080
        )
        var lastTel: VehicleTelemetry? = null
        for (step in 1..6) {
            val (tels, haz) = engine.analyze(listOf(car), cal, timestampMs = step * 250L, activeSpeedLimitKmh = 40)
            lastTel = tels.first()
            assertTrue(haz.none { it.id.startsWith("overspeed_") })
        }
        assertNotNull(lastTel)
        assertTrue(lastTel!!.isSpeedAvailable)
        assertEquals(0f, lastTel.estimatedSpeedKmh ?: -1f, 0.5f)
        assertTrue(lastTel.isStationary)

        // 3. Moving car crossing steadily across the road at ~15 m (~38 km/h) triggers CRITICAL overspeed hazard
        val movingEngine = DashcamKinematicsEngine()
        var overspeedFound = false
        for (step in 0..10) {
            val shiftX = step * 0.07f
            val movingCar = TrackedObject(
                trackId = 11,
                label = "car",
                category = ObjectCategory.CAR,
                confidence = 0.90f,
                boundingBox = NormalizedBox(
                    left = (0.10f + shiftX).coerceAtMost(0.85f),
                    top = 0.46f,
                    right = (0.20f + shiftX).coerceAtMost(0.95f),
                    bottom = 0.56f
                ),
                firstSeenMs = 0L,
                lastSeenMs = step * 120L,
                consecutiveHits = step + 1
            )
            val (_, haz) = movingEngine.analyze(
                tracks = listOf(movingCar),
                calibration = cal,
                timestampMs = step * 120L,
                activeSpeedLimitKmh = 20
            )
            if (haz.any { it.id == "overspeed_11" && it.severity == HazardSeverity.CRITICAL }) {
                overspeedFound = true
            }
        }
        assertTrue("Expected CRITICAL overspeed hazard when vehicle exceeds 20 km/h limit", overspeedFound)
    }

    @Test
    fun speedLimitSignDetector_validatesLimitsRejectsNoiseAndExpires() {
        val supported = listOf(20, 30, 40, 50, 60, 80, 100, 120)
        for (limit in supported) {
            val res = SpeedLimitSignDetector.detectFromOcrBlocks(
                blocks = listOf(OcrTextBlock("SPEED LIMIT $limit", "en")),
                timestampMs = 1000L
            )
            assertNotNull("Limit $limit should be recognized", res)
            assertEquals(limit, res!!.limitKmh)
            assertEquals("$limit KM/H", res.displayBadgeText())
        }

        // Devanagari numerals support
        val devanagari = SpeedLimitSignDetector.detectFromOcrBlocks(
            blocks = listOf(OcrTextBlock("गति सीमा ४०", "hi")),
            timestampMs = 2000L
        )
        assertEquals(40, devanagari?.limitKmh)

        val devanagariRedRing = SpeedLimitSignDetector.detectFromOcrBlocks(
            blocks = listOf(OcrTextBlock("६०", "hi", NormalizedBox(0.7f, 0.2f, 0.8f, 0.3f))),
            timestampMs = 2500L,
            hasRedSignBorderByIndex = mapOf(0 to true)
        )
        assertEquals(60, devanagariRedRing?.limitKmh)

        // Reject stray digits, prices, times, distances
        val noise = SpeedLimitSignDetector.detectFromOcrBlocks(
            blocks = listOf(
                OcrTextBlock("40", "en", NormalizedBox(0.2f, 0.2f, 0.3f, 0.3f)), // no CV ring, no keyword, no sign box
                OcrTextBlock("₹50", "en"),
                OcrTextBlock("12:30", "en"),
                OcrTextBlock("50m", "en")
            ),
            timestampMs = 3000L
        )
        assertNull(noise)

        // Overlapping detected traffic sign accepts standalone digits
        val signBox = NormalizedBox(0.70f, 0.15f, 0.86f, 0.35f)
        val signOverlap = SpeedLimitSignDetector.detectFromOcrBlocks(
            blocks = listOf(OcrTextBlock("50", "en", NormalizedBox(0.72f, 0.18f, 0.84f, 0.32f))),
            timestampMs = 4000L,
            trafficSignBoxes = listOf(signBox)
        )
        assertEquals(50, signOverlap?.limitKmh)

        // TTL expiration returns cleanly to SPEED LIMIT UNKNOWN
        val unknown = SpeedLimitState()
        assertEquals("SPEED LIMIT UNKNOWN", unknown.displayBadgeText())
        val active = SpeedLimitSignDetector.mergeWithPrevious(unknown, signOverlap, nowMs = 4000L)
        assertEquals(50, active.limitKmh)
        val stillValid = SpeedLimitSignDetector.mergeWithPrevious(active, null, nowMs = 25_000L)
        assertEquals(50, stillValid.limitKmh)
        val expired = SpeedLimitSignDetector.mergeWithPrevious(active, null, nowMs = 40_000L)
        assertNull(expired.limitKmh)
        assertEquals("SPEED LIMIT UNKNOWN", expired.displayBadgeText())
    }

    @Test
    fun voiceAlertQueue_formatsDeepJarvisHindiAndPrioritizesHazards() {
        val queue = VoiceAlertQueue()
        val cooldowns = PerClassCooldowns()

        val car = TrackedObject(
            trackId = 1,
            label = "car",
            category = ObjectCategory.CAR,
            confidence = 0.88f,
            boundingBox = NormalizedBox(0.42f, 0.45f, 0.58f, 0.62f),
            firstSeenMs = 0L,
            lastSeenMs = 1000L,
            consecutiveHits = 4
        )
        val exactText = queue.formatHindiAlert(
            track = car,
            distanceMeters = 52f,
            speedKmh = 35f,
            speedLimitKmh = 40
        )
        assertEquals(
            "सर, सामने एक कार है, लगभग 52 मीटर दूर है। अनुमानित गति 35 किलोमीटर प्रति घंटा। सड़क की गति सीमा 40 किलोमीटर प्रति घंटा है।",
            exactText
        )

        // Unknown distance/speed/limit are omitted — never fabricated
        val minimalText = queue.formatHindiAlert(
            track = car,
            distanceMeters = null,
            speedKmh = null,
            speedLimitKmh = null
        )
        assertEquals("सर, सामने एक कार है।", minimalText)
        assertFalse(minimalText.contains("किलोमीटर"))
        assertFalse(minimalText.contains("मीटर"))

        // Low-confidence detection (< 0.65f) must be suppressed
        val lowConfCar = car.copy(trackId = 2, confidence = 0.42f)
        assertNull(queue.buildNextRoadAlert(listOf(lowConfCar), emptyList(), cooldowns, nowMs = 1000L))

        // Overspeed triggers URGENT_ROAD priority
        val overspeedTel = VehicleTelemetry(
            trackId = 1,
            label = "car",
            category = ObjectCategory.CAR,
            confidence = 0.88f,
            boundingBox = car.boundingBox,
            estimatedDistanceMeters = 35f,
            isDistanceEstimated = true,
            estimatedSpeedKmh = 58f,
            isSpeedAvailable = true,
            speedStatusNote = "Estimated"
        )
        val overspeedAlert = queue.buildNextRoadAlert(
            tracks = listOf(car),
            telemetries = listOf(overspeedTel),
            cooldowns = cooldowns,
            nowMs = 2000L,
            activeSpeedLimitKmh = 40
        )
        assertNotNull(overspeedAlert)
        assertEquals(AlertPriority.URGENT_ROAD, overspeedAlert!!.priority)
        assertTrue(overspeedAlert.hindiText.contains("58"))
        assertTrue(overspeedAlert.hindiText.contains("40"))

        // Same track ID must NOT spam immediately afterward
        assertNull(
            queue.buildNextRoadAlert(
                tracks = listOf(car),
                telemetries = listOf(overspeedTel),
                cooldowns = cooldowns,
                nowMs = 5000L,
                activeSpeedLimitKmh = 40
            )
        )
    }
}
