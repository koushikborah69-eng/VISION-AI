package com.visionai.smartcamera.domain.logic

import com.visionai.smartcamera.domain.model.DetectedObject
import com.visionai.smartcamera.domain.model.NormalizedBox
import com.visionai.smartcamera.domain.model.TrackedObject
import kotlin.math.hypot

/**
 * Multi-object tracker combining IoU association, velocity-predicted re-identification
 * for fast/distant small objects, confidence recovery, and optional short-term track
 * coasting so bounding boxes do not blink out during temporary detection drops.
 *
 * By default [maxCoastFrames] is 0 (emit only fresh detections); production live camera
 * passes a short coast window (e.g., 4 frames) strictly for established tracks
 * ([TrackedObject.consecutiveHits] >= [minHitsToCoast]) marked with `isCoasted = true`.
 */
class ObjectTracker(
    private val iouMatchThreshold: Float = 0.30f,
    private val maxMissedFrames: Int = 4,
    private val smoothingAlpha: Float = 0.65f,
    private val maxCenterDistanceNorm: Float = 0.14f,
    private val maxCoastFrames: Int = 0,
    private val minHitsToCoast: Int = 2,
    private val maxCoastAgeMs: Long = 850L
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
            var bestScore = Float.NEGATIVE_INFINITY

            for (trackId in unmatchedTrackIds) {
                val track = activeTracks[trackId] ?: continue
                val sameLabel = track.label.equals(detection.label, ignoreCase = true)
                val sameCategory = track.category == detection.category
                if (!sameLabel && !sameCategory) continue

                val dtSec = ((timestampMs - track.lastSeenMs).coerceAtLeast(0L)) / 1000f
                val predictedBox = predictBox(track, dtSec)
                val iou = maxOf(
                    track.boundingBox.iou(detection.boundingBox),
                    predictedBox.iou(detection.boundingBox)
                )

                val centerDist = hypot(
                    predictedBox.centerX - detection.boundingBox.centerX,
                    predictedBox.centerY - detection.boundingBox.centerY
                )
                val areaPrev = track.boundingBox.area.coerceAtLeast(1e-5f)
                val areaCurr = detection.boundingBox.area.coerceAtLeast(1e-5f)
                val areaRatio = minOf(areaPrev, areaCurr) / maxOf(areaPrev, areaCurr)

                // Match by IoU first; fallback to predicted-center distance for distant small objects
                // or brief occlusion where consecutive frames have little/no overlap.
                val iouValid = iou > iouMatchThreshold
                val reidValid = sameLabel &&
                    areaRatio >= 0.30f &&
                    centerDist <= maxCenterDistanceNorm * (1f + (track.missedFrames * 0.25f)).coerceAtMost(2.2f)

                if (!iouValid && !reidValid) continue

                val labelBonus = if (sameLabel) 0.25f else 0f
                val score = if (iouValid) {
                    iou + labelBonus + 1.0f
                } else {
                    (1f - (centerDist / (maxCenterDistanceNorm * 2.4f))).coerceAtLeast(0f) + labelBonus
                }

                if (score > bestScore) {
                    bestScore = score
                    bestTrackId = trackId
                }
            }

            if (bestTrackId != null) {
                unmatchedTrackIds.remove(bestTrackId)
                val prev = activeTracks.getValue(bestTrackId)
                val dtSec = ((timestampMs - prev.lastSeenMs).coerceAtLeast(1L)) / 1000f
                val smoothedBox = smoothBox(prev.boundingBox, detection.boundingBox)
                val vxRaw = (smoothedBox.centerX - prev.boundingBox.centerX) / dtSec
                val vyRaw = (smoothedBox.centerY - prev.boundingBox.centerY) / dtSec
                val vx = (prev.velocityXPerSec * 0.4f) + (vxRaw * 0.6f)
                val vy = (prev.velocityYPerSec * 0.4f) + (vyRaw * 0.6f)
                // Smooth confidence recovery so a single noisy frame doesn't sharply dip display confidence
                val recoveredConf = if (detection.confidence >= prev.confidence) {
                    detection.confidence
                } else {
                    (prev.confidence * 0.25f + detection.confidence * 0.75f).coerceIn(0f, 1f)
                }
                val updated = prev.copy(
                    label = detection.label,
                    category = detection.category,
                    confidence = recoveredConf,
                    boundingBox = smoothedBox,
                    lastSeenMs = timestampMs,
                    consecutiveHits = prev.consecutiveHits + 1,
                    missedFrames = 0,
                    velocityXPerSec = vx,
                    velocityYPerSec = vy,
                    isCoasted = false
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
                    missedFrames = 0,
                    isCoasted = false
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
                val ageMs = (timestampMs - track.lastSeenMs).coerceAtLeast(0L)
                val dtSec = ageMs / 1000f
                val canCoast = maxCoastFrames > 0 &&
                    track.consecutiveHits >= minHitsToCoast &&
                    nextMissed <= maxCoastFrames &&
                    ageMs <= maxCoastAgeMs
                val predicted = if (canCoast) {
                    predictBoxUnclamped(track, dtSec)
                } else {
                    null
                }
                val insideViewport = predicted != null &&
                    predicted.right > 0.01f &&
                    predicted.left < 0.99f &&
                    predicted.bottom > 0.01f &&
                    predicted.top < 0.99f

                if (predicted != null && insideViewport) {
                    val coastedBox = predicted.clamped()
                    val coastedConf = (track.confidence * 0.90f).coerceAtLeast(0.15f)
                    val coasted = track.copy(
                        boundingBox = coastedBox,
                        confidence = coastedConf,
                        missedFrames = nextMissed,
                        isCoasted = true
                    )
                    activeTracks[missedId] = coasted
                    updatedTracks += coasted
                } else if (predicted != null && !insideViewport) {
                    // Object genuinely left the scene
                    activeTracks.remove(missedId)
                } else if (ageMs > maxCoastAgeMs && maxCoastFrames > 0) {
                    // Drop stale tracks cleanly after wall-clock expiry even at low FPS
                    activeTracks.remove(missedId)
                } else {
                    activeTracks[missedId] = track.copy(missedFrames = nextMissed, isCoasted = false)
                }
            }
        }

        return updatedTracks.sortedByDescending { it.confidence }
    }

    private fun predictBoxUnclamped(track: TrackedObject, dtSec: Float): NormalizedBox {
        if (dtSec <= 0f || dtSec > 1.5f) return track.boundingBox
        val dx = (track.velocityXPerSec * dtSec).coerceIn(-0.25f, 0.25f)
        val dy = (track.velocityYPerSec * dtSec).coerceIn(-0.25f, 0.25f)
        return NormalizedBox(
            left = track.boundingBox.left + dx,
            top = track.boundingBox.top + dy,
            right = track.boundingBox.right + dx,
            bottom = track.boundingBox.bottom + dy
        )
    }

    private fun predictBox(track: TrackedObject, dtSec: Float): NormalizedBox =
        predictBoxUnclamped(track, dtSec).clamped()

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
