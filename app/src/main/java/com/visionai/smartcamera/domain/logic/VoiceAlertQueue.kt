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
    private val lastSpokenByClass = mutableMapOf<String, Long>()
    private var lastGlobalUrgentMs: Long = 0L

    @Synchronized
    fun buildNextRoadAlert(
        tracks: List<TrackedObject>,
        telemetries: List<VehicleTelemetry>,
        cooldowns: PerClassCooldowns,
        nowMs: Long
    ): VoiceAlertItem? {
        val telemetryById = telemetries.associateBy { it.trackId }
        val candidates = mutableListOf<Pair<Int, VoiceAlertItem>>()

        for (track in tracks) {
            if (track.isCoasted) continue
            val cat = track.category
            val key = "${cat.name}:${directionKey(track.boundingBox.centerX)}"
            val lastMs = lastSpokenByClass[key]
            val cooldownMs = cooldowns.cooldownMsFor(cat)
            if (lastMs != null && (nowMs - lastMs) < cooldownMs) continue

            val tel = telemetryById[track.trackId]
            val distM = tel?.estimatedDistanceMeters
            val speedKmh = tel?.estimatedSpeedKmh
            val isNear = distM != null && distM <= 18f
            val isUrgent = (cat.isVehicle || cat == ObjectCategory.HUMAN) &&
                (isNear || (track.boundingBox.centerX in 0.30f..0.70f && track.boundingBox.height > 0.25f))

            if (!isUrgent && !cat.isVehicle && cat != ObjectCategory.HUMAN && cat != ObjectCategory.TRAFFIC_SIGN) {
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
        val noun = hindiNoun(track.category, track.label)
        val distPart = distanceMeters?.let { " ${it.roundToInt()} मीटर पर" }.orEmpty()
        val spdPart = if (speedKmh != null && speedKmh >= 2f && track.category != ObjectCategory.TRAFFIC_SIGN) {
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

    private fun hindiNoun(category: ObjectCategory, label: String): String = when (category) {
        ObjectCategory.TRUCK -> "ट्रक"
        ObjectCategory.BUS -> "बस"
        ObjectCategory.CAR -> "कार"
        ObjectCategory.BIKE -> if (label.equals("bicycle", true)) "साइकिल" else "बाइक"
        ObjectCategory.HUMAN -> "व्यक्ति"
        ObjectCategory.TRAFFIC_SIGN -> when (label.lowercase()) {
            "traffic light" -> "ट्रैफिक लाइट"
            "stop sign" -> "स्टॉप साइन"
            "fire hydrant" -> "हाइड्रेंट"
            else -> "ट्रैफिक साइन"
        }
        ObjectCategory.ANIMAL -> "जानवर"
        ObjectCategory.BIRD -> "पक्षी"
        ObjectCategory.TRANSPORT -> "वाहन"
        else -> "वस्तु"
    }

    @Synchronized
    fun reset() {
        lastSpokenByClass.clear()
        lastGlobalUrgentMs = 0L
    }
}
