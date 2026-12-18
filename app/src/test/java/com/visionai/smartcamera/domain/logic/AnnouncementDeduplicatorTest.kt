package com.visionai.smartcamera.domain.logic

import com.visionai.smartcamera.domain.model.NormalizedBox
import com.visionai.smartcamera.domain.model.ObjectCategory
import com.visionai.smartcamera.domain.model.TrackedObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnnouncementDeduplicatorTest {

    @Test
    fun `deduplicator suppresses repeated announcements within cooldown window`() {
        val deduplicator = AnnouncementDeduplicator()
        val track = TrackedObject(
            trackId = 1,
            label = "person",
            category = ObjectCategory.HUMAN,
            confidence = 0.90f,
            boundingBox = NormalizedBox(0.2f, 0.2f, 0.5f, 0.8f),
            firstSeenMs = 1_000L,
            lastSeenMs = 1_200L,
            consecutiveHits = 3
        )

        val first = deduplicator.filterForAnnouncement(listOf(track), nowMs = 10_000L, cooldownMs = 8_000L)
        assertEquals(1, first.size)

        val immediateRepeat = deduplicator.filterForAnnouncement(listOf(track), nowMs = 12_000L, cooldownMs = 8_000L)
        assertTrue(immediateRepeat.isEmpty())

        val sameTrackAfterCooldown = deduplicator.filterForAnnouncement(listOf(track), nowMs = 19_000L, cooldownMs = 8_000L)
        assertTrue(sameTrackAfterCooldown.isEmpty())
    }
}
