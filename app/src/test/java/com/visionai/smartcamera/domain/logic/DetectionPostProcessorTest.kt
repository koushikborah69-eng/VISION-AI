package com.visionai.smartcamera.domain.logic

import com.visionai.smartcamera.domain.model.ObjectCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DetectionPostProcessorTest {

    @Test
    fun `parseSsdOutputs filters low confidence and applies NMS to overlapping boxes`() {
        val boxes = floatArrayOf(
            0.1f, 0.1f, 0.5f, 0.5f, // car high conf
            0.12f, 0.11f, 0.51f, 0.49f, // overlapping duplicate car
            0.2f, 0.6f, 0.7f, 0.9f, // person
            0.0f, 0.0f, 0.3f, 0.3f // below threshold
        )
        val classes = floatArrayOf(2f, 2f, 0f, 5f)
        val scores = floatArrayOf(0.92f, 0.78f, 0.85f, 0.25f)

        val results = DetectionPostProcessor.parseSsdOutputs(
            boxesFlat = boxes,
            classesFlat = classes,
            scoresFlat = scores,
            detectionCount = 4,
            confidenceThreshold = 0.45f,
            maxDetections = 10,
            timestampMs = 1000L
        )

        assertEquals(2, results.size)
        assertEquals("car", results[0].label)
        assertEquals(ObjectCategory.CAR, results[0].category)
        assertEquals(0.92f, results[0].confidence, 0.001f)
        assertEquals("person", results[1].label)
        assertEquals(ObjectCategory.HUMAN, results[1].category)
    }

    @Test
    fun `parseSsdOutputs handles empty or zero count gracefully`() {
        val results = DetectionPostProcessor.parseSsdOutputs(
            boxesFlat = FloatArray(0),
            classesFlat = FloatArray(0),
            scoresFlat = FloatArray(0),
            detectionCount = 0,
            confidenceThreshold = 0.45f,
            maxDetections = 10,
            timestampMs = 1000L
        )
        assertTrue(results.isEmpty())
    }
}
