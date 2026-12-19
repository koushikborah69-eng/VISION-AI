package com.visionai.smartcamera

import com.visionai.smartcamera.data.voice.JarvisVoiceCatalog
import com.visionai.smartcamera.data.voice.VoiceDescriptor
import com.visionai.smartcamera.data.voice.VoiceGender
import com.visionai.smartcamera.data.voice.VoiceProfile
import com.visionai.smartcamera.domain.model.VoiceSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JarvisVoiceUpgradeTest {

    @Test
    fun voiceSettings_defaultsToDeepJarvisMaleBaritoneProfile() {
        val defaults = VoiceSettings()
        assertEquals(VoiceProfile.DEEP_JARVIS_MALE, defaults.voiceProfile)
        assertEquals(0.78f, defaults.voicePitch, 0.001f)
        assertEquals(0.92f, defaults.speechRate, 0.001f)
        assertTrue(defaults.roboticCharacterEnabled)
        assertTrue(defaults.preferHindiLanguage)
        assertEquals("", defaults.preferredVoiceName)
    }

    @Test
    fun classifyGender_handlesExplicitTagsAndKeepsOpaqueIdsUnverified() {
        assertEquals(VoiceGender.MALE, JarvisVoiceCatalog.classifyGender("hi-in-voice", setOf("gender=male")))
        assertEquals(VoiceGender.FEMALE, JarvisVoiceCatalog.classifyGender("hi-in-voice", setOf("gender=female")))
        assertEquals(VoiceGender.MALE, JarvisVoiceCatalog.classifyGender("en-gb-x-gbd-local", emptySet()))
        assertEquals(VoiceGender.MALE, JarvisVoiceCatalog.classifyGender("hi+m3", emptySet()))
        assertEquals(VoiceGender.MALE, JarvisVoiceCatalog.classifyGender("hi-IN-Madhur-Neural", emptySet()))
        assertEquals(VoiceGender.FEMALE, JarvisVoiceCatalog.classifyGender("hi-IN-Swara-Neural", emptySet()))
        assertEquals(VoiceGender.FEMALE, JarvisVoiceCatalog.classifyGender("en-gb-x-gba-local", emptySet()))
        assertEquals(VoiceGender.FEMALE, JarvisVoiceCatalog.classifyGender("hi+f2", emptySet()))
        // Must NOT match "male" inside "female"
        assertEquals(VoiceGender.FEMALE, JarvisVoiceCatalog.classifyGender("custom-female-voice", emptySet()))
        // Opaque vendor IDs without metadata must remain honest UNSPECIFIED
        assertEquals(VoiceGender.UNSPECIFIED, JarvisVoiceCatalog.classifyGender("hi-in-x-hie-local", emptySet()))
    }

    @Test
    fun selectBestVoice_prefersOfflineHindiMaleForDeepJarvisProfile() {
        val voices = listOf(
            VoiceDescriptor("hi-IN-Swara-local", "hi-IN", quality = 400, isNetworkRequired = false),
            VoiceDescriptor("hi-IN-Madhur-network", "hi-IN", quality = 500, isNetworkRequired = true),
            VoiceDescriptor("hi-IN-Prabhat-local", "hi-IN", quality = 400, isNetworkRequired = false),
            VoiceDescriptor("en-gb-x-gbd-local", "en-GB", quality = 400, isNetworkRequired = false)
        )
        val result = JarvisVoiceCatalog.selectBestVoice(
            voices = voices,
            profile = VoiceProfile.DEEP_JARVIS_MALE,
            preferHindi = true
        )
        assertEquals("hi-IN-Prabhat-local", result.selectedVoice?.name)
        assertTrue(result.hasConfirmedGenderMatch)
        assertTrue(result.hasHindiVoice)
        assertFalse(result.usedManualOverride)
    }

    @Test
    fun selectBestVoice_prefersBritishMaleForEnglishFallback() {
        val voices = listOf(
            VoiceDescriptor("en-us-x-iom-local", "en-US", quality = 400, isNetworkRequired = false),
            VoiceDescriptor("en-gb-x-gbd-local", "en-GB", quality = 400, isNetworkRequired = false),
            VoiceDescriptor("en-gb-x-gba-local", "en-GB", quality = 400, isNetworkRequired = false)
        )
        val result = JarvisVoiceCatalog.selectBestVoice(
            voices = voices,
            profile = VoiceProfile.DEEP_JARVIS_MALE,
            preferHindi = false
        )
        assertEquals("en-gb-x-gbd-local", result.selectedVoice?.name)
        assertTrue(result.hasConfirmedGenderMatch)
    }

    @Test
    fun selectBestVoice_honorsFemaleProfileAndManualOverride() {
        val voices = listOf(
            VoiceDescriptor("hi-IN-Prabhat-local", "hi-IN", quality = 400, isNetworkRequired = false),
            VoiceDescriptor("hi-IN-Swara-local", "hi-IN", quality = 400, isNetworkRequired = false),
            VoiceDescriptor("hi-in-x-hie-local", "hi-IN", quality = 300, isNetworkRequired = false)
        )

        val femalePick = JarvisVoiceCatalog.selectBestVoice(voices, VoiceProfile.FEMALE, preferHindi = true)
        assertEquals("hi-IN-Swara-local", femalePick.selectedVoice?.name)
        assertTrue(femalePick.hasConfirmedGenderMatch)

        val manualPick = JarvisVoiceCatalog.selectBestVoice(
            voices = voices,
            profile = VoiceProfile.DEEP_JARVIS_MALE,
            preferHindi = true,
            preferredVoiceName = "hi-in-x-hie-local"
        )
        assertEquals("hi-in-x-hie-local", manualPick.selectedVoice?.name)
        assertTrue(manualPick.usedManualOverride)
        assertFalse(manualPick.hasConfirmedGenderMatch)
    }

    @Test
    fun selectBestVoice_reportsHonestWarningWhenNoMaleOrNoVoicesAvailable() {
        val femaleOnly = listOf(
            VoiceDescriptor("hi-IN-Swara-local", "hi-IN", quality = 400, isNetworkRequired = false)
        )
        val fallback = JarvisVoiceCatalog.selectBestVoice(femaleOnly, VoiceProfile.DEEP_JARVIS_MALE, preferHindi = true)
        assertFalse(fallback.hasConfirmedGenderMatch)
        assertTrue(fallback.statusMessage.contains("No male voice", ignoreCase = true))

        val empty = JarvisVoiceCatalog.selectBestVoice(emptyList(), VoiceProfile.DEEP_JARVIS_MALE, preferHindi = true)
        assertNull(empty.selectedVoice)
        assertFalse(empty.hasHindiVoice)
        assertTrue(empty.statusMessage.contains("Install", ignoreCase = true))
    }

    @Test
    fun diagnosticsSummary_containsEngineVoiceProfilePitchRateAndDsp() {
        val voice = VoiceDescriptor("hi-IN-Prabhat-local", "hi-IN", quality = 400, isNetworkRequired = false)
        val summary = JarvisVoiceCatalog.buildDiagnosticsSummary(
            enginePackage = "com.google.android.tts",
            engineLabel = "Speech Services by Google",
            voice = voice,
            profile = VoiceProfile.DEEP_JARVIS_MALE,
            pitch = 0.78f,
            rate = 0.92f,
            dspStatus = "Subtle EQ + Bass warmth active"
        )
        assertTrue(summary.contains("Speech Services by Google"))
        assertTrue(summary.contains("hi-IN-Prabhat-local"))
        assertTrue(summary.contains("Deep JARVIS Male"))
        assertTrue(summary.contains("0.78"))
        assertTrue(summary.contains("0.92x"))
        assertTrue(summary.contains("Subtle EQ + Bass warmth active"))
    }
}
