package com.visionai.smartcamera.domain.logic

import com.visionai.smartcamera.domain.model.DetectedObject
import com.visionai.smartcamera.domain.model.NormalizedBox
import com.visionai.smartcamera.domain.model.ObjectCategory

object DetectionPostProcessor {

    /**
     * Parses standard 4-tensor SSD detection outputs:
     * - boxes: [1, N, 4] in (ymin, xmin, ymax, xmax) normalized [0..1]
     * - classes: [1, N] zero-based class indices
     * - scores: [1, N] confidence [0..1]
     * - count: number of valid detections (up to N)
     *
     * Supports optional [earlyVehicleThreshold] to improve early recall of distant
     * approaching/departing road vehicles (car, bike, bus, truck) and pedestrians
     * without lowering thresholds for unrelated indoor clutter.
     */
    fun parseSsdOutputs(
        boxesFlat: FloatArray,
        classesFlat: FloatArray,
        scoresFlat: FloatArray,
        detectionCount: Int,
        confidenceThreshold: Float,
        maxDetections: Int,
        timestampMs: Long,
        labels: List<String>? = null,
        iouThreshold: Float = 0.45f,
        earlyVehicleThreshold: Float = confidenceThreshold
    ): List<DetectedObject> {
        val activeLabels = labels?.takeIf { it.isNotEmpty() } ?: CocoLabels.EFFICIENTDET_COCO_90_LABELS
        val count = minOf(
            detectionCount.coerceAtLeast(0),
            scoresFlat.size,
            classesFlat.size,
            boxesFlat.size / 4
        )
        val candidates = ArrayList<DetectedObject>(count)
        for (i in 0 until count) {
            val score = scoresFlat[i]
            if (!score.isFinite() || score <= 0f || score > 1.0f) continue

            val classIdx = classesFlat[i].toInt()
            if (classIdx < 0 || classIdx >= activeLabels.size) continue
            val label = CocoLabels.resolveLabel(classIdx, activeLabels)
            if (CocoLabels.isPlaceholderLabel(label)) continue
            val category = ObjectCategory.fromLabel(label)

            val isEarlyPriorityTarget = category.isVehicle || category == ObjectCategory.HUMAN
            val effectiveThreshold = if (isEarlyPriorityTarget) {
                minOf(confidenceThreshold, earlyVehicleThreshold)
            } else {
                confidenceThreshold
            }
            if (score < effectiveThreshold) continue

            val base = i * 4
            val ymin = boxesFlat[base]
            val xmin = boxesFlat[base + 1]
            val ymax = boxesFlat[base + 2]
            val xmax = boxesFlat[base + 3]
            if (!ymin.isFinite() || !xmin.isFinite() || !ymax.isFinite() || !xmax.isFinite()) continue
            val box = NormalizedBox(
                left = minOf(xmin, xmax),
                top = minOf(ymin, ymax),
                right = maxOf(xmin, xmax),
                bottom = maxOf(ymin, ymax)
            ).clamped()

            // Allow smaller boxes for distant vehicles (up to ~50m) while discarding degenerate slivers
            val minSide = when {
                category.isVehicle -> 0.006f
                isEarlyPriorityTarget -> 0.008f
                else -> 0.012f
            }
            if (box.width < minSide || box.height < minSide) continue

            candidates += DetectedObject(
                label = label,
                category = category,
                confidence = score,
                boundingBox = box,
                timestampMs = timestampMs
            )
        }
        return nonMaxSuppression(
            detections = candidates,
            iouThreshold = iouThreshold,
            maxDetections = maxDetections
        )
    }

    fun nonMaxSuppression(
        detections: List<DetectedObject>,
        iouThreshold: Float = 0.45f,
        maxDetections: Int = 20,
        suppressCrossClassConflicts: Boolean = true
    ): List<DetectedObject> {
        if (detections.isEmpty()) return emptyList()
        val sorted = detections.sortedByDescending { it.confidence }
        val selected = ArrayList<DetectedObject>(minOf(sorted.size, maxDetections))
        val suppressed = BooleanArray(sorted.size)

        for (i in sorted.indices) {
            if (suppressed[i]) continue
            val current = sorted[i]
            selected += current
            if (selected.size >= maxDetections) break

            for (j in i + 1 until sorted.size) {
                if (suppressed[j]) continue
                val candidate = sorted[j]
                val overlap = current.boundingBox.iou(candidate.boundingBox)
                val sameLabelDup = current.label == candidate.label && overlap > iouThreshold
                val crossClassConflict = if (suppressCrossClassConflicts && !sameLabelDup) {
                    val conflictThr = DetectionVerifier.conflictIouThreshold(current, candidate)
                    conflictThr != null && overlap > conflictThr
                } else {
                    false
                }
                if (sameLabelDup || crossClassConflict) {
                    suppressed[j] = true
                }
            }
        }
        return selected
    }
}
