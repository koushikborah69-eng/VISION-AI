package com.visionai.smartcamera

import com.visionai.smartcamera.data.memory.MemoryBackupCodec
import com.visionai.smartcamera.data.memory.StorageUsageInfo
import com.visionai.smartcamera.data.memory.VisualMemoryRecord
import com.visionai.smartcamera.domain.logic.MemoryEventRecorder
import com.visionai.smartcamera.domain.logic.MemoryQueryEngine
import com.visionai.smartcamera.domain.logic.MemoryTimePeriod
import com.visionai.smartcamera.domain.model.NormalizedBox
import com.visionai.smartcamera.domain.model.ObjectCategory
import com.visionai.smartcamera.domain.model.TrackedObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64
import java.util.Calendar
import java.util.TimeZone

class VisualMemorySystemTest {

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

    private fun epochAt(year: Int, monthZeroBased: Int, day: Int, hour: Int, minute: Int = 0): Long {
        return Calendar.getInstance(utc).apply {
            set(year, monthZeroBased, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun track(
        id: Int,
        label: String,
        category: ObjectCategory,
        confidence: Float,
        hits: Int,
        nowMs: Long
    ) = TrackedObject(
        trackId = id,
        label = label,
        category = category,
        confidence = confidence,
        boundingBox = NormalizedBox(0.1f, 0.1f, 0.4f, 0.4f),
        firstSeenMs = nowMs - 500L,
        lastSeenMs = nowMs,
        consecutiveHits = hits
    )

    private fun record(
        id: Long,
        objectName: String,
        category: ObjectCategory,
        count: Int,
        timestampMs: Long,
        confidence: Float = 0.8f,
        imagePath: String? = "/private/mem_$id.jpg",
        thumbPath: String? = "/private/mem_${id}_thumb.jpg",
        sessionId: String = "sess_a"
    ) = VisualMemoryRecord(
        id = id,
        objectName = objectName,
        category = category.name,
        confidence = confidence,
        objectCount = count,
        timestampMs = timestampMs,
        sessionId = sessionId,
        sessionLabel = "Test Session",
        imagePath = imagePath,
        thumbnailPath = thumbPath,
        voiceAnnouncement = "Sir, $objectName detect hua.",
        sourceMode = "CAMERA"
    )

    @Test
    fun recorderSkipsLowConfidenceAndSingleLowHitFrame() {
        val recorder = MemoryEventRecorder()
        val low = listOf(track(1, "car", ObjectCategory.CAR, confidence = 0.30f, hits = 5, nowMs = 1000L))
        assertTrue(recorder.evaluate(low, timestampMs = 1000L).isEmpty())

        val unstable = listOf(track(2, "car", ObjectCategory.CAR, confidence = 0.50f, hits = 1, nowMs = 2000L))
        assertTrue(recorder.evaluate(unstable, timestampMs = 2000L).isEmpty())

        val confirmed = listOf(track(2, "car", ObjectCategory.CAR, confidence = 0.50f, hits = 2, nowMs = 3000L))
        val events = recorder.evaluate(confirmed, timestampMs = 3000L)
        assertEquals(1, events.size)
        assertEquals("car", events.first().objectName)
        assertEquals(1, events.first().objectCount)
    }

    @Test
    fun recorderSavesHighConfidenceInstantlyAndSuppressesDuplicates() {
        val recorder = MemoryEventRecorder()
        val singleCar = listOf(track(1, "car", ObjectCategory.CAR, confidence = 0.82f, hits = 1, nowMs = 10_000L))
        assertEquals(1, recorder.evaluate(singleCar, 10_000L).size)

        // Same count within 15s cooldown should be suppressed
        assertTrue(recorder.evaluate(singleCar, 18_000L).isEmpty())

        // Count change after 5s should trigger save
        val twoCars = listOf(
            track(1, "car", ObjectCategory.CAR, confidence = 0.82f, hits = 2, nowMs = 16_000L),
            track(2, "car", ObjectCategory.CAR, confidence = 0.78f, hits = 2, nowMs = 16_000L)
        )
        val changed = recorder.evaluate(twoCars, 16_000L)
        assertEquals(1, changed.size)
        assertEquals(2, changed.first().objectCount)

        // After 15s cooldown same count saves again
        val later = recorder.evaluate(twoCars, 32_000L)
        assertEquals(1, later.size)
        assertEquals(2, later.first().objectCount)

        // Reset clears cooldown history
        recorder.reset()
        assertEquals(1, recorder.evaluate(singleCar, 33_000L).size)
    }

    @Test
    fun queryEngineHandlesAllSixHindiQueriesAndReturnsAllMatchingImages() {
        val nowMs = epochAt(2026, Calendar.DECEMBER, 19, 14, 0)
        val records = listOf(
            record(1, "person", ObjectCategory.HUMAN, 2, epochAt(2026, Calendar.DECEMBER, 19, 9, 0)),
            record(2, "car", ObjectCategory.CAR, 1, epochAt(2026, Calendar.DECEMBER, 19, 11, 0)),
            record(3, "car", ObjectCategory.CAR, 3, epochAt(2026, Calendar.DECEMBER, 18, 16, 0)),
            record(4, "dog", ObjectCategory.ANIMAL, 1, epochAt(2026, Calendar.DECEMBER, 18, 10, 0), imagePath = null, thumbPath = null),
            record(5, "person", ObjectCategory.HUMAN, 4, epochAt(2026, Calendar.DECEMBER, 15, 13, 0)),
            record(6, "car", ObjectCategory.CAR, 2, epochAt(2026, Calendar.DECEMBER, 5, 8, 0)),
            record(7, "bus", ObjectCategory.BUS, 1, epochAt(2026, Calendar.OCTOBER, 20, 12, 0))
        )

        // 1. आज कैमरे ने क्या-क्या देखा?
        val q1 = MemoryQueryEngine.execute("आज कैमरे ने क्या-क्या देखा?", records, nowMs, utc)
        assertEquals(MemoryTimePeriod.TODAY, q1.query.period)
        assertEquals(2, q1.matchedRecords.size)
        assertEquals(3, q1.totalObjectCount)
        assertEquals(2, q1.matchedImageRecords.size)

        // 2. कल कौन-कौन सी चीजें पहचानी थीं?
        val q2 = MemoryQueryEngine.execute("कल कौन-कौन सी चीजें पहचानी थीं?", records, nowMs, utc)
        assertEquals(MemoryTimePeriod.YESTERDAY, q2.query.period)
        assertEquals(2, q2.matchedRecords.size)
        assertEquals(4, q2.totalObjectCount)
        assertEquals(1, q2.matchedImageRecords.size)

        // 3. पिछले सप्ताह कितने लोग दिखाई दिए?
        val q3 = MemoryQueryEngine.execute("पिछले सप्ताह कितने लोग दिखाई दिए?", records, nowMs, utc)
        assertEquals(MemoryTimePeriod.LAST_WEEK, q3.query.period)
        assertEquals("person", q3.query.objectLabelFilter)
        assertEquals(6, q3.totalObjectCount)
        assertEquals(2, q3.matchedImageRecords.size)

        // 4. मैंने पहले कितनी कारें देखी थीं? (MUST return ALL 3 car images!)
        val q4 = MemoryQueryEngine.execute("मैंने पहले कितनी कारें देखी थीं?", records, nowMs, utc)
        assertEquals(MemoryTimePeriod.ALL, q4.query.period)
        assertEquals("car", q4.query.objectLabelFilter)
        assertEquals(6, q4.totalObjectCount)
        assertEquals(3, q4.matchedImageRecords.size)
        // Default newest first
        assertEquals(listOf(2L, 3L, 6L), q4.matchedImageRecords.map { it.id })

        // 5. मुझे आज की सभी तस्वीरें दिखाओ।
        val q5 = MemoryQueryEngine.execute("मुझे आज की सभी तस्वीरें दिखाओ।", records, nowMs, utc)
        assertTrue(q5.query.imagesOnly)
        assertEquals(2, q5.matchedImageRecords.size)

        // 6. पिछले महीने की पूरी डिटेक्शन हिस्ट्री दिखाओ।
        val q6 = MemoryQueryEngine.execute("पिछले महीने की पूरी डिटेक्शन हिस्ट्री दिखाओ।", records, nowMs, utc)
        assertEquals(MemoryTimePeriod.LAST_MONTH, q6.query.period)
        assertEquals(6, q6.matchedRecords.size) // excludes Oct 20 record #7
    }

    @Test
    fun queryEngineReturnsTruthfulEmptyMessageAndSupportsOldestSort() {
        val nowMs = epochAt(2026, Calendar.DECEMBER, 19, 14, 0)
        val emptyHindi = MemoryQueryEngine.execute("आज कैमरे ने क्या-क्या देखा?", emptyList(), nowMs, utc)
        assertEquals(0, emptyHindi.matchedRecords.size)
        assertTrue(emptyHindi.answerText.contains("नहीं"))

        val emptyEnglish = MemoryQueryEngine.execute("how many cars today", emptyList(), nowMs, utc)
        assertEquals(0, emptyEnglish.matchedRecords.size)
        assertTrue(emptyEnglish.answerText.lowercase().contains("nahi"))

        val records = listOf(
            record(10, "car", ObjectCategory.CAR, 1, epochAt(2026, Calendar.DECEMBER, 19, 9, 0)),
            record(20, "car", ObjectCategory.CAR, 1, epochAt(2026, Calendar.DECEMBER, 19, 12, 0))
        )
        val oldest = MemoryQueryEngine.execute("oldest car images", records, nowMs, utc)
        assertEquals(listOf(10L, 20L), oldest.matchedImageRecords.map { it.id })
    }

    @Test
    fun isMemoryVoiceQueryMatchesHindiAndHinglishMemoryPrompts() {
        assertTrue(MemoryQueryEngine.isMemoryVoiceQuery("आज कैमरे ने क्या देखा?"))
        assertTrue(MemoryQueryEngine.isMemoryVoiceQuery("पिछले महीने की हिस्ट्री दिखाओ"))
        assertTrue(MemoryQueryEngine.isMemoryVoiceQuery("show visual memory"))
        assertTrue(MemoryQueryEngine.isMemoryVoiceQuery("maine kitni car dekhi"))
        assertFalse(MemoryQueryEngine.isMemoryVoiceQuery("take a photo"))
        assertFalse(MemoryQueryEngine.isMemoryVoiceQuery("flash on"))
    }

    @Test
    fun backupCodecRoundTripsAndDedupKeyMatchesUniquely() {
        val recs = listOf(
            record(1, "car", ObjectCategory.CAR, 2, 1_700_000_000_000L, imagePath = null, thumbPath = null),
            record(2, "person", ObjectCategory.HUMAN, 1, 1_700_000_005_000L, imagePath = null, thumbPath = null)
        )
        val payload = MemoryBackupCodec.buildPayload(
            records = recs,
            nowMs = 1_700_000_010_000L,
            includeImages = true,
            encodeBytes = { bytes -> Base64.getEncoder().encodeToString(bytes) }
        )
        val encoded = MemoryBackupCodec.encode(payload)
        val decoded = MemoryBackupCodec.decode(encoded)

        assertEquals(2, decoded.recordCount)
        assertEquals(2, decoded.entries.size)
        assertEquals("car", decoded.entries[0].objectName)
        assertEquals("person", decoded.entries[1].objectName)

        val keyA = MemoryBackupCodec.dedupKey(100L, "Car", "sess_1", 2)
        val keyB = MemoryBackupCodec.dedupKey(100L, " car ", "sess_1", 2)
        val keyC = MemoryBackupCodec.dedupKey(100L, "car", "sess_1", 3)
        assertEquals(keyA, keyB)
        assertNotEquals(keyA, keyC)
    }

    @Test
    fun storageUsageFormattingHandlesBytesKbAndMb() {
        assertEquals("512 B", StorageUsageInfo.formatBytes(512L))
        assertEquals("2.0 KB", StorageUsageInfo.formatBytes(2048L))
        assertEquals("1.50 MB", StorageUsageInfo.formatBytes((1.5 * 1024 * 1024).toLong()))
    }
}
