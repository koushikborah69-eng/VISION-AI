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
        minConsecutiveHits: Int = DetectionVerifier.MIN_VERIFIED_FRAMES,
        minVerifiedConfidence: Float = DetectionVerifier.DEFAULT_BASE_CONFIDENCE,
        isLowLight: Boolean = false
    ): List<TrackedObject> {
        // Synchronize active tracks: if a track vanished, drop its record so returning objects can be announced anew
        val visibleIds = tracks.filter { !it.isCoasted }.mapTo(mutableSetOf()) { it.trackId }
        lastTrackAnnouncedAtMs.entries.removeIf { (id, _) -> id !in visibleIds }

        if (tracks.isEmpty()) return emptyList()
        if (nowMs - lastGlobalAnnouncementAtMs < cooldownMs) return emptyList()

        val stableTracks = DetectionVerifier.filterVerifiedTracks(
            tracks = tracks,
            baseThreshold = minVerifiedConfidence,
            isLowLight = isLowLight,
            minConsecutiveHits = minConsecutiveHits
        )
        if (stableTracks.isEmpty()) return emptyList()

        val signature = stableTracks
            .groupingBy { "${it.category.name}:${it.label.lowercase()}" }
            .eachCount()
            .entries
            .sortedBy { it.key }
            .joinToString("|") { "${it.key}:${it.value}" }

        val perCategoryCooldownMs = maxOf(cooldownMs, 10_000L)
        val newTracks = stableTracks.filter { track ->
            val alreadyAnnouncedWhileVisible = lastTrackAnnouncedAtMs.containsKey(track.trackId)
            val catKey = "${track.category.name}:${track.label.lowercase()}"
            val lastCatTime = lastCategorySignatureAtMs[catKey] ?: 0L
            val categoryReady = nowMs - lastCatTime >= perCategoryCooldownMs
            !alreadyAnnouncedWhileVisible && (categoryReady || signature != lastSceneSignature)
        }

        if (newTracks.isEmpty()) return emptyList()

        lastGlobalAnnouncementAtMs = nowMs
        lastSceneSignature = signature
        for (track in newTracks) {
            lastTrackAnnouncedAtMs[track.trackId] = nowMs
            lastCategorySignatureAtMs["${track.category.name}:${track.label.lowercase()}"] = nowMs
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
