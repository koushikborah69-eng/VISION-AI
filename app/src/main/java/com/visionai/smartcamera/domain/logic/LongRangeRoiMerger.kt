package com.visionai.smartcamera.domain.logic

import com.visionai.smartcamera.domain.model.DetectedObject
import com.visionai.smartcamera.domain.model.NormalizedBox

/**
 * Pure-Kotlin helper that maps detections from a zoomed center-ROI crop back into
 * full-frame [0..1] coordinates and merges them with full-frame detections using
 * class-aware NMS so long-range objects gain extra resolution without duplicate boxes.
 */
object LongRangeRoiMerger {

    /**
     * Normalized center ROI crop box inside the full frame (middle 50% width x 50% height,
     * biased slightly upward toward the road horizon for vehicles & signs ahead).
     */
    fun defaultCenterRoi(horizonYRatio: Float = 0.50f): NormalizedBox {
        val halfW = 0.25f
        val halfH = 0.25f
        val centerY = horizonYRatio.coerceIn(0.32f, 0.68f)
        val top = (centerY - halfH).coerceIn(0f, 0.5f)
        val bottom = (top + halfH * 2f).coerceAtMost(1f)
        return NormalizedBox(
            left = 0.5f - halfW,
            top = top,
            right = 0.5f + halfW,
            bottom = bottom
        )
    }

    /**
     * Tighter horizon-centered ROI crop (42% width x 42% height, ~2.4x zoom inside a 320x320 model)
     * tailored for distant road vehicles up to ~50m when visually distinguishable in the frame.
     */
    fun longRangeHorizonRoi(horizonYRatio: Float = 0.48f): NormalizedBox {
        val halfW = 0.21f
        val halfH = 0.21f
        val centerY = horizonYRatio.coerceIn(0.30f, 0.65f)
        val top = (centerY - halfH * 0.85f).coerceIn(0f, 0.58f)
        val bottom = (top + halfH * 2f).coerceAtMost(1f)
        return NormalizedBox(
            left = 0.5f - halfW,
            top = top,
            right = 0.5f + halfW,
            bottom = bottom
        )
    }

    fun remapFromRoi(roiDetections: List<DetectedObject>, roi: NormalizedBox): List<DetectedObject> {
        if (roiDetections.isEmpty()) return emptyList()
        val roiW = roi.width.coerceAtLeast(1e-4f)
        val roiH = roi.height.coerceAtLeast(1e-4f)
        return roiDetections.map { det ->
            val mapped = NormalizedBox(
                left = roi.left + det.boundingBox.left * roiW,
                top = roi.top + det.boundingBox.top * roiH,
                right = roi.left + det.boundingBox.right * roiW,
                bottom = roi.top + det.boundingBox.bottom * roiH
            ).clamped()
            det.copy(boundingBox = mapped)
        }
    }

    fun mergeWithFullFrame(
        fullFrameDetections: List<DetectedObject>,
        roiDetections: List<DetectedObject>,
        roi: NormalizedBox,
        iouThreshold: Float = 0.42f,
        maxDetections: Int = 20
    ): List<DetectedObject> {
        if (roiDetections.isEmpty()) return fullFrameDetections
        val remappedRoi = remapFromRoi(roiDetections, roi)
        return DetectionPostProcessor.nonMaxSuppression(
            detections = fullFrameDetections + remappedRoi,
            iouThreshold = iouThreshold,
            maxDetections = maxDetections,
            suppressCrossClassConflicts = true
        )
    }
}
