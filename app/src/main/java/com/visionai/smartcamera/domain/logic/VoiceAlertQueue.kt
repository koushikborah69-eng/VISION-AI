package com.visionai.smartcamera.domain.logic

import com.visionai.smartcamera.domain.model.ObjectCategory
import com.visionai.smartcamera.domain.model.TrackedObject
import com.visionai.smartcamera.domain.model.VehicleTelemetry
import kotlin.math.roundToInt

enum class AlertPriority(val rank: Int) {
    LOW_OCR(0),
    NORMAL_SCENE(1),
    URGENT_ROAD(2)
}

data class VoiceAlertItem(
    val id: String,
    val categoryKey: String,
    val hindiText: String,
    val priority: AlertPriority,
    val timestampMs: Long
)

data class PerClassCooldowns(
    val vehicleCooldownSec: Int = 6,
    val pedestrianCooldownSec: Int = 5,
    val signCooldownSec: Int = 12,
    val generalCooldownSec: Int = 10
) {
    fun cooldownMsFor(category: ObjectCategory): Long = when {
        category.isVehicle -> vehicleCooldownSec.coerceIn(2, 60) * 1000L
        category == ObjectCategory.HUMAN -> pedestrianCooldownSec.coerceIn(2, 60) * 1000L
        category == ObjectCategory.TRAFFIC_SIGN -> signCooldownSec.coerceIn(3, 90) * 1000L
        else -> generalCooldownSec.coerceIn(3, 90) * 1000L
    }
}

/**
 * Priority-aware Hindi road-alert queue with per-class cooldowns so urgent near-road
 * warnings interrupt normal OCR or ambient scene announcements without spamming.
 */
class VoiceAlertQueue {
    private data class AnnouncedTrackRecord(
        val trackId: Int,
        val lastSpokenMs: Long,
        val lastDistanceMeters: Float?
    )

    private val lastSpokenByClass = mutableMapOf<String, Long>()
    private val announcedTracksById = mutableMapOf<Int, AnnouncedTrackRecord>()
    private var lastGlobalUrgentMs: Long = 0L

    /**
     * Synchronizes tracked announcements with the current visible frame IDs so
     * disappeared objects are pruned and cannot trigger stale repeat alerts.
     */
    @Synchronized
    fun syncVisibleTracks(visibleTrackIds: Set<Int>) {
        announcedTracksById.entries.removeIf { (trackId, _) -> trackId !in visibleTrackIds }
    }

    @Synchronized
    fun buildNextRoadAlert(
        tracks: List<TrackedObject>,
        telemetries: List<VehicleTelemetry>,
        cooldowns: PerClassCooldowns,
        nowMs: Long,
        minVerifiedConfidence: Float = DetectionVerifier.DEFAULT_BASE_CONFIDENCE,
        minConsecutiveHits: Int = DetectionVerifier.MIN_VERIFIED_FRAMES,
        isLowLight: Boolean = false
    ): VoiceAlertItem? {
        val visibleIds = tracks.filter { !it.isCoasted }.mapTo(mutableSetOf()) { it.trackId }
        syncVisibleTracks(visibleIds)

        val telemetryById = telemetries.associateBy { it.trackId }
        val candidates = mutableListOf<Pair<Int, VoiceAlertItem>>()

        for (track in tracks) {
            if (!DetectionVerifier.isTrackVerified(
                    track = track,
                    baseThreshold = minVerifiedConfidence,
                    isLowLight = isLowLight,
                    minConsecutiveHits = minConsecutiveHits
                )
            ) {
                continue
            }

            val cat = track.category
            val tel = telemetryById[track.trackId]
            val distM = tel?.estimatedDistanceMeters
            val speedKmh = tel?.estimatedSpeedKmh

            // Never repeat the exact same tracked object continuously while visible.
            // Allow an urgent re-alert only after >= 25s AND if it moved >= 5m closer.
            val previousTrackRecord = announcedTracksById[track.trackId]
            if (previousTrackRecord != null) {
                val elapsedSinceTrack = nowMs - previousTrackRecord.lastSpokenMs
                val movedSignificantlyCloser = previousTrackRecord.lastDistanceMeters != null &&
                    distM != null &&
                    (previousTrackRecord.lastDistanceMeters - distM) >= APPROACH_REALERT_METERS
                if (elapsedSinceTrack < SAME_TRACK_REALERT_MS || !movedSignificantlyCloser) {
                    continue
                }
            }

            val key = "${cat.name}:${track.label.lowercase()}:${directionKey(track.boundingBox.centerX)}"
            val lastMs = lastSpokenByClass[key]
            val cooldownMs = cooldowns.cooldownMsFor(cat)
            if (lastMs != null && (nowMs - lastMs) < cooldownMs) continue

            val isNear = distM != null && distM <= 18f
            val isUrgent = (cat.isVehicle || cat == ObjectCategory.HUMAN) &&
                (isNear || (track.boundingBox.centerX in 0.30f..0.70f && track.boundingBox.height > 0.25f))

            val isAlertableCategory = cat.isVehicle ||
                cat == ObjectCategory.HUMAN ||
                cat == ObjectCategory.TRAFFIC_SIGN ||
                cat == ObjectCategory.ANIMAL
            if (!isUrgent && !isAlertableCategory) {
                continue
            }

            val priority = if (isUrgent) AlertPriority.URGENT_ROAD else AlertPriority.NORMAL_SCENE
            val hindiMsg = formatHindiAlert(track, distM, speedKmh)
            val score = (if (isUrgent) 100 else 20) + (distM?.let { (40f - it).coerceAtLeast(0f).toInt() } ?: 10)
            candidates += score to VoiceAlertItem(
                id = "${track.trackId}_$nowMs",
                categoryKey = key,
                hindiText = hindiMsg,
                priority = priority,
                timestampMs = nowMs
            )
        }

        val best = candidates.maxByOrNull { it.first }?.second ?: return null
        if (best.priority == AlertPriority.URGENT_ROAD && lastGlobalUrgentMs > 0L && (nowMs - lastGlobalUrgentMs) < 2500L) {
            return null
        }

        val bestTrackId = best.id.substringBefore('_').toIntOrNull()
        val bestDist = bestTrackId?.let { telemetryById[it]?.estimatedDistanceMeters }
        if (bestTrackId != null) {
            announcedTracksById[bestTrackId] = AnnouncedTrackRecord(
                trackId = bestTrackId,
                lastSpokenMs = nowMs,
                lastDistanceMeters = bestDist
            )
        }
        lastSpokenByClass[best.categoryKey] = nowMs
        if (best.priority == AlertPriority.URGENT_ROAD) {
            lastGlobalUrgentMs = nowMs
        }
        return best
    }

    /**
     * Strict Devanagari Hindi spoken alert text for Android TextToSpeech(Locale("hi", "IN")).
     */
    fun formatHindiAlert(
        track: TrackedObject,
        distanceMeters: Float?,
        speedKmh: Float?
    ): String {
        val dir = when {
            track.boundingBox.centerX < 0.34f -> "बाईं तरफ"
            track.boundingBox.centerX > 0.66f -> "दाईं तरफ"
            else -> "आगे"
        }
        val noun = DetectionVerifier.hindiNounForLabel(track.category, track.label)
        if (distanceMeters == null && speedKmh == null && track.boundingBox.centerX in 0.34f..0.66f) {
            return "सामने एक $noun दिखाई दे रहा है।"
        }
        val distPart = distanceMeters?.let { " ${it.roundToInt()} मीटर पर" }.orEmpty()
        val spdPart = if (speedKmh != null && speedKmh >= 2f && track.category.isVehicle) {
            ", गति ${speedKmh.roundToInt()} किलोमीटर प्रति घंटा"
        } else {
            ""
        }
        return "$dir$distPart $noun है$spdPart।"
    }

    private fun directionKey(centerX: Float): String = when {
        centerX < 0.34f -> "L"
        centerX > 0.66f -> "R"
        else -> "C"
    }

    @Synchronized
    fun reset() {
        lastSpokenByClass.clear()
        announcedTracksById.clear()
        lastGlobalUrgentMs = 0L
    }

    companion object {
        const val SAME_TRACK_REALERT_MS = 25_000L
        const val APPROACH_REALERT_METERS = 5.0f
    }
}
