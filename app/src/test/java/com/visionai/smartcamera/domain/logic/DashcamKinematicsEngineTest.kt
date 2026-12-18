package com.visionai.smartcamera.domain.logic

import com.visionai.smartcamera.domain.model.CameraCalibrationConfig
import com.visionai.smartcamera.domain.model.NormalizedBox
import com.visionai.smartcamera.domain.model.ObjectCategory
import com.visionai.smartcamera.domain.model.TrackedObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DashcamKinematicsEngineTest {

    @Test
    fun `uncalibrated camera returns unavailable distance and speed`() {
        val engine = DashcamKinematicsEngine()
        val uncalibrated = CameraCalibrationConfig(isCalibrated = false, focalLengthPx = 0f, frameWidthPx = 640)
        val carTrack = TrackedObject(
            trackId = 1,
            label = "car",
            category = ObjectCategory.CAR,
            confidence = 0.90f,
            boundingBox = NormalizedBox(0.3f, 0.3f, 0.5f, 0.6f),
            firstSeenMs = 1000L,
            lastSeenMs = 1500L,
            consecutiveHits = 4
        )

        val (telemetries, _) = engine.analyze(listOf(carTrack), uncalibrated, 1500L)
        assertEquals(1, telemetries.size)
        assertFalse(telemetries[0].isDistanceEstimated)
        assertNull(telemetries[0].estimatedDistanceMeters)
        assertFalse(telemetries[0].isSpeedAvailable)
        assertNull(telemetries[0].estimatedSpeedKmh)
    }

    @Test
    fun `calibrated camera computes pinhole distance and speed after multi-frame baseline`() {
        val engine = DashcamKinematicsEngine()
        val calibrated = CameraCalibrationConfig(
            isCalibrated = true,
            focalLengthPx = 720f,
            cameraHeightMeters = 1.25f,
            egoSpeedMetersPerSec = 10f, // 36 km/h
            frameWidthPx = 640,
            frameHeightPx = 480
        )

        // Car pixel width = 0.2 * 640 = 128 px -> distance = (1.80 * 720) / 128 = 10.125 m
        val track1 = TrackedObject(
            trackId = 7,
            label = "car",
            category = ObjectCategory.CAR,
            confidence = 0.92f,
            boundingBox = NormalizedBox(0.4f, 0.4f, 0.6f, 0.7f),
            firstSeenMs = 1000L,
            lastSeenMs = 1000L,
            consecutiveHits = 1
        )
        engine.analyze(listOf(track1), calibrated, 1000L)
        engine.analyze(listOf(track1.copy(consecutiveHits = 2, lastSeenMs = 1200L)), calibrated, 1200L)
        val (telemetries, _) = engine.analyze(
            listOf(track1.copy(consecutiveHits = 3, lastSeenMs = 1500L)),
            calibrated,
            1500L
        )

        assertEquals(1, telemetries.size)
        assertTrue(telemetries[0].isDistanceEstimated)
        assertEquals(10.125f, telemetries[0].estimatedDistanceMeters ?: 0f, 0.05f)
        assertTrue(telemetries[0].isSpeedAvailable)
        assertEquals(36.0f, telemetries[0].estimatedSpeedKmh ?: 0f, 0.5f)
    }
}
