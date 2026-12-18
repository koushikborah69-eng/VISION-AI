package com.visionai.smartcamera.domain.logic

import com.visionai.smartcamera.domain.model.DetectedObject
import com.visionai.smartcamera.domain.model.NormalizedBox
import com.visionai.smartcamera.domain.model.TrackedObject

class ObjectTracker(
    private val iouMatchThreshold: Float = 0.30f,
    private val maxMissedFrames: Int = 4,
    private val smoothingAlpha: Float = 0.65f
) {
    private var nextTrackId = 1
    private val activeTracks = mutableMapOf<Int, TrackedObject>()

    @Synchronized
    fun update(detections: List<DetectedObject>, timestampMs: Long): List<TrackedObject> {
        if (detections.isEmpty() && activeTracks.isEmpty()) return emptyList()

        val unmatchedTrackIds = activeTracks.keys.toMutableSet()
        val updatedTracks = mutableListOf<TrackedObject>()

        val sortedDetections = detections.sortedByDescending { it.confidence }
        for (detection in sortedDetections) {
            var bestTrackId: Int? = null
            var bestIou = iouMatchThreshold

            for (trackId in unmatchedTrackIds) {
                val track = activeTracks[trackId] ?: continue
                if (track.category != detection.category && track.label != detection.label) continue
                val iou = track.boundingBox.iou(detection.boundingBox)
                if (iou > bestIou) {
                    bestIou = iou
                    bestTrackId = trackId
                }
            }

            if (bestTrackId != null) {
                unmatchedTrackIds.remove(bestTrackId)
                val prev = activeTracks.getValue(bestTrackId)
                val dtSec = ((timestampMs - prev.lastSeenMs).coerceAtLeast(1L)) / 1000f
                val smoothedBox = smoothBox(prev.boundingBox, detection.boundingBox)
                val vx = (smoothedBox.centerX - prev.boundingBox.centerX) / dtSec
                val vy = (smoothedBox.centerY - prev.boundingBox.centerY) / dtSec
                val updated = prev.copy(
                    label = detection.label,
                    category = detection.category,
                    confidence = detection.confidence,
                    boundingBox = smoothedBox,
                    lastSeenMs = timestampMs,
                    consecutiveHits = prev.consecutiveHits + 1,
                    missedFrames = 0,
                    velocityXPerSec = vx,
                    velocityYPerSec = vy
                )
                activeTracks[bestTrackId] = updated
                updatedTracks += updated
            } else {
                val assignedId = nextTrackId++
                val created = TrackedObject(
                    trackId = assignedId,
                    label = detection.label,
                    category = detection.category,
                    confidence = detection.confidence,
                    boundingBox = detection.boundingBox,
                    firstSeenMs = timestampMs,
                    lastSeenMs = timestampMs,
                    consecutiveHits = 1,
                    missedFrames = 0
                )
                activeTracks[assignedId] = created
                updatedTracks += created
            }
        }

        val iterator = unmatchedTrackIds.iterator()
        while (iterator.hasNext()) {
            val missedId = iterator.next()
            val track = activeTracks[missedId] ?: continue
            val nextMissed = track.missedFrames + 1
            if (nextMissed > maxMissedFrames) {
                activeTracks.remove(missedId)
            } else {
                activeTracks[missedId] = track.copy(missedFrames = nextMissed)
            }
        }

        return updatedTracks.sortedByDescending { it.confidence }
    }

    @Synchronized
    fun reset() {
        activeTracks.clear()
        nextTrackId = 1
    }

    private fun smoothBox(previous: NormalizedBox, current: NormalizedBox): NormalizedBox {
        val alpha = smoothingAlpha
        val inv = 1f - alpha
        return NormalizedBox(
            left = previous.left * inv + current.left * alpha,
            top = previous.top * inv + current.top * alpha,
            right = previous.right * inv + current.right * alpha,
            bottom = previous.bottom * inv + current.bottom * alpha
        ).clamped()
    }
}
