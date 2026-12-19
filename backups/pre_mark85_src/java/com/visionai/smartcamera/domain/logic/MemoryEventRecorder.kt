package com.visionai.smartcamera.domain.logic

import com.visionai.smartcamera.domain.model.TrackedObject

data class PendingMemoryEvent(
    val objectName: String,
    val category: String,
    val confidence: Float,
    val objectCount: Int,
    val timestampMs: Long,
    val voiceAnnouncement: String
)

/**
 * Decides when live tracked detections represent meaningful memory events,
 * preventing per-frame database spam and duplicate entries.
 */
class MemoryEventRecorder(
    private val minConfidence: Float = 0.45f,
    private val minConsecutiveHits: Int = 2,
    private val instantSaveConfidence: Float = 0.60f,
    private val sameCountCooldownMs: Long = 15_000L,
    private val countChangeCooldownMs: Long = 5_000L
) {
    private data class LastSaved(val timestampMs: Long, val count: Int)

    private val lastSavedByLabel = mutableMapOf<String, LastSaved>()

    @Synchronized
    fun evaluate(
        tracks: List<TrackedObject>,
        timestampMs: Long,
        confidenceThreshold: Float = minConfidence
    ): List<PendingMemoryEvent> {
        if (tracks.isEmpty()) return emptyList()

        val eligible = tracks.filter { track ->
            val labelOk = !CocoLabels.isPlaceholderLabel(track.label)
            val confOk = track.confidence >= maxOf(minConfidence, confidenceThreshold)
            val stableOk = track.consecutiveHits >= minConsecutiveHits ||
                track.confidence >= instantSaveConfidence
            !track.isCoasted && labelOk && confOk && stableOk
        }
        if (eligible.isEmpty()) return emptyList()

        val grouped = eligible.groupBy { it.label.trim().lowercase() }
        val events = mutableListOf<PendingMemoryEvent>()
        val sceneAnnouncement = VoiceCommandParser.buildHindiSceneAnnouncement(eligible, isModelActive = true)

        for ((label, labelTracks) in grouped) {
            val count = labelTracks.size
            val maxConf = labelTracks.maxOf { it.confidence }
            val category = labelTracks.first().category
            val prev = lastSavedByLabel[label]

            val shouldSave = when {
                prev == null -> true
                count != prev.count && (timestampMs - prev.timestampMs) >= countChangeCooldownMs -> true
                (timestampMs - prev.timestampMs) >= sameCountCooldownMs -> true
                else -> false
            }

            if (shouldSave) {
                lastSavedByLabel[label] = LastSaved(timestampMs = timestampMs, count = count)
                val perObjectAnnouncement = if (count == 1) {
                    "Sir, camera ne ek ${category.hindiSingular} ($label) detect kiya (${(maxConf * 100).toInt()}%)."
                } else {
                    "Sir, camera ne $count ${category.hindiPlural} ($label) detect kiye (${(maxConf * 100).toInt()}%)."
                }
                events += PendingMemoryEvent(
                    objectName = label,
                    category = category.name,
                    confidence = maxConf,
                    objectCount = count,
                    timestampMs = timestampMs,
                    voiceAnnouncement = if (grouped.size > 1) sceneAnnouncement else perObjectAnnouncement
                )
            }
        }
        return events
    }

    @Synchronized
    fun reset() {
        lastSavedByLabel.clear()
    }
}
