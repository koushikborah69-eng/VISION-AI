package com.visionai.smartcamera.domain.logic

import com.visionai.smartcamera.domain.model.SceneConditionMetrics
import kotlin.math.abs

/**
 * Lightweight, zero-dependency estimator for global camera pan/shift, ambient brightness
 * (low-light warning), and edge sharpness (motion-blur warning) computed on a tiny
 * 32x24 grayscale grid derived from each live analysis frame.
 */
class CameraMotionEstimator(
    private val gridWidth: Int = DEFAULT_GRID_W,
    private val gridHeight: Int = DEFAULT_GRID_H,
    private val maxShiftCells: Int = 3
) {
    private var prevLuma: IntArray? = null
    private var prevTimestampMs: Long = 0L

    @Synchronized
    fun analyzeLuminance(
        luma: IntArray,
        width: Int = gridWidth,
        height: Int = gridHeight,
        timestampMs: Long
    ): SceneConditionMetrics {
        if (luma.isEmpty() || width <= 2 || height <= 2 || luma.size < width * height) {
            return SceneConditionMetrics(timestampMs = timestampMs)
        }

        // 1. Mean luminance for low-light detection
        var sum = 0L
        val total = width * height
        for (i in 0 until total) {
            sum += luma[i].coerceIn(0, 255)
        }
        val meanLuma = sum.toFloat() / total.toFloat()

        // 2. Average gradient magnitude for rough motion-blur detection
        var gradSum = 0L
        var gradCount = 0
        for (y in 1 until height - 1) {
            val row = y * width
            for (x in 1 until width - 1) {
                val gx = abs(luma[row + x + 1] - luma[row + x - 1])
                val gy = abs(luma[row + width + x] - luma[row - width + x])
                gradSum += (gx + gy)
                gradCount++
            }
        }
        val sharpness = if (gradCount > 0) gradSum.toFloat() / gradCount.toFloat() else 0f

        // 3. Global camera shift (SAD block matching over upper/side background region)
        val prev = prevLuma
        var shiftXNorm = 0f
        var shiftYNorm = 0f
        val dtMs = timestampMs - prevTimestampMs
        if (prev != null && prev.size == luma.size && dtMs in 1L..1500L) {
            val (bestDx, bestDy) = estimateGlobalShift(prev, luma, width, height)
            shiftXNorm = bestDx.toFloat() / width.toFloat()
            shiftYNorm = bestDy.toFloat() / height.toFloat()
        }

        prevLuma = luma.copyOf(total)
        prevTimestampMs = timestampMs

        return SceneConditionMetrics(
            meanLuminance = meanLuma,
            sharpnessScore = sharpness,
            cameraShiftXNorm = shiftXNorm,
            cameraShiftYNorm = shiftYNorm,
            isLowLight = meanLuma < LOW_LIGHT_LUMA_THRESHOLD,
            isMotionBlurred = sharpness < BLUR_GRADIENT_THRESHOLD,
            timestampMs = timestampMs
        )
    }

    private fun estimateGlobalShift(
        prev: IntArray,
        curr: IntArray,
        width: Int,
        height: Int
    ): Pair<Int, Int> {
        val margin = maxShiftCells
        // Focus mainly on the upper 60% of the frame (sky/buildings/trees) to avoid foreground vehicles biasing shift
        val startY = margin
        val endY = (height * 0.65f).toInt().coerceIn(startY + 1, height - margin)
        val startX = margin
        val endX = width - margin

        var bestDx = 0
        var bestDy = 0
        var bestSad = Long.MAX_VALUE
        var zeroSad = Long.MAX_VALUE

        for (dy in -maxShiftCells..maxShiftCells) {
            for (dx in -maxShiftCells..maxShiftCells) {
                var sad = 0L
                for (y in startY until endY) {
                    val rowPrev = y * width
                    val rowCurr = (y + dy) * width
                    for (x in startX until endX) {
                        sad += abs(prev[rowPrev + x] - curr[rowCurr + x + dx])
                    }
                }
                if (dx == 0 && dy == 0) zeroSad = sad
                if (sad < bestSad) {
                    bestSad = sad
                    bestDx = dx
                    bestDy = dy
                }
            }
        }

        // Only report non-zero camera shift if it beats zero-shift by >=12% to avoid noise jitter
        return if (bestSad < zeroSad * 0.88f) {
            bestDx to bestDy
        } else {
            0 to 0
        }
    }

    @Synchronized
    fun reset() {
        prevLuma = null
        prevTimestampMs = 0L
    }

    companion object {
        const val DEFAULT_GRID_W = 32
        const val DEFAULT_GRID_H = 24
        const val LOW_LIGHT_LUMA_THRESHOLD = 48f
        const val BLUR_GRADIENT_THRESHOLD = 9f
    }
}
