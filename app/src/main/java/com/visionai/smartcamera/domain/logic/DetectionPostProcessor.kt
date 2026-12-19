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
        iouThreshold: Float = 0.45f
    ): List<DetectedObject> {
        val count = minOf(
            detectionCount.coerceAtLeast(0),
            scoresFlat.size,
            classesFlat.size,
            boxesFlat.size / 4
        )
        val candidates = ArrayList<DetectedObject>(count)
        for (i in 0 until count) {
            val score = scoresFlat[i]
            if (!score.isFinite() || score < confidenceThreshold || score > 1.0f) continue

            val base = i * 4
            val ymin = boxesFlat[base]
            val xmin = boxesFlat[base + 1]
            val ymax = boxesFlat[base + 2]
            val xmax = boxesFlat[base + 3]
            val box = NormalizedBox(
                left = minOf(xmin, xmax),
                top = minOf(ymin, ymax),
                right = maxOf(xmin, xmax),
                bottom = maxOf(ymin, ymax)
            ).clamped()

            if (box.width < 0.01f || box.height < 0.01f) continue

            val classIdx = classesFlat[i].toInt()
            if (classIdx < 0) continue
            val label = CocoLabels.resolveLabel(classIdx, labels)
            if (CocoLabels.isPlaceholderLabel(label)) continue
            val category = ObjectCategory.fromLabel(label)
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
        maxDetections: Int = 12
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
                if (current.label == candidate.label &&
                    current.boundingBox.iou(candidate.boundingBox) > iouThreshold
                ) {
                    suppressed[j] = true
                }
            }
        }
        return selected
    }
}
