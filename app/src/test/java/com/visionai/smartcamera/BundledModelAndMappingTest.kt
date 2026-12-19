package com.visionai.smartcamera

import com.visionai.smartcamera.data.model.TfliteModelInspector
import com.visionai.smartcamera.domain.logic.CocoLabels
import com.visionai.smartcamera.domain.logic.CoordinateMapper
import com.visionai.smartcamera.domain.logic.DetectionPostProcessor
import com.visionai.smartcamera.domain.model.NormalizedBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BundledModelAndMappingTest {

    private fun resolveAssetFile(relativePath: String): File {
        val candidates = listOf(
            File("src/main/assets/$relativePath"),
            File("app/src/main/assets/$relativePath")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate bundled asset '$relativePath' from working dir '${File(".").absolutePath}'")
    }

    @Test
    fun `bundled efficientdet_lite0 tflite is valid and exposes expected tensor contract`() {
        val modelFile = resolveAssetFile("models/efficientdet_lite0.tflite")
        assertTrue("Expected real model file > 4 MB, got ${modelFile.length()}", modelFile.length() > 4_000_000L)

        val spec = TfliteModelInspector.inspectFile(modelFile)
        assertTrue(spec.isValidFlatBuffer)
        assertEquals(320, spec.inputWidth)
        assertEquals(320, spec.inputHeight)
        assertEquals(3, spec.inputChannels)
        assertEquals("UINT8", spec.inputType)
        assertTrue(spec.isQuantized)
        assertEquals(4, spec.outputCount)
        assertEquals(90, spec.embeddedLabels.size)
    }

    @Test
    fun `bundled labelmap matches embedded metadata and CocoLabels exactly`() {
        val modelFile = resolveAssetFile("models/efficientdet_lite0.tflite")
        val labelFile = resolveAssetFile("models/labelmap.txt")
        val fileLabels = labelFile.readLines(Charsets.UTF_8).map { it.trim() }
        val embeddedLabels = TfliteModelInspector.extractEmbeddedLabels(modelFile)

        assertEquals(90, fileLabels.size)
        assertEquals(embeddedLabels, fileLabels)
        assertEquals(CocoLabels.EFFICIENTDET_COCO_90_LABELS, fileLabels)

        assertEquals("person", CocoLabels.resolveLabel(0, fileLabels))
        assertEquals("car", CocoLabels.resolveLabel(2, fileLabels))
        assertEquals("???", CocoLabels.resolveLabel(11, fileLabels))
        assertEquals("stop sign", CocoLabels.resolveLabel(12, fileLabels))
        assertEquals("chair", CocoLabels.resolveLabel(61, fileLabels))
        assertEquals("tv", CocoLabels.resolveLabel(71, fileLabels))
        assertEquals("laptop", CocoLabels.resolveLabel(72, fileLabels))
        assertEquals("cell phone", CocoLabels.resolveLabel(76, fileLabels))
        assertEquals("toothbrush", CocoLabels.resolveLabel(89, fileLabels))
    }

    @Test
    fun `post processor skips placeholder COCO slots and retains valid detections`() {
        val boxes = floatArrayOf(
            0.1f, 0.1f, 0.5f, 0.5f, // class 11 -> "???" (must skip)
            0.2f, 0.3f, 0.7f, 0.8f, // class 76 -> "cell phone" (must keep)
            0.1f, 0.2f, 0.6f, 0.4f  // class 12 -> "stop sign" (must keep)
        )
        val classes = floatArrayOf(11f, 76f, 12f)
        val scores = floatArrayOf(0.95f, 0.82f, 0.65f)

        val detections = DetectionPostProcessor.parseSsdOutputs(
            boxesFlat = boxes,
            classesFlat = classes,
            scoresFlat = scores,
            detectionCount = 3,
            confidenceThreshold = 0.5f,
            maxDetections = 10,
            timestampMs = 1000L,
            labels = CocoLabels.EFFICIENTDET_COCO_90_LABELS
        )

        assertEquals(2, detections.size)
        assertEquals("cell phone", detections[0].label)
        assertEquals("stop sign", detections[1].label)
        assertFalse(detections.any { it.label == "???" })
    }

    @Test
    fun `CoordinateMapper applies FILL_CENTER crop compensation accurately`() {
        // 480x640 (3:4 portrait) frame shown on a 1080x2400 (tall) viewport:
        // scale = max(1080/480=2.25, 2400/640=3.75) = 3.75
        // scaledW = 1800, offsetX = (1080 - 1800) / 2 = -360, scaledH = 2400, offsetY = 0
        val centerBox = NormalizedBox(0.25f, 0.25f, 0.75f, 0.75f)
        val mapped = CoordinateMapper.mapFillCenterBox(
            box = centerBox,
            frameWidth = 480,
            frameHeight = 640,
            viewWidth = 1080f,
            viewHeight = 2400f
        )

        assertEquals(90f, mapped.left, 0.5f)   // 0.25 * 1800 - 360 = 90
        assertEquals(990f, mapped.right, 0.5f) // 0.75 * 1800 - 360 = 990
        assertEquals(600f, mapped.top, 0.5f)   // 0.25 * 2400 = 600
        assertEquals(1800f, mapped.bottom, 0.5f)
    }

    @Test
    fun `CoordinateMapper supports mirroring and clamps outside-crop boxes`() {
        val leftSide = NormalizedBox(0.1f, 0.2f, 0.3f, 0.5f)
        val mirrored = CoordinateMapper.mapFillCenterBox(
            box = leftSide,
            frameWidth = 100,
            frameHeight = 100,
            viewWidth = 100f,
            viewHeight = 100f,
            mirrorHorizontally = true
        )
        assertEquals(70f, mirrored.left, 0.1f)
        assertEquals(90f, mirrored.right, 0.1f)

        val clamped = CoordinateMapper.mapFillCenterBox(
            box = NormalizedBox(-0.2f, -0.1f, 1.3f, 1.4f),
            frameWidth = 480,
            frameHeight = 640,
            viewWidth = 1080f,
            viewHeight = 2400f
        )
        assertEquals(0f, clamped.left, 0.01f)
        assertEquals(0f, clamped.top, 0.01f)
        assertEquals(1080f, clamped.right, 0.01f)
        assertEquals(2400f, clamped.bottom, 0.01f)
    }
}
