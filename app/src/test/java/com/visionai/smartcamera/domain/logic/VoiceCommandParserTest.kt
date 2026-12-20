package com.visionai.smartcamera.domain.logic

import com.visionai.smartcamera.domain.model.NormalizedBox
import com.visionai.smartcamera.domain.model.ObjectCategory
import com.visionai.smartcamera.domain.model.TrackedObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceCommandParserTest {

    @Test
    fun `parses Hindi and Hinglish voice commands accurately`() {
        assertEquals(VoiceCommand.OpenCamera, VoiceCommandParser.parse("Camera kholo"))
        assertEquals(VoiceCommand.CapturePhoto, VoiceCommandParser.parse("Photo kheecho"))
        assertEquals(VoiceCommand.StartVideoRecording, VoiceCommandParser.parse("Video recording shuru karo"))
        assertEquals(VoiceCommand.DescribeFrontScene, VoiceCommandParser.parse("Samne kya hai?"))
        assertEquals(VoiceCommand.CountVehicles, VoiceCommandParser.parse("Kitni gaadiyan hain?"))
        assertEquals(VoiceCommand.EnableDashcamMode, VoiceCommandParser.parse("Dashcam mode chalu karo"))
        assertEquals(VoiceCommand.StopScanning, VoiceCommandParser.parse("Scanning band karo"))
    }

    @Test
    fun `builds truthful Hindi announcement when model is inactive vs active`() {
        val inactiveMsg = VoiceCommandParser.buildHindiSceneAnnouncement(emptyList(), isModelActive = false)
        assertTrue(inactiveMsg.contains("लोड नहीं है"))

        val tracks = listOf(
            TrackedObject(1, "car", ObjectCategory.CAR, 0.9f, NormalizedBox(0.1f, 0.2f, 0.4f, 0.6f), 1L, 1L, 2),
            TrackedObject(2, "motorcycle", ObjectCategory.BIKE, 0.85f, NormalizedBox(0.5f, 0.2f, 0.7f, 0.6f), 1L, 1L, 2),
            TrackedObject(3, "bicycle", ObjectCategory.BIKE, 0.82f, NormalizedBox(0.7f, 0.2f, 0.9f, 0.6f), 1L, 1L, 2)
        )
        val activeMsg = VoiceCommandParser.buildHindiSceneAnnouncement(tracks, isModelActive = true)
        assertTrue("Expected 'एक बाइक' in: $activeMsg", activeMsg.contains("एक बाइक"))
        assertTrue("Expected 'एक साइकिल' in: $activeMsg", activeMsg.contains("एक साइकिल"))
        assertTrue("Expected 'एक कार' in: $activeMsg", activeMsg.contains("एक कार"))
    }
}
