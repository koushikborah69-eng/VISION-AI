package com.visionai.smartcamera

import com.visionai.smartcamera.domain.logic.NightVisionEngine
import com.visionai.smartcamera.domain.logic.OrientationLockMode
import com.visionai.smartcamera.domain.logic.SpeedLimitSignDetector
import com.visionai.smartcamera.domain.logic.TrackingLineColorKey
import com.visionai.smartcamera.domain.logic.TrackingLineHelper
import com.visionai.smartcamera.domain.logic.ViewBox
import com.visionai.smartcamera.domain.logic.VoiceAlertQueue
import com.visionai.smartcamera.domain.model.ObjectCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM verification suite for Mark 85 Ultimate (v2.0):
 * - Individual reticle-to-object-center neon lines (5 & 10 simultaneous objects, no cap, no shared endpoints)
 * - Sequential numbered labels (1 CAR, 2 CAR, 3 BIKE, 4 TRUCK, 5 PERSON, 6 BUS, etc.)
 * - Software Night Vision engine (exposure boost clamp, low-light cooldown, honest SW label)
 * - JARVIS Hindi voice alert helpers (speed limit, low-light prompt, singular/plural/approaching)
 * - OrientationLockMode cycling labels & Portrait/Landscape reticle-to-center coordinates
 * - Road speed-limit unknown vs verified handling
 */
class Mark85UltimateSystemTest {

    @Test
    fun fiveSimultaneousObjectsGetFiveDistinctReticleToCenterLines() {
        val viewW = 1080f
        val viewH = 2400f
        val reticleX = viewW * 0.5f
        val reticleY = viewH * 0.48f

        val boxes = listOf(
            Triple(101, ObjectCategory.CAR, "car") to ViewBox(80f, 900f, 260f, 1080f, true),
            Triple(102, ObjectCategory.CAR, "car") to ViewBox(320f, 920f, 520f, 1100f, true),
            Triple(103, ObjectCategory.BIKE, "motorcycle") to ViewBox(580f, 950f, 700f, 1150f, true),
            Triple(104, ObjectCategory.TRUCK, "truck") to ViewBox(740f, 780f, 1020f, 1120f, true),
            Triple(105, ObjectCategory.HUMAN, "person") to ViewBox(140f, 1200f, 240f, 1460f, true)
        )

        val links = boxes.mapNotNull { (meta, box) ->
            TrackingLineHelper.computeReticleToObjectCenterLink(
                trackId = meta.first,
                category = meta.second,
                rawLabel = meta.third,
                mappedBox = box,
                reticleCenterX = reticleX,
                reticleCenterY = reticleY,
                viewWidth = viewW,
                viewHeight = viewH
            )
        }

        assertEquals(5, links.size)
        val uniqueTargets = links.map { it.targetX to it.targetY }.toSet()
        assertEquals(5, uniqueTargets.size)
        links.forEachIndexed { idx, link ->
            assertEquals(reticleX, link.originX, 0.01f)
            assertEquals(reticleY, link.originY, 0.01f)
            val box = boxes[idx].second
            assertEquals((box.left + box.right) * 0.5f, link.targetX, 0.01f)
            assertEquals((box.top + box.bottom) * 0.5f, link.targetY, 0.01f)
        }
        assertEquals(TrackingLineColorKey.GREEN_CAR, links[0].colorKey)
        assertEquals(TrackingLineColorKey.BLUE_BIKE, links[2].colorKey)
        assertEquals(TrackingLineColorKey.ORANGE_TRUCK, links[3].colorKey)
        assertEquals(TrackingLineColorKey.PINK_PERSON, links[4].colorKey)
    }

    @Test
    fun tenSimultaneousObjectsAllReceiveDedicatedLinesWithNoCap() {
        val viewW = 2400f
        val viewH = 1080f
        val reticleX = viewW * 0.5f
        val reticleY = viewH * 0.48f

        val links = (1..10).mapNotNull { i ->
            val left = 60f + (i - 1) * 220f
            val box = ViewBox(left, 360f + (i % 3) * 140f, left + 140f, 520f + (i % 3) * 140f, true)
            TrackingLineHelper.computeReticleToObjectCenterLink(
                trackId = 200 + i,
                category = if (i % 2 == 0) ObjectCategory.CAR else ObjectCategory.HUMAN,
                rawLabel = if (i % 2 == 0) "car" else "person",
                mappedBox = box,
                reticleCenterX = reticleX,
                reticleCenterY = reticleY,
                viewWidth = viewW,
                viewHeight = viewH
            )
        }

        assertEquals(10, links.size)
        assertEquals(10, links.map { it.trackId }.toSet().size)
        assertEquals(10, links.map { it.targetX to it.targetY }.toSet().size)
        // Invisible objects never receive stray decorative lines
        val hidden = TrackingLineHelper.computeReticleToObjectCenterLink(
            trackId = 999,
            category = ObjectCategory.BUS,
            rawLabel = "bus",
            mappedBox = ViewBox(0f, 0f, 100f, 100f, isVisible = false),
            reticleCenterX = reticleX,
            reticleCenterY = reticleY,
            viewWidth = viewW,
            viewHeight = viewH
        )
        assertNull(hidden)
    }

    @Test
    fun numberedObjectLabelsAreStableAndMatchRequestedFormat() {
        val ids = listOf(42, 7, 15, 3, 21, 99, 7) // includes duplicate
        val nums = TrackingLineHelper.assignDisplayNumbers(ids)
        assertEquals(6, nums.size)
        assertEquals(1, nums[3])
        assertEquals(2, nums[7])
        assertEquals(3, nums[15])
        assertEquals(4, nums[21])
        assertEquals(5, nums[42])
        assertEquals(6, nums[99])

        assertEquals("1 CAR", TrackingLineHelper.formatNumberedLabel(1, "car", ObjectCategory.CAR))
        assertEquals("2 CAR", TrackingLineHelper.formatNumberedLabel(2, "car", ObjectCategory.CAR))
        assertEquals("3 BIKE", TrackingLineHelper.formatNumberedLabel(3, "motorcycle", ObjectCategory.BIKE))
        assertEquals("3 BIKE", TrackingLineHelper.formatNumberedLabel(3, "bicycle", ObjectCategory.BIKE))
        assertEquals("4 TRUCK", TrackingLineHelper.formatNumberedLabel(4, "truck", ObjectCategory.TRUCK))
        assertEquals("5 PERSON", TrackingLineHelper.formatNumberedLabel(5, "person", ObjectCategory.HUMAN))
        assertEquals("6 BUS", TrackingLineHelper.formatNumberedLabel(6, "bus", ObjectCategory.BUS))
        assertEquals("7 DOG", TrackingLineHelper.formatNumberedLabel(7, "dog", ObjectCategory.ANIMAL))
        assertEquals("8 LIGHT", TrackingLineHelper.formatNumberedLabel(8, "traffic light", ObjectCategory.TRAFFIC_SIGN))
    }

    @Test
    fun nightVisionEngineComputesSafeExposureAndHonestSoftwareLabels() {
        assertEquals(0, NightVisionEngine.recommendedExposureIndex(0..0, isLowLight = true))
        assertEquals(7, NightVisionEngine.recommendedExposureIndex(-10..10, isLowLight = true))
        assertEquals(4, NightVisionEngine.recommendedExposureIndex(-10..10, isLowLight = false))

        val darkOff = NightVisionEngine.buildState(
            enabled = false,
            meanLuminance = 40f,
            isLowLight = true,
            exposureBoostApplied = 0
        )
        assertTrue(darkOff.isLowLightDetected)
        assertTrue(darkOff.showSuggestion)
        assertEquals("LOW LIGHT", darkOff.modeLabel)
        assertEquals(0, darkOff.exposureBoostApplied)

        val darkOn = NightVisionEngine.buildState(
            enabled = true,
            meanLuminance = 40f,
            isLowLight = true,
            exposureBoostApplied = 7
        )
        assertTrue(darkOn.enabled)
        assertFalse(darkOn.showSuggestion)
        assertEquals("NV ON (SW)", darkOn.modeLabel)
        assertFalse(darkOn.modeLabel.contains("IR", ignoreCase = true))
        assertFalse(darkOn.modeLabel.contains("THERMAL", ignoreCase = true))
        assertEquals(7, darkOn.exposureBoostApplied)
    }

    @Test
    fun nightVisionLowLightSuggestionRespectsCooldown() {
        val t0 = 100_000L
        assertTrue(NightVisionEngine.shouldSuggestLowLight(isLowLight = true, nightVisionEnabled = false, nowMs = t0, lastSuggestedMs = 0L))
        assertFalse(NightVisionEngine.shouldSuggestLowLight(isLowLight = true, nightVisionEnabled = true, nowMs = t0, lastSuggestedMs = 0L))
        assertFalse(NightVisionEngine.shouldSuggestLowLight(isLowLight = false, nightVisionEnabled = false, nowMs = t0, lastSuggestedMs = 0L))
        assertFalse(
            NightVisionEngine.shouldSuggestLowLight(
                isLowLight = true,
                nightVisionEnabled = false,
                nowMs = t0 + NightVisionEngine.LOW_LIGHT_SUGGESTION_COOLDOWN_MS - 1L,
                lastSuggestedMs = t0
            )
        )
        assertTrue(
            NightVisionEngine.shouldSuggestLowLight(
                isLowLight = true,
                nightVisionEnabled = false,
                nowMs = t0 + NightVisionEngine.LOW_LIGHT_SUGGESTION_COOLDOWN_MS,
                lastSuggestedMs = t0
            )
        )
    }

    @Test
    fun jarvisHindiVoiceHelpersFormatSpeedLimitLowLightAndMultiObjectGreetings() {
        assertEquals(
            "सर, गति सीमा 40 किलोमीटर प्रति घंटा है।",
            VoiceAlertQueue.formatSpeedLimitAlert(40)
        )
        assertEquals(
            "सर, कम रोशनी का वातावरण है। नाइट विज़न उपलब्ध है।",
            VoiceAlertQueue.formatLowLightSuggestion()
        )
        assertEquals(
            "सर, सामने एक कार आ रहा है।",
            VoiceAlertQueue.formatDetectionGreeting(ObjectCategory.CAR, "car", count = 1, approaching = true)
        )
        assertEquals(
            "सर, सामने दो कारें आ रही हैं।",
            VoiceAlertQueue.formatDetectionGreeting(ObjectCategory.CAR, "car", count = 2, approaching = true)
        )
        assertEquals(
            "",
            VoiceAlertQueue.formatDetectionGreeting(ObjectCategory.CAR, "car", count = 0, approaching = false)
        )
    }

    @Test
    fun orientationLockModesExposeExpectedShortLabels() {
        assertEquals("AUTO", OrientationLockMode.AUTO.shortLabel)
        assertEquals("PORT", OrientationLockMode.PORTRAIT.shortLabel)
        assertEquals("LAND", OrientationLockMode.LANDSCAPE.shortLabel)
        assertEquals(3, OrientationLockMode.entries.size)
    }

    @Test
    fun speedLimitUnknownIsPreservedWhenNoSignDetected() {
        val detected = SpeedLimitSignDetector.detectFromOcrBlocks(
            blocks = emptyList(),
            timestampMs = 10_000L
        )
        assertNull(detected)
        val merged = SpeedLimitSignDetector.mergeWithPrevious(
            previous = com.visionai.smartcamera.domain.logic.SpeedLimitState(),
            detected = detected,
            nowMs = 10_000L
        )
        assertNotNull(merged)
        assertFalse(merged.isKnown)
        assertNull(merged.limitKmh)
    }
}
