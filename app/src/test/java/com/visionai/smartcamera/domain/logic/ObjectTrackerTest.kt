package com.visionai.smartcamera.domain.logic

import com.visionai.smartcamera.domain.model.DetectedObject
import com.visionai.smartcamera.domain.model.NormalizedBox
import com.visionai.smartcamera.domain.model.ObjectCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ObjectTrackerTest {

    @Test
    fun `tracker preserves trackId across overlapping frames and increments hits`() {
        val tracker = ObjectTracker(iouMatchThreshold = 0.3f, maxMissedFrames = 2)

        val frame1 = listOf(
            DetectedObject("car", ObjectCategory.CAR, 0.88f, NormalizedBox(0.2f, 0.3f, 0.5f, 0.6f), 1000L)
        )
        val tracks1 = tracker.update(frame1, 1000L)
        assertEquals(1, tracks1.size)
        val id1 = tracks1[0].trackId

        val frame2 = listOf(
            DetectedObject("car", ObjectCategory.CAR, 0.91f, NormalizedBox(0.22f, 0.31f, 0.52f, 0.61f), 1200L)
        )
        val tracks2 = tracker.update(frame2, 1200L)
        assertEquals(1, tracks2.size)
        assertEquals(id1, tracks2[0].trackId)
        assertEquals(2, tracks2[0].consecutiveHits)
    }

    @Test
    fun `tracker assigns new trackId after object disappears beyond maxMissedFrames`() {
        val tracker = ObjectTracker(iouMatchThreshold = 0.3f, maxMissedFrames = 1)
        val car = DetectedObject("car", ObjectCategory.CAR, 0.88f, NormalizedBox(0.2f, 0.3f, 0.5f, 0.6f), 1000L)

        val firstId = tracker.update(listOf(car), 1000L).first().trackId
        tracker.update(emptyList(), 1200L) // missed 1
        tracker.update(emptyList(), 1400L) // missed 2 -> evicted

        val newId = tracker.update(listOf(car.copy(timestampMs = 1600L)), 1600L).first().trackId
        assertNotEquals(firstId, newId)
    }
}
