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
        val lastDistanceMeters: Float?,
        val hadUrgentHazard: Boolean = false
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
        isLowLight: Boolean = false,
        activeSpeedLimitKmh: Int? = null
    ): VoiceAlertItem? {
        val visibleIds = tracks.filter { !it.isCoasted }.mapTo(mutableSetOf()) { it.trackId }
        syncVisibleTracks(visibleIds)

        val telemetryById = telemetries.associateBy { it.trackId }
        val candidates = mutableListOf<Triple<Int, Int, VoiceAlertItem>>() // (score, trackId, item)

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
            val speedKmh = if (tel?.isSpeedAvailable == true) tel.estimatedSpeedKmh else null
            val isOverspeed = cat.isVehicle &&
                SpeedLimitSignDetector.isSpeedExceeded(speedKmh, tel?.isSpeedAvailable == true, activeSpeedLimitKmh)
            val isNearCollision = (cat.isVehicle || cat == ObjectCategory.HUMAN) &&
                ((distM != null && distM <= 12f) ||
                    (track.boundingBox.centerX in 0.30f..0.70f && track.boundingBox.height > 0.28f))
            val isUrgent = isOverspeed || isNearCollision

            // Never repeat the exact same tracked object continuously while visible.
            // Re-announce only if:
            //   (a) a NEW urgent collision/overspeed hazard escalated, OR
            //   (b) >= 25s elapsed AND the object approached >= 5m closer.
            val previousTrackRecord = announcedTracksById[track.trackId]
            if (previousTrackRecord != null) {
                val newlyEscalated = isUrgent && !previousTrackRecord.hadUrgentHazard
                val elapsedSinceTrack = nowMs - previousTrackRecord.lastSpokenMs
                val movedSignificantlyCloser = previousTrackRecord.lastDistanceMeters != null &&
                    distM != null &&
                    (previousTrackRecord.lastDistanceMeters - distM) >= APPROACH_REALERT_METERS
                if (!newlyEscalated && (elapsedSinceTrack < SAME_TRACK_REALERT_MS || !movedSignificantlyCloser)) {
                    continue
                }
            }

            val key = "${cat.name}:${track.label.lowercase()}:${directionKey(track.boundingBox.centerX)}"
            val lastMs = lastSpokenByClass[key]
            val cooldownMs = cooldowns.cooldownMsFor(cat)
            if (!isUrgent && lastMs != null && (nowMs - lastMs) < cooldownMs) continue

            val isAlertableCategory = cat.isVehicle ||
                cat == ObjectCategory.HUMAN ||
                cat == ObjectCategory.TRAFFIC_SIGN ||
                cat == ObjectCategory.ANIMAL
            if (!isUrgent && !isAlertableCategory) {
                continue
            }

            val priority = if (isUrgent) AlertPriority.URGENT_ROAD else AlertPriority.NORMAL_SCENE
            val hindiMsg = formatHindiAlert(
                track = track,
                distanceMeters = distM,
                speedKmh = speedKmh,
                speedLimitKmh = activeSpeedLimitKmh,
                isCollisionRisk = isNearCollision,
                isOverspeed = isOverspeed
            )
            val score = when {
                isNearCollision -> 200
                isOverspeed -> 180
                isUrgent -> 120
                else -> 20
            } + (distM?.let { (60f - it).coerceAtLeast(0f).toInt() } ?: 10)

            candidates += Triple(
                score,
                track.trackId,
                VoiceAlertItem(
                    id = "${track.trackId}_$nowMs",
                    categoryKey = key,
                    hindiText = hindiMsg,
                    priority = priority,
                    timestampMs = nowMs
                )
            )
        }

        val best = candidates.maxByOrNull { it.first } ?: return null
        val (_, bestTrackId, bestItem) = best
        if (bestItem.priority == AlertPriority.URGENT_ROAD && lastGlobalUrgentMs > 0L && (nowMs - lastGlobalUrgentMs) < 2500L) {
            return null
        }

        val bestDist = telemetryById[bestTrackId]?.estimatedDistanceMeters
        announcedTracksById[bestTrackId] = AnnouncedTrackRecord(
            trackId = bestTrackId,
            lastSpokenMs = nowMs,
            lastDistanceMeters = bestDist,
            hadUrgentHazard = bestItem.priority == AlertPriority.URGENT_ROAD
        )
        lastSpokenByClass[bestItem.categoryKey] = nowMs
        if (bestItem.priority == AlertPriority.URGENT_ROAD) {
            lastGlobalUrgentMs = nowMs
        }
        return bestItem
    }

    /**
     * Deep JARVIS Devanagari Hindi spoken alert text for Android TextToSpeech(Locale("hi", "IN")).
     * Includes only REAL, available values (never fabricates distance, speed, or speed limit).
     *
     * Example:
     * "सर, सामने एक कार है, लगभग 25 मीटर दूर है।"
     */
    fun formatHindiAlert(
        track: TrackedObject,
        distanceMeters: Float?,
        speedKmh: Float?,
        speedLimitKmh: Int? = null,
        isCollisionRisk: Boolean = false,
        isOverspeed: Boolean = false
    ): String {
        val dir = when {
            track.boundingBox.centerX < 0.34f -> "बाईं तरफ"
            track.boundingBox.centerX > 0.66f -> "दाईं तरफ"
            else -> "सामने"
        }
        val noun = DetectionVerifier.hindiNounForLabel(track.category, track.label)
        val sentences = mutableListOf<String>()

        when {
            isCollisionRisk -> {
                sentences += if (distanceMeters != null) {
                    "सावधान सर! $dir $noun बहुत नज़दीक है, लगभग ${distanceMeters.roundToInt()} मीटर दूर है।"
                } else {
                    "सावधान सर! $dir $noun बहुत नज़दीक है।"
                }
            }
            isOverspeed && speedKmh != null && speedLimitKmh != null -> {
                sentences += "चेतावनी सर! $dir $noun की अनुमानित गति ${speedKmh.roundToInt()} किलोमीटर प्रति घंटा है, जो गति सीमा $speedLimitKmh से अधिक है।"
                if (distanceMeters != null) {
                    sentences += "लगभग ${distanceMeters.roundToInt()} मीटर दूर है।"
                }
                return sentences.joinToString(" ")
            }
            else -> {
                sentences += if (distanceMeters != null) {
                    "सर, $dir एक $noun है, लगभग ${distanceMeters.roundToInt()} मीटर दूर है।"
                } else {
                    "सर, $dir एक $noun है।"
                }
            }
        }

        // Only announce movement speed for road vehicles — never pedestrians.
        if (speedKmh != null && speedKmh >= 0f && track.category.isVehicle) {
            if (speedKmh < 1.8f) {
                sentences += "अनुमानित गति 0 किलोमीटर प्रति घंटा।"
            } else {
                sentences += "अनुमानित गति ${speedKmh.roundToInt()} किलोमीटर प्रति घंटा।"
            }
        }
        if (speedLimitKmh != null && track.category.isVehicle) {
            sentences += "सड़क की गति सीमा $speedLimitKmh किलोमीटर प्रति घंटा है।"
        }
        return sentences.joinToString(" ")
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

        fun formatSpeedLimitAlert(limitKmh: Int): String {
            return "सर, गति सीमा $limitKmh किलोमीटर प्रति घंटा है।"
        }

        fun formatLowLightSuggestion(): String {
            return "सर, कम रोशनी का वातावरण है। नाइट विज़न उपलब्ध है।"
        }

        fun formatDetectionGreeting(category: ObjectCategory, rawLabel: String, count: Int, approaching: Boolean): String {
            if (count <= 0) return ""
            val noun = DetectionVerifier.hindiNounForLabel(category, rawLabel)
            if (count == 1) {
                return if (approaching) {
                    "सर, सामने एक $noun आ रहा है।"
                } else {
                    "सर, सामने एक $noun डिटेक्ट हुआ है।"
                }
            }
            val countWord = when (count) {
                2 -> "दो"
                3 -> "तीन"
                4 -> "चार"
                5 -> "पाँच"
                else -> count.toString()
            }
            return if (approaching) {
                "सर, सामने $countWord ${category.hindiPlural} आ रही हैं।"
            } else {
                "सर, सामने $countWord ${category.hindiPlural} डिटेक्ट हुई हैं।"
            }
        }
    }
}
