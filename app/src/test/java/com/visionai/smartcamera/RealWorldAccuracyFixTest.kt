package com.visionai.smartcamera

import com.visionai.smartcamera.domain.logic.AnnouncementDeduplicator
import com.visionai.smartcamera.domain.logic.CocoLabels
import com.visionai.smartcamera.domain.logic.DetectionPostProcessor
import com.visionai.smartcamera.domain.logic.DetectionVerifier
import com.visionai.smartcamera.domain.logic.ObjectTracker
import com.visionai.smartcamera.domain.logic.PerClassCooldowns
import com.visionai.smartcamera.domain.logic.VoiceAlertQueue
import com.visionai.smartcamera.domain.logic.VoiceCommandParser
import com.visionai.smartcamera.domain.model.DetectedObject
import com.visionai.smartcamera.domain.model.DetectionLabelHelper
import com.visionai.smartcamera.domain.model.NormalizedBox
import com.visionai.smartcamera.domain.model.ObjectCategory
import com.visionai.smartcamera.domain.model.TrackedObject
import com.visionai.smartcamera.domain.model.VehicleTelemetry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RealWorldAccuracyFixTest {

    @Test
    fun emptyScene_producesZeroAcceptedDetectionsAndNoVoiceAlert() {
        val verification = DetectionVerifier.verifyFrameDetections(
            rawDetections = emptyList(),
            baseThreshold = 0.65f,
            isLowLight = false
        )
        assertTrue(verification.acceptedDetections.isEmpty())
        assertTrue(verification.diagnostics.isEmpty())

        val queue = VoiceAlertQueue()
        assertNull(queue.buildNextRoadAlert(emptyList(), emptyList(), PerClassCooldowns(), nowMs = 1000L))
        val msg = VoiceCommandParser.buildHindiSceneAnnouncement(emptyList(), isModelActive = true)
        assertTrue(msg.contains("कोई स्पष्ट वस्तु दिखाई नहीं दे रही"))
    }

    @Test
    fun hangingClothes_tshirtAndJeansPhantoms_areRejectedWithDiagnostics() {
        // Hanging square-ish T-shirt/jacket suspended mid-wall falsely scored as person@0.71
        val hangingTshirt = DetectedObject(
            label = "person",
            category = ObjectCategory.HUMAN,
            confidence = 0.71f,
            boundingBox = NormalizedBox(0.30f, 0.22f, 0.56f, 0.50f), // aspect ~1.07, bottom < 0.72, area ~0.07
            timestampMs = 1000L
        )
        // Folded jeans flat horizontal blob falsely scored as person@0.69
        val foldedJeans = DetectedObject(
            label = "person",
            category = ObjectCategory.HUMAN,
            confidence = 0.69f,
            boundingBox = NormalizedBox(0.20f, 0.65f, 0.70f, 0.85f), // wide flat aspect 0.40
            timestampMs = 1000L
        )
        // Low-confidence cloth patch falsely scored as person@0.54
        val weakCloth = DetectedObject(
            label = "person",
            category = ObjectCategory.HUMAN,
            confidence = 0.54f,
            boundingBox = NormalizedBox(0.62f, 0.25f, 0.80f, 0.75f),
            timestampMs = 1000L
        )

        val result = DetectionVerifier.verifyFrameDetections(
            rawDetections = listOf(hangingTshirt, foldedJeans, weakCloth),
            baseThreshold = 0.65f
        )

        assertTrue("Clothing false positives must be rejected", result.acceptedDetections.isEmpty())
        assertEquals(3, result.diagnostics.size)
        assertTrue(result.diagnostics.any { it.rejectionReason == "person_suspected_hanging_clothing" })
        assertTrue(result.diagnostics.any { it.rejectionReason == "person_flat_non_human_shape" })
        assertTrue(result.diagnostics.any { it.rejectionReason?.startsWith("below_category_threshold") == true })
        assertTrue(result.diagnostics.all { !it.isVerified && it.frameTimestampMs == 1000L })
    }

    @Test
    fun realPerson_fullBodyAndPartialBody_areAcceptedRegardlessOfClothing() {
        // Full-body standing person wearing unusual clothes (high upright aspect)
        val fullBody = DetectedObject(
            label = "person",
            category = ObjectCategory.HUMAN,
            confidence = 0.74f,
            boundingBox = NormalizedBox(0.35f, 0.16f, 0.55f, 0.86f), // aspect ~3.5
            timestampMs = 2000L
        )
        // Partial-body person seated near bottom edge with strong confidence
        val partialBody = DetectedObject(
            label = "person",
            category = ObjectCategory.HUMAN,
            confidence = 0.84f,
            boundingBox = NormalizedBox(0.08f, 0.42f, 0.40f, 0.96f), // bottom >= 0.72, high conf
            timestampMs = 2000L
        )

        val result = DetectionVerifier.verifyFrameDetections(
            rawDetections = listOf(fullBody, partialBody),
            baseThreshold = 0.65f
        )

        assertEquals(2, result.acceptedDetections.size)
        assertTrue(result.diagnostics.all { it.isVerified && it.finalClassification == "PERSON" && it.rejectionReason == null })
    }

    @Test
    fun dogAndCat_areAcceptedWithSpecificHindiNouns_andGoatIsNotClaimedSupported() {
        val dog = DetectedObject(
            label = "dog",
            category = ObjectCategory.ANIMAL,
            confidence = 0.76f,
            boundingBox = NormalizedBox(0.20f, 0.52f, 0.46f, 0.82f),
            timestampMs = 3000L
        )
        val cat = DetectedObject(
            label = "cat",
            category = ObjectCategory.ANIMAL,
            confidence = 0.72f,
            boundingBox = NormalizedBox(0.60f, 0.58f, 0.78f, 0.80f),
            timestampMs = 3000L
        )
        // Random bag/object falsely guessed as dog@0.52 -> must be rejected
        val fakeDog = DetectedObject(
            label = "dog",
            category = ObjectCategory.ANIMAL,
            confidence = 0.52f,
            boundingBox = NormalizedBox(0.02f, 0.45f, 0.16f, 0.60f),
            timestampMs = 3000L
        )

        val result = DetectionVerifier.verifyFrameDetections(
            rawDetections = listOf(dog, cat, fakeDog),
            baseThreshold = 0.65f
        )
        assertEquals(setOf("dog", "cat"), result.acceptedDetections.map { it.label }.toSet())

        // Specific Hindi nouns (never generic "जानवर")
        assertEquals("कुत्ता", DetectionVerifier.hindiNounForLabel(ObjectCategory.ANIMAL, "dog"))
        assertEquals("बिल्ली", DetectionVerifier.hindiNounForLabel(ObjectCategory.ANIMAL, "cat"))
        assertEquals("गाय", DetectionVerifier.hindiNounForLabel(ObjectCategory.ANIMAL, "cow"))
        assertEquals("घोड़ा", DetectionVerifier.hindiNounForLabel(ObjectCategory.ANIMAL, "horse"))
        assertEquals("भेड़", DetectionVerifier.hindiNounForLabel(ObjectCategory.ANIMAL, "sheep"))

        val dogTrack = TrackedObject(10, "dog", ObjectCategory.ANIMAL, 0.76f, dog.boundingBox, 2600L, 3000L, 3)
        val dogSentence = VoiceCommandParser.buildHindiSceneAnnouncement(listOf(dogTrack), isModelActive = true)
        assertEquals("सामने एक कुत्ता दिखाई दे रहा है।", dogSentence)

        // Honesty check: goat is NOT in COCO 80 labelmap and must NOT be claimed as supported
        assertFalse(CocoLabels.COCO_80_LABELS.contains("goat"))
        assertFalse(DetectionVerifier.SUPPORTED_COCO_ANIMALS.contains("goat"))
    }

    @Test
    fun truckAndFurniture_suppressIndoorPhantomTruckAndCrossClassDuplicates() {
        // Real couch with higher confidence suppresses lower-confidence overlapping phantom truck
        val realCouch = DetectedObject(
            label = "couch",
            category = ObjectCategory.FURNITURE,
            confidence = 0.80f,
            boundingBox = NormalizedBox(0.15f, 0.45f, 0.85f, 0.88f),
            timestampMs = 4000L
        )
        val phantomTruckOnCouch = DetectedObject(
            label = "truck",
            category = ObjectCategory.TRUCK,
            confidence = 0.69f,
            boundingBox = NormalizedBox(0.18f, 0.46f, 0.82f, 0.86f),
            timestampMs = 4000L
        )

        val indoorResult = DetectionVerifier.verifyFrameDetections(
            rawDetections = listOf(realCouch, phantomTruckOnCouch),
            baseThreshold = 0.65f
        )
        assertEquals(listOf("couch"), indoorResult.acceptedDetections.map { it.label })
        assertTrue(indoorResult.diagnostics.any {
            it.rawPrediction == "truck" && it.rejectionReason?.startsWith("conflict_suppressed_by_couch") == true
        })

        // Chair vs duplicate overlapping sofa/couch -> keeps only stronger chair
        val chair = DetectedObject(
            label = "chair",
            category = ObjectCategory.FURNITURE,
            confidence = 0.77f,
            boundingBox = NormalizedBox(0.10f, 0.50f, 0.35f, 0.85f),
            timestampMs = 4000L
        )
        val dupCouch = DetectedObject(
            label = "couch",
            category = ObjectCategory.FURNITURE,
            confidence = 0.66f,
            boundingBox = NormalizedBox(0.11f, 0.51f, 0.36f, 0.84f),
            timestampMs = 4000L
        )
        val nmsOut = DetectionPostProcessor.nonMaxSuppression(listOf(chair, dupCouch))
        assertEquals(listOf("chair"), nmsOut.map { it.label })

        // Genuine outdoor truck with clean score passes
        val realTruck = DetectedObject(
            label = "truck",
            category = ObjectCategory.TRUCK,
            confidence = 0.79f,
            boundingBox = NormalizedBox(0.28f, 0.32f, 0.72f, 0.70f),
            timestampMs = 4100L
        )
        val outdoorResult = DetectionVerifier.verifyFrameDetections(listOf(realTruck), baseThreshold = 0.65f)
        assertEquals(listOf("truck"), outdoorResult.acceptedDetections.map { it.label })
    }

    @Test
    fun movingObjectTracking_announcesOnceAfterMultiFrameVerifyAndResetsOnDisappearance() {
        val tracker = ObjectTracker(iouMatchThreshold = 0.25f, maxMissedFrames = 2, maxCoastFrames = 1, minHitsToCoast = 2)
        val queue = VoiceAlertQueue()
        val dedup = AnnouncementDeduplicator()
        val cooldowns = PerClassCooldowns()

        // Frame 1 & Frame 2: real person moving slightly -> NOT yet 3 frames verified -> NO voice alert
        val f1 = tracker.update(
            listOf(DetectedObject("person", ObjectCategory.HUMAN, 0.75f, NormalizedBox(0.40f, 0.20f, 0.58f, 0.82f), 0L)),
            0L
        )
        assertNull(queue.buildNextRoadAlert(f1, emptyList(), cooldowns, nowMs = 0L))
        assertTrue(dedup.filterForAnnouncement(f1, nowMs = 0L, cooldownMs = 5000L).isEmpty())

        val f2 = tracker.update(
            listOf(DetectedObject("person", ObjectCategory.HUMAN, 0.76f, NormalizedBox(0.41f, 0.20f, 0.59f, 0.82f), 200L)),
            200L
        )
        assertNull(queue.buildNextRoadAlert(f2, emptyList(), cooldowns, nowMs = 200L))

        // Frame 3: 3rd consecutive hit -> VERIFIED -> announced once
        val f3 = tracker.update(
            listOf(DetectedObject("person", ObjectCategory.HUMAN, 0.77f, NormalizedBox(0.42f, 0.20f, 0.60f, 0.82f), 400L)),
            400L
        )
        val firstAlert = queue.buildNextRoadAlert(f3, emptyList(), cooldowns, nowMs = 400L)
        assertNotNull(firstAlert)
        assertEquals("सावधान सर! सामने व्यक्ति बहुत नज़दीक है।", firstAlert!!.hindiText)

        // Frame 4 (10s later, same track still visible): must NOT repeat
        val f4 = tracker.update(
            listOf(DetectedObject("person", ObjectCategory.HUMAN, 0.78f, NormalizedBox(0.43f, 0.20f, 0.61f, 0.82f), 10_400L)),
            10_400L
        )
        assertEquals(f3.single().trackId, f4.single().trackId)
        assertNull(queue.buildNextRoadAlert(f4, emptyList(), cooldowns, nowMs = 10_400L))

        // Verify diagnostics carry trackingId properly
        val verification = DetectionVerifier.verifyFrameDetections(
            listOf(DetectedObject("person", ObjectCategory.HUMAN, 0.78f, NormalizedBox(0.43f, 0.20f, 0.61f, 0.82f), 10_400L)),
            baseThreshold = 0.65f
        )
        val linked = DetectionVerifier.attachTrackingIds(verification.diagnostics, f4)
        assertEquals(f4.single().trackId, linked.single().trackingId)
        assertTrue(linked.single().isVerified)

        // Disappearance clears announced track state so a genuinely returning object can be announced
        queue.syncVisibleTracks(emptySet())
        val f5 = listOf(f4.single().copy(lastSeenMs = 20_000L))
        assertNotNull(queue.buildNextRoadAlert(f5, emptyList(), cooldowns, nowMs = 20_000L))
    }

    @Test
    fun lowLightScene_raisesThresholdsAndLabelsBorderlineHonestly() {
        val borderlineCar = DetectedObject(
            label = "car",
            category = ObjectCategory.CAR,
            confidence = 0.63f,
            boundingBox = NormalizedBox(0.30f, 0.45f, 0.55f, 0.65f),
            timestampMs = 5000L
        )

        // Normal light: car threshold is ~0.60 -> accepted
        val bright = DetectionVerifier.verifyFrameDetections(
            listOf(borderlineCar),
            baseThreshold = 0.65f,
            isLowLight = false
        )
        assertEquals(1, bright.acceptedDetections.size)

        // Low light: +0.08 boost raises car threshold to ~0.68 -> rejected as borderline POSSIBLE OBJECT
        val dim = DetectionVerifier.verifyFrameDetections(
            listOf(borderlineCar),
            baseThreshold = 0.65f,
            isLowLight = true
        )
        assertTrue(dim.acceptedDetections.isEmpty())
        assertEquals(DetectionLabelHelper.POSSIBLE_LABEL, dim.diagnostics.single().finalClassification)

        // Label helper honesty checks
        assertEquals(
            DetectionLabelHelper.POSSIBLE_LABEL,
            DetectionLabelHelper.displayName("truck", ObjectCategory.TRUCK, 0.56f, minCertainty = 0.65f)
        )
        assertEquals(
            DetectionLabelHelper.UNKNOWN_LABEL,
            DetectionLabelHelper.displayName("truck", ObjectCategory.TRUCK, 0.40f, minCertainty = 0.65f)
        )
        assertEquals(
            DetectionLabelHelper.UNKNOWN_LABEL,
            DetectionLabelHelper.displayName("???", ObjectCategory.OTHER, 0.90f, minCertainty = 0.65f)
        )
    }
}
