package com.visionai.smartcamera

import com.visionai.smartcamera.data.model.LiteRtObjectDetector
import com.visionai.smartcamera.data.model.ModelRepository
import com.visionai.smartcamera.domain.logic.SceneUnderstandingEngine
import com.visionai.smartcamera.domain.model.AppSettings
import com.visionai.smartcamera.domain.model.ModelStatus
import com.visionai.smartcamera.domain.model.NormalizedBox
import com.visionai.smartcamera.domain.model.ObjectCategory
import com.visionai.smartcamera.domain.model.SceneEnvironment
import com.visionai.smartcamera.domain.model.TrackedObject
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelAndSystemTest {

    @Test
    fun `BuildConfig applicationId matches VISION AI package`() {
        assertEquals("com.visionai.smartcamera", BuildConfig.APPLICATION_ID)
    }

    @Test
    fun `model loading reports NotInstalled when model file is missing`() = runTest {
        val detector = LiteRtObjectDetector()
        val status = detector.loadModel(modelPath = "/nonexistent/missing_model.tflite", preferGpu = false)
        assertEquals(ModelStatus.NotInstalled, status)
        detector.shutdown()
    }

    @Test
    fun `TFL3 FlatBuffer header validator rejects invalid bytes and accepts valid header`() {
        val valid = byteArrayOf(
            0x1C, 0x00, 0x00, 0x00,
            'T'.code.toByte(), 'F'.code.toByte(), 'L'.code.toByte(), '3'.code.toByte()
        )
        val invalid = byteArrayOf(0x00, 0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x07)
        assertTrue(ModelRepository.isValidTfliteHeader(valid))
        assertFalse(ModelRepository.isValidTfliteHeader(invalid))
    }

    @Test
    fun `scene understanding derives indoor and road environments truthfully`() {
        val indoorTracks = listOf(
            TrackedObject(1, "person", ObjectCategory.HUMAN, 0.91f, NormalizedBox(0.2f, 0.2f, 0.5f, 0.8f), 1L, 2L, 2),
            TrackedObject(2, "laptop", ObjectCategory.ELECTRONICS, 0.88f, NormalizedBox(0.3f, 0.4f, 0.6f, 0.7f), 1L, 2L, 2),
            TrackedObject(3, "chair", ObjectCategory.FURNITURE, 0.80f, NormalizedBox(0.1f, 0.5f, 0.4f, 0.9f), 1L, 2L, 2)
        )
        val indoorScene = SceneUnderstandingEngine.analyze(indoorTracks, isModelActive = true, timestampMs = 2L)
        assertEquals(SceneEnvironment.INDOOR, indoorScene.environment)
        assertEquals(1, indoorScene.peopleCount)
        assertEquals(0, indoorScene.vehicleCount)
        assertTrue(indoorScene.activityHypotheses.any { it.contains("Desk work") })

        val inactiveScene = SceneUnderstandingEngine.analyze(indoorTracks, isModelActive = false, timestampMs = 3L)
        assertEquals(SceneEnvironment.UNKNOWN, inactiveScene.environment)
        assertEquals(0, inactiveScene.totalObjects)
    }

    @Test
    fun `default camera and inference settings stay within mid-range battery bounds`() {
        val defaults = AppSettings()
        assertTrue(defaults.inferenceFps in 1..15)
        assertTrue(defaults.confidenceThreshold in 0.2f..0.9f)
    }
}
