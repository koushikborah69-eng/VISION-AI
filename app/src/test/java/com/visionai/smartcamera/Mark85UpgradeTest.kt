package com.visionai.smartcamera

import com.visionai.smartcamera.data.memory.VisionMemoryDatabase
import com.visionai.smartcamera.domain.logic.DashcamKinematicsEngine
import com.visionai.smartcamera.domain.logic.VoiceCommand
import com.visionai.smartcamera.domain.logic.VoiceCommandParser
import com.visionai.smartcamera.domain.model.AppSettings
import com.visionai.smartcamera.domain.model.CameraCalibrationConfig
import com.visionai.smartcamera.domain.model.DetectionLabelHelper
import com.visionai.smartcamera.domain.model.MotionDirection
import com.visionai.smartcamera.domain.model.NormalizedBox
import com.visionai.smartcamera.domain.model.ObjectCategory
import com.visionai.smartcamera.domain.model.TrackedObject
import com.visionai.smartcamera.sensors.CompassState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Mark85UpgradeTest {

    @Test
    fun compassState_formatsCardinalsAndUnavailableStateHonestly() {
        assertEquals("HDG --", CompassState(isAvailable = false).formattedShort())
        assertEquals("N", CompassState.cardinalFromAzimuth(0f))
        assertEquals("N", CompassState.cardinalFromAzimuth(358f))
        assertEquals("NE", CompassState.cardinalFromAzimuth(45f))
        assertEquals("E", CompassState.cardinalFromAzimuth(90f))
        assertEquals("SW", CompassState.cardinalFromAzimuth(225f))
        assertEquals("W", CompassState.cardinalFromAzimuth(270f))
        assertEquals("NW", CompassState.cardinalFromAzimuth(315f))
        assertEquals("E 092°", CompassState(isAvailable = true, azimuthDeg = 92.4f, cardinal = "E").formattedShort())
    }

    @Test
    fun detectionLabelHelper_returnsUnknownObjectWhenUncertain() {
        assertEquals(
            DetectionLabelHelper.UNKNOWN_LABEL,
            DetectionLabelHelper.displayName("car", ObjectCategory.CAR, confidence = 0.30f, minCertainty = 0.42f)
        )
        assertEquals(
            DetectionLabelHelper.UNKNOWN_LABEL,
            DetectionLabelHelper.displayName("", ObjectCategory.OTHER, confidence = 0.90f)
        )
        assertEquals(
            DetectionLabelHelper.UNKNOWN_LABEL,
            DetectionLabelHelper.displayName("gadget", ObjectCategory.OTHER, confidence = 0.48f)
        )
        assertEquals(
            "CAR",
            DetectionLabelHelper.displayName("car", ObjectCategory.CAR, confidence = 0.78f)
        )
        assertEquals(
            "STOP SIGN",
            DetectionLabelHelper.displayName("stop sign", ObjectCategory.TRAFFIC_SIGN, confidence = 0.81f)
        )
    }

    @Test
    fun dashcamKinematics_computesApproachingDepartingLateralAndStationaryDirections() {
        val cal = CameraCalibrationConfig(
            isCalibrated = true,
            focalLengthPx = 1440f,
            cameraHeightMeters = 1.4f,
            frameWidthPx = 1280,
            frameHeightPx = 960,
            referenceFrameWidthPx = 1280
        )

        // Approaching vehicle (width grows => distance shrinks)
        val approachEngine = DashcamKinematicsEngine()
        var lastApproach = MotionDirection.UNKNOWN
        for (step in 0..4) {
            val t = step * 200L
            val dist = 25f - step * 2.5f
            val w = (1.8f * 1440f / dist) / 1280f
            val track = TrackedObject(1, "car", ObjectCategory.CAR, 0.85f, NormalizedBox(0.5f - w / 2f, 0.48f, 0.5f + w / 2f, 0.62f), 0L, t, step + 1)
            lastApproach = approachEngine.analyze(listOf(track), cal, t).first.single().motionDirection
        }
        assertEquals(MotionDirection.APPROACHING, lastApproach)

        // Departing vehicle (width shrinks => distance increases)
        val departEngine = DashcamKinematicsEngine()
        var lastDepart = MotionDirection.UNKNOWN
        for (step in 0..4) {
            val t = step * 200L
            val dist = 12f + step * 2.5f
            val w = (1.8f * 1440f / dist) / 1280f
            val track = TrackedObject(2, "car", ObjectCategory.CAR, 0.85f, NormalizedBox(0.5f - w / 2f, 0.48f, 0.5f + w / 2f, 0.62f), 0L, t, step + 1)
            lastDepart = departEngine.analyze(listOf(track), cal, t).first.single().motionDirection
        }
        assertEquals(MotionDirection.DEPARTING, lastDepart)

        // Crossing right
        val crossEngine = DashcamKinematicsEngine()
        var lastCross = MotionDirection.UNKNOWN
        for (step in 0..4) {
            val t = step * 200L
            val w = (1.8f * 1440f / 16f) / 1280f
            val cx = 0.25f + step * 0.08f
            val track = TrackedObject(3, "car", ObjectCategory.CAR, 0.85f, NormalizedBox(cx - w / 2f, 0.48f, cx + w / 2f, 0.62f), 0L, t, step + 1)
            lastCross = crossEngine.analyze(listOf(track), cal, t).first.single().motionDirection
        }
        assertEquals(MotionDirection.MOVING_RIGHT, lastCross)

        // Uncalibrated track must report UNKNOWN (never fabricated motion)
        val uncalEngine = DashcamKinematicsEngine()
        val uncalTrack = TrackedObject(4, "car", ObjectCategory.CAR, 0.85f, NormalizedBox(0.4f, 0.48f, 0.6f, 0.62f), 0L, 500L, 4)
        val uncalTel = uncalEngine.analyze(listOf(uncalTrack), cal.copy(isCalibrated = false), 500L).first.single()
        assertEquals(MotionDirection.UNKNOWN, uncalTel.motionDirection)
        assertFalse(uncalTel.isSpeedAvailable)
    }

    @Test
    fun jarvisVoiceCommands_parseWakePrefixAndHudControls() {
        assertEquals(VoiceCommand.StopScanning, VoiceCommandParser.parse("Jarvis scan band karo"))
        assertEquals(VoiceCommand.SystemStatus, VoiceCommandParser.parse("Jarvis system status"))
        assertEquals(VoiceCommand.SystemStatus, VoiceCommandParser.parse("GPS status"))
        assertEquals(VoiceCommand.ReportNearestSpeed, VoiceCommandParser.parse("Jarvis speed batao"))
        assertEquals(VoiceCommand.ToggleHudPanels, VoiceCommandParser.parse("HUD panels chhupao"))
        assertEquals(VoiceCommand.ToggleScanningAnimation, VoiceCommandParser.parse("Arc reactor animation"))
        assertEquals(VoiceCommand.ToggleOrangeHighlight, VoiceCommandParser.parse("Orange highlight"))
        assertEquals(VoiceCommand.OpenMemory, VoiceCommandParser.parse("Memory kholo"))
    }

    @Test
    fun mark85SettingsAndDatabaseVersion_preserveCompatibility() {
        val settings = AppSettings()
        assertTrue(settings.hudOrangeHighlights)
        assertTrue(settings.scanningAnimationEnabled)
        assertTrue(settings.showFpsDisplay)
        assertTrue(settings.objectTrackingEnabled)
        assertTrue(settings.showTelemetryPanels)
        assertEquals("vision_ai_visual_memory.db", VisionMemoryDatabase.DATABASE_NAME)
    }
}
