package com.visionai.smartcamera.domain.logic

import com.visionai.smartcamera.domain.model.ObjectCategory
import com.visionai.smartcamera.domain.model.TrackedObject

class AnnouncementDeduplicator {
    private val lastTrackAnnouncedAtMs = mutableMapOf<Int, Long>()
    private val lastCategorySignatureAtMs = mutableMapOf<String, Long>()
    private var lastGlobalAnnouncementAtMs: Long = 0L
    private var lastSceneSignature: String = ""

    @Synchronized
    fun filterForAnnouncement(
        tracks: List<TrackedObject>,
        nowMs: Long,
        cooldownMs: Long,
        minConsecutiveHits: Int = 2
    ): List<TrackedObject> {
        if (tracks.isEmpty()) return emptyList()
        if (nowMs - lastGlobalAnnouncementAtMs < cooldownMs) return emptyList()

        val stableTracks = tracks.filter { it.consecutiveHits >= minConsecutiveHits }
        if (stableTracks.isEmpty()) return emptyList()

        val signature = stableTracks
            .groupingBy { it.category }
            .eachCount()
            .entries
            .sortedBy { it.key.name }
            .joinToString("|") { "${it.key.name}:${it.value}" }

        val perCategoryCooldownMs = maxOf(cooldownMs, 10_000L)
        val newTracks = stableTracks.filter { track ->
            val lastTrackTime = lastTrackAnnouncedAtMs[track.trackId] ?: 0L
            val lastCatTime = lastCategorySignatureAtMs[track.category.name] ?: 0L
            val trackIsFresh = lastTrackTime == 0L || (nowMs - lastTrackTime >= perCategoryCooldownMs * 2)
            val categoryReady = nowMs - lastCatTime >= perCategoryCooldownMs
            trackIsFresh && (categoryReady || signature != lastSceneSignature)
        }

        if (newTracks.isEmpty()) return emptyList()

        lastGlobalAnnouncementAtMs = nowMs
        lastSceneSignature = signature
        for (track in newTracks) {
            lastTrackAnnouncedAtMs[track.trackId] = nowMs
            lastCategorySignatureAtMs[track.category.name] = nowMs
        }
        pruneExpired(nowMs, perCategoryCooldownMs * 4)
        return newTracks
    }

    @Synchronized
    fun reset() {
        lastTrackAnnouncedAtMs.clear()
        lastCategorySignatureAtMs.clear()
        lastGlobalAnnouncementAtMs = 0L
        lastSceneSignature = ""
    }

    private fun pruneExpired(nowMs: Long, ttlMs: Long) {
        lastTrackAnnouncedAtMs.entries.removeIf { nowMs - it.value > ttlMs }
        lastCategorySignatureAtMs.entries.removeIf { nowMs - it.value > ttlMs }
    }
}
