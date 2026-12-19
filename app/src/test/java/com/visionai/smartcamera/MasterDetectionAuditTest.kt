package com.visionai.smartcamera

import com.visionai.smartcamera.domain.logic.CocoLabels
import com.visionai.smartcamera.domain.logic.DashcamKinematicsEngine
import com.visionai.smartcamera.domain.logic.DetectionPostProcessor
import com.visionai.smartcamera.domain.logic.MemoryEventRecorder
import com.visionai.smartcamera.domain.logic.ObjectTracker
import com.visionai.smartcamera.domain.model.CameraCalibrationConfig
import com.visionai.smartcamera.domain.model.DetectedObject
import com.visionai.smartcamera.domain.model.NormalizedBox
import com.visionai.smartcamera.domain.model.ObjectCategory
import com.visionai.smartcamera.domain.model.SpeedReliability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MasterDetectionAuditTest {

    @Test
    fun all80CocoClasses_areMappedToSpecificCategories() {
        assertEquals(80, CocoLabels.COCO_80_LABELS.size)
        val unmapped = CocoLabels.COCO_80_LABELS.filter { ObjectCategory.fromLabel(it) == ObjectCategory.OTHER }
        assertTrue("Expected zero unmapped COCO classes, found: $unmapped", unmapped.isEmpty())

        // Verify key previously-unmapped classes
        assertEquals(ObjectCategory.TRANSPORT, ObjectCategory.fromLabel("airplane"))
        assertEquals(ObjectCategory.TRANSPORT, ObjectCategory.fromLabel("boat"))
        assertEquals(ObjectCategory.TRANSPORT, ObjectCategory.fromLabel("train"))
        assertEquals(ObjectCategory.TRAFFIC_SIGN, ObjectCategory.fromLabel("fire hydrant"))
        assertEquals(ObjectCategory.ACCESSORY, ObjectCategory.fromLabel("tie"))
        assertEquals(ObjectCategory.SPORTS, ObjectCategory.fromLabel("sports ball"))
        assertEquals(ObjectCategory.SPORTS, ObjectCategory.fromLabel("skateboard"))
        assertEquals(ObjectCategory.HOUSEHOLD, ObjectCategory.fromLabel("toilet"))
        assertEquals(ObjectCategory.HOUSEHOLD, ObjectCategory.fromLabel("sink"))
        // Road vehicles retain isVehicle == true for calibrated speed/distance
        assertTrue(ObjectCategory.fromLabel("car").isVehicle)
        assertTrue(ObjectCategory.fromLabel("motorcycle").isVehicle)
        assertTrue(ObjectCategory.fromLabel("bicycle").isVehicle)
        assertTrue(ObjectCategory.fromLabel("bus").isVehicle)
        assertTrue(ObjectCategory.fromLabel("truck").isVehicle)
        // Non-road transport is NOT mislabeled as road vehicle speed target
        assertFalse(ObjectCategory.fromLabel("airplane").isVehicle)
        assertFalse(ObjectCategory.fromLabel("boat").isVehicle)
    }

    @Test
    fun earlyVehicleThreshold_detectsDistantVehiclesAndPedestriansWithoutClutter() {
        val boxes = floatArrayOf(
            0.46f, 0.45f, 0.50f, 0.49f, // distant car, score 0.30 -> KEPT
            0.46f, 0.55f, 0.50f, 0.58f, // distant motorcycle, score 0.29 -> KEPT
            0.45f, 0.62f, 0.52f, 0.65f, // distant person, score 0.31 -> KEPT
            0.50f, 0.10f, 0.62f, 0.22f, // chair, score 0.30 -> FILTERED by general 0.45 threshold
            0.45f, 0.20f, 0.50f, 0.25f  // very noisy car, score 0.22 -> FILTERED by 0.28 early floor
        )
        val classes = floatArrayOf(2f, 3f, 0f, 61f, 2f)
        val scores = floatArrayOf(0.30f, 0.29f, 0.31f, 0.30f, 0.22f)

        val detections = DetectionPostProcessor.parseSsdOutputs(
            boxesFlat = boxes,
            classesFlat = classes,
            scoresFlat = scores,
            detectionCount = 5,
            confidenceThreshold = 0.45f,
            maxDetections = 20,
            timestampMs = 1000L,
            labels = CocoLabels.EFFICIENTDET_COCO_90_LABELS,
            earlyVehicleThreshold = 0.28f
        )

        val labels = detections.map { it.label }.toSet()
        assertEquals(setOf("car", "motorcycle", "person"), labels)
    }

    @Test
    fun simultaneousMultiObjectDecoding_handles15DistinctCocoObjects() {
        val classIds = intArrayOf(0, 1, 2, 3, 5, 7, 9, 12, 16, 26, 36, 43, 61, 72, 76)
        val boxes = FloatArray(classIds.size * 4)
        val classes = FloatArray(classIds.size)
        val scores = FloatArray(classIds.size)

        for (i in classIds.indices) {
            val row = i / 5
            val col = i % 5
            val top = 0.05f + row * 0.30f
            val left = 0.02f + col * 0.19f
            boxes[i * 4] = top
            boxes[i * 4 + 1] = left
            boxes[i * 4 + 2] = top + 0.20f
            boxes[i * 4 + 3] = left + 0.15f
            classes[i] = classIds[i].toFloat()
            scores[i] = 0.55f + (i % 4) * 0.10f
        }

        val detections = DetectionPostProcessor.parseSsdOutputs(
            boxesFlat = boxes,
            classesFlat = classes,
            scoresFlat = scores,
            detectionCount = classIds.size,
            confidenceThreshold = 0.35f,
            maxDetections = 20,
            timestampMs = 2000L,
            labels = CocoLabels.EFFICIENTDET_COCO_90_LABELS
        )

        assertEquals(15, detections.size)
        assertEquals(15, detections.map { it.label }.toSet().size)
    }

    @Test
    fun postProcessor_rejectsOutOfRangeClassIdsAndNaNBoxes() {
        val boxes = floatArrayOf(
            0.1f, 0.1f, 0.4f, 0.4f, // out of range class 999
            Float.NaN, 0.1f, 0.5f, 0.5f, // NaN box coordinate
            0.2f, 0.2f, 0.5f, 0.5f  // valid dog
        )
        val classes = floatArrayOf(999f, 2f, 17f)
        val scores = floatArrayOf(0.95f, 0.90f, 0.70f)

        val detections = DetectionPostProcessor.parseSsdOutputs(
            boxesFlat = boxes,
            classesFlat = classes,
            scoresFlat = scores,
            detectionCount = 3,
            confidenceThreshold = 0.35f,
            maxDetections = 20,
            timestampMs = 1000L,
            labels = CocoLabels.EFFICIENTDET_COCO_90_LABELS
        )

        assertEquals(1, detections.size)
        assertEquals("dog", detections.single().label)
    }

    @Test
    fun trackerCoasting_keepsEstablishedTracksVisibleDuringBriefDropAndExpiresCleanly() {
        val tracker = ObjectTracker(
            iouMatchThreshold = 0.25f,
            maxMissedFrames = 6,
            maxCoastFrames = 3,
            minHitsToCoast = 2
        )
        val det1 = DetectedObject("car", ObjectCategory.CAR, 0.75f, NormalizedBox(0.30f, 0.45f, 0.45f, 0.60f), 0L)
        val det2 = DetectedObject("car", ObjectCategory.CAR, 0.78f, NormalizedBox(0.32f, 0.45f, 0.47f, 0.60f), 200L)
        // Noise one-hit track (must NOT coast!)
        val noise = DetectedObject("chair", ObjectCategory.FURNITURE, 0.40f, NormalizedBox(0.05f, 0.70f, 0.15f, 0.85f), 200L)

        val t1 = tracker.update(listOf(det1), 0L).single()
        assertFalse(t1.isCoasted)

        val frame2 = tracker.update(listOf(det2, noise), 200L)
        assertEquals(2, frame2.size)
        val carId = frame2.first { it.label == "car" }.trackId

        // Temporary drop frame 1: established car coasts (isCoasted=true, same ID), 1-hit chair disappears
        val drop1 = tracker.update(emptyList(), 400L)
        assertEquals(1, drop1.size)
        assertEquals(carId, drop1.single().trackId)
        assertTrue(drop1.single().isCoasted)
        assertTrue("Expected coasted confidence decay", drop1.single().confidence < 0.78f)

        // Temporary drop frames 2 & 3 still coast
        assertEquals(1, tracker.update(emptyList(), 600L).size)
        assertEquals(1, tracker.update(emptyList(), 800L).size)

        // Drop frame 4 exceeds maxCoastFrames (3) -> no longer rendered!
        assertTrue(tracker.update(emptyList(), 1000L).isEmpty())

        // Reappearance within maxMissedFrames (6) recovers SAME trackId and clears isCoasted
        val detBack = DetectedObject("car", ObjectCategory.CAR, 0.82f, NormalizedBox(0.38f, 0.45f, 0.53f, 0.60f), 1200L)
        val recovered = tracker.update(listOf(detBack), 1200L).single()
        assertEquals(carId, recovered.trackId)
        assertFalse(recovered.isCoasted)
    }

    @Test
    fun kinematicsAndMemory_handleCoastedTracksSafelyWithoutFakeData() {
        val tracker = ObjectTracker(iouMatchThreshold = 0.25f, maxMissedFrames = 6, maxCoastFrames = 3, minHitsToCoast = 2)
        val engine = DashcamKinematicsEngine()
        val recorder = MemoryEventRecorder()
        val cal = CameraCalibrationConfig(
            isCalibrated = true,
            focalLengthPx = 1440f,
            frameWidthPx = 1280,
            frameHeightPx = 960,
            referenceFrameWidthPx = 1280
        )

        var lastSpeed = 0f
        for (step in 0..3) {
            val t = step * 200L
            val dist = 22f - step * 2f
            val w = (1.8f * 1440f / dist) / 1280f
            val det = DetectedObject("car", ObjectCategory.CAR, 0.82f, NormalizedBox(0.5f - w / 2f, 0.48f, 0.5f + w / 2f, 0.60f), t)
            val tracks = tracker.update(listOf(det), t)
            val tel = engine.analyze(tracks, cal, timestampMs = t).first.single()
            if (tel.estimatedSpeedKmh != null) lastSpeed = tel.estimatedSpeedKmh
        }
        assertTrue("Expected positive moving speed before drop, got $lastSpeed", lastSpeed > 15f)

        // Frame drops -> car coasts with isCoasted=true
        val coastedTracks = tracker.update(emptyList(), 800L)
        assertTrue(coastedTracks.single().isCoasted)

        // Kinematics keeps the last valid speed smoothly (no blinking out)
        val coastedTel = engine.analyze(coastedTracks, cal, timestampMs = 800L).first.single()
        assertTrue(coastedTel.isSpeedAvailable)
        assertEquals(SpeedReliability.CALIBRATED_ESTIMATE, coastedTel.speedReliability)
        assertNotNull(coastedTel.estimatedSpeedKmh)
        assertEquals(lastSpeed, coastedTel.estimatedSpeedKmh!!, 0.01f)

        // Visual Memory MUST NOT save coasted tracks
        val savedEvents = recorder.evaluate(coastedTracks, timestampMs = 800L, confidenceThreshold = 0.35f)
        assertTrue("Visual memory must ignore coasted frames", savedEvents.isEmpty())
    }
}
