package com.visionai.smartcamera

import com.visionai.smartcamera.domain.logic.CocoLabels
import com.visionai.smartcamera.domain.logic.CoordinateMapper
import com.visionai.smartcamera.domain.logic.DetectionPostProcessor
import com.visionai.smartcamera.domain.logic.ObjectTracker
import com.visionai.smartcamera.domain.model.DetectedObject
import com.visionai.smartcamera.domain.model.NormalizedBox
import com.visionai.smartcamera.domain.model.ObjectCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DetectionOverlayMappingTest {

    @Test
    fun `formatDetectionLabel produces uppercase name and percentage`() {
        assertEquals("TRUCK 52%", CoordinateMapper.formatDetectionLabel("truck", 0.52f))
        assertEquals("PERSON 100%", CoordinateMapper.formatDetectionLabel(" person ", 1.2f))
        assertEquals("CAR 0%", CoordinateMapper.formatDetectionLabel("car", -0.1f))
    }

    @Test
    fun `mapFillCenterBox handles landscape frame on portrait phone and crops outside boxes`() {
        // 640x480 landscape frame inside 1080x2400 portrait viewport:
        // scale = max(1080/640 = 1.6875, 2400/480 = 5.0) = 5.0
        // scaledW = 3200, offsetX = (1080 - 3200) / 2 = -1060
        // Center [0.4..0.6] x [0.2..0.8] -> left=220, right=860, top=480, bottom=1920
        val center = NormalizedBox(0.4f, 0.2f, 0.6f, 0.8f)
        val mapped = CoordinateMapper.mapFillCenterBox(
            box = center,
            frameWidth = 640,
            frameHeight = 480,
            viewWidth = 1080f,
            viewHeight = 2400f
        )
        assertTrue(mapped.isVisible)
        assertEquals(220f, mapped.left, 0.5f)
        assertEquals(860f, mapped.right, 0.5f)
        assertEquals(480f, mapped.top, 0.5f)
        assertEquals(1920f, mapped.bottom, 0.5f)

        // Box on far left edge [0.0..0.2] maps to [-1060..-420] -> completely outside crop!
        val croppedOut = CoordinateMapper.mapFillCenterBox(
            box = NormalizedBox(0.0f, 0.2f, 0.2f, 0.8f),
            frameWidth = 640,
            frameHeight = 480,
            viewWidth = 1080f,
            viewHeight = 2400f
        )
        assertFalse(croppedOut.isVisible)
    }

    @Test
    fun `mapFillCenterBox handles 4-3 frame on 16-9 landscape viewport with vertical crop`() {
        // 640x480 (4:3) on 1920x1080 (16:9):
        // scale = max(1920/640 = 3.0, 1080/480 = 2.25) = 3.0
        // scaledW = 1920, offsetX = 0, scaledH = 1440, offsetY = (1080 - 1440)/2 = -180
        val mapped = CoordinateMapper.mapFillCenterBox(
            box = NormalizedBox(0.25f, 0.25f, 0.75f, 0.75f),
            frameWidth = 640,
            frameHeight = 480,
            viewWidth = 1920f,
            viewHeight = 1080f
        )
        assertTrue(mapped.isVisible)
        assertEquals(480f, mapped.left, 0.5f)
        assertEquals(1440f, mapped.right, 0.5f)
        assertEquals(180f, mapped.top, 0.5f)
        assertEquals(900f, mapped.bottom, 0.5f)
    }

    @Test
    fun `computeLabelPlacement draws above box, respects safeTopPx, clamps edges, and resolves collisions`() {
        val midBox = CoordinateMapper.mapFillCenterBox(
            box = NormalizedBox(0.2f, 0.4f, 0.7f, 0.7f),
            frameWidth = 480,
            frameHeight = 640,
            viewWidth = 1000f,
            viewHeight = 1000f
        )
        val above = CoordinateMapper.computeLabelPlacement(
            box = midBox,
            pillWidth = 160f,
            pillHeight = 40f,
            viewWidth = 1000f,
            viewHeight = 1000f,
            safeTopPx = 120f,
            safeBottomPx = 160f
        )
        assertTrue(above.placedAbove)
        assertTrue(above.bottom <= midBox.top)

        // Box starting behind top HUD bar must tuck label below safeTopPx instead of clipping
        val topBox = CoordinateMapper.mapFillCenterBox(
            box = NormalizedBox(0.1f, 0.0f, 0.9f, 0.6f),
            frameWidth = 1000,
            frameHeight = 1000,
            viewWidth = 1000f,
            viewHeight = 1000f
        )
        val tucked = CoordinateMapper.computeLabelPlacement(
            box = topBox,
            pillWidth = 160f,
            pillHeight = 40f,
            viewWidth = 1000f,
            viewHeight = 1000f,
            safeTopPx = 150f,
            safeBottomPx = 180f
        )
        assertFalse(tucked.placedAbove)
        assertTrue(tucked.top >= 150f)

        // Second overlapping label must nudge so labels do not cover each other
        val second = CoordinateMapper.computeLabelPlacement(
            box = midBox,
            pillWidth = 160f,
            pillHeight = 40f,
            viewWidth = 1000f,
            viewHeight = 1000f,
            safeTopPx = 120f,
            safeBottomPx = 160f,
            occupied = listOf(above)
        )
        assertFalse(second.overlaps(above))

        // Box hugging right edge keeps pill inside viewport
        val rightBox = CoordinateMapper.mapFillCenterBox(
            box = NormalizedBox(0.92f, 0.4f, 1.0f, 0.8f),
            frameWidth = 1000,
            frameHeight = 1000,
            viewWidth = 1000f,
            viewHeight = 1000f
        )
        val clampedRight = CoordinateMapper.computeLabelPlacement(
            box = rightBox,
            pillWidth = 180f,
            pillHeight = 40f,
            viewWidth = 1000f,
            viewHeight = 1000f
        )
        assertTrue(clampedRight.right <= 994f)
    }

    @Test
    fun `postProcessor and tracker handle truck 52 percent and multiple objects without stale boxes`() {
        // COCO EfficientDet-Lite0 class index 7 is "truck"
        assertEquals("truck", CocoLabels.resolveLabel(7))
        val boxes = floatArrayOf(
            0.20f, 0.15f, 0.70f, 0.85f, // truck
            0.35f, 0.05f, 0.80f, 0.30f  // person
        )
        val classes = floatArrayOf(7f, 0f)
        val scores = floatArrayOf(0.52f, 0.81f)

        val detections = DetectionPostProcessor.parseSsdOutputs(
            boxesFlat = boxes,
            classesFlat = classes,
            scoresFlat = scores,
            detectionCount = 2,
            confidenceThreshold = 0.45f,
            maxDetections = 12,
            timestampMs = 1000L,
            labels = CocoLabels.EFFICIENTDET_COCO_90_LABELS
        )
        assertEquals(2, detections.size)
        val truck = detections.first { it.label == "truck" }
        assertEquals(0.52f, truck.confidence, 0.001f)
        assertEquals(ObjectCategory.TRUCK, truck.category)
        assertEquals("TRUCK 52%", CoordinateMapper.formatDetectionLabel(truck.label, truck.confidence))

        val tracker = ObjectTracker()
        val liveTracks = tracker.update(detections, timestampMs = 1000L)
        assertEquals(2, liveTracks.size)
        assertEquals("person", liveTracks[0].label) // sorted highest confidence first
        assertEquals("truck", liveTracks[1].label)

        // Updating with updated live confidence reflects immediately
        val updatedTruck = DetectedObject(
            label = "truck",
            category = ObjectCategory.TRUCK,
            confidence = 0.67f,
            boundingBox = NormalizedBox(0.18f, 0.22f, 0.82f, 0.72f),
            timestampMs = 1200L
        )
        val frame2 = tracker.update(listOf(updatedTruck), timestampMs = 1200L)
        assertEquals(1, frame2.size)
        assertEquals(0.67f, frame2[0].confidence, 0.001f)

        // Empty frame immediately returns empty list (no stale boxes drawn!)
        val emptyFrame = tracker.update(emptyList(), timestampMs = 1400L)
        assertTrue(emptyFrame.isEmpty())
    }
}
