package com.visionai.smartcamera.domain.logic

import com.visionai.smartcamera.domain.model.NormalizedBox

data class ViewBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val isVisible: Boolean = true
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
}

data class LabelPlacement(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val placedAbove: Boolean
) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height

    fun overlaps(other: LabelPlacement, padding: Float = 0f): Boolean {
        return left < other.right + padding &&
            right + padding > other.left &&
            top < other.bottom + padding &&
            bottom + padding > other.top
    }
}

/**
 * Maps normalized [0..1] detection boxes from an oriented camera analysis frame
 * onto a PreviewView/Canvas rendered with ScaleType.FILL_CENTER, and computes
 * safe non-overlapping label placements above each visible bounding box.
 */
object CoordinateMapper {

    fun formatDetectionLabel(label: String, confidence: Float): String {
        val cleanLabel = label.trim().uppercase()
        val pct = (confidence * 100f).toInt().coerceIn(0, 100)
        return "$cleanLabel $pct%"
    }

    fun mapFillCenterBox(
        box: NormalizedBox,
        frameWidth: Int,
        frameHeight: Int,
        viewWidth: Float,
        viewHeight: Float,
        mirrorHorizontally: Boolean = false
    ): ViewBox {
        if (viewWidth <= 0f || viewHeight <= 0f) {
            return ViewBox(0f, 0f, 0f, 0f, isVisible = false)
        }
        val normLeft = if (mirrorHorizontally) 1f - box.right else box.left
        val normRight = if (mirrorHorizontally) 1f - box.left else box.right
        val safeLeft = minOf(normLeft, normRight)
        val safeRight = maxOf(normLeft, normRight)
        val safeTop = minOf(box.top, box.bottom)
        val safeBottom = maxOf(box.top, box.bottom)

        if (frameWidth <= 0 || frameHeight <= 0) {
            val rawL = safeLeft * viewWidth
            val rawT = safeTop * viewHeight
            val rawR = safeRight * viewWidth
            val rawB = safeBottom * viewHeight
            if (rawR <= 0f || rawL >= viewWidth || rawB <= 0f || rawT >= viewHeight) {
                return ViewBox(0f, 0f, 0f, 0f, isVisible = false)
            }
            val l = rawL.coerceIn(0f, viewWidth)
            val t = rawT.coerceIn(0f, viewHeight)
            val r = rawR.coerceIn(0f, viewWidth)
            val b = rawB.coerceIn(0f, viewHeight)
            return ViewBox(l, t, r, b, isVisible = r > l && b > t)
        }

        // CameraX FILL_CENTER scales uniformly until the frame fills the viewport,
        // cropping excess width or height symmetrically from the center.
        val scale = maxOf(
            viewWidth / frameWidth.toFloat(),
            viewHeight / frameHeight.toFloat()
        )
        val scaledFrameW = frameWidth * scale
        val scaledFrameH = frameHeight * scale
        val offsetX = (viewWidth - scaledFrameW) * 0.5f
        val offsetY = (viewHeight - scaledFrameH) * 0.5f

        val rawL = safeLeft * scaledFrameW + offsetX
        val rawT = safeTop * scaledFrameH + offsetY
        val rawR = safeRight * scaledFrameW + offsetX
        val rawB = safeBottom * scaledFrameH + offsetY

        // Boxes completely cropped out of the viewport must not render phantom edge slivers.
        if (rawR <= 0f || rawL >= viewWidth || rawB <= 0f || rawT >= viewHeight) {
            return ViewBox(0f, 0f, 0f, 0f, isVisible = false)
        }

        val l = rawL.coerceIn(0f, viewWidth)
        val t = rawT.coerceIn(0f, viewHeight)
        val r = rawR.coerceIn(0f, viewWidth)
        val b = rawB.coerceIn(0f, viewHeight)

        return ViewBox(
            left = l,
            top = t,
            right = r,
            bottom = b,
            isVisible = (r - l) >= 2f && (b - t) >= 2f
        )
    }

    /**
     * Places a label pill above the bounding box when space permits; otherwise places it
     * inside the top edge of the box (below any top HUD safe margin). Nudges downward to
     * avoid overlapping already-placed labels from simultaneous detections.
     */
    fun computeLabelPlacement(
        box: ViewBox,
        pillWidth: Float,
        pillHeight: Float,
        viewWidth: Float,
        viewHeight: Float,
        safeTopPx: Float = 0f,
        safeBottomPx: Float = 0f,
        marginPx: Float = 6f,
        gapPx: Float = 4f,
        occupied: List<LabelPlacement> = emptyList()
    ): LabelPlacement {
        val minLeft = marginPx
        val maxLeft = (viewWidth - pillWidth - marginPx).coerceAtLeast(minLeft)
        val left = box.left.coerceIn(minLeft, maxLeft)

        val minTop = safeTopPx.coerceAtLeast(marginPx)
        val maxTop = (viewHeight - safeBottomPx - pillHeight - marginPx).coerceAtLeast(minTop)

        val preferredAbove = box.top - pillHeight - gapPx
        val insideTop = (box.top + gapPx).coerceIn(minTop, maxTop)
        val belowBox = (box.bottom + gapPx).coerceIn(minTop, maxTop)
        val insideBottom = (box.bottom - pillHeight - gapPx).coerceIn(minTop, maxTop)
        val preferredRightLeft = (box.right - pillWidth).coerceIn(minLeft, maxLeft)

        // Try positions directly attached to this object's bounding box first
        val anchoredCandidates = buildList {
            if (preferredAbove >= minTop) {
                add(LabelPlacement(left, preferredAbove.coerceIn(minTop, maxTop), pillWidth, pillHeight, true))
            }
            add(LabelPlacement(left, insideTop, pillWidth, pillHeight, false))
            if (preferredRightLeft != left) {
                if (preferredAbove >= minTop) {
                    add(LabelPlacement(preferredRightLeft, preferredAbove.coerceIn(minTop, maxTop), pillWidth, pillHeight, true))
                }
                add(LabelPlacement(preferredRightLeft, insideTop, pillWidth, pillHeight, false))
            }
            add(LabelPlacement(left, belowBox, pillWidth, pillHeight, false))
            add(LabelPlacement(left, insideBottom, pillWidth, pillHeight, false))
        }

        val firstNonOverlapping = anchoredCandidates.firstOrNull { candidate ->
            occupied.none { it.overlaps(candidate, padding = 2f) }
        }
        if (firstNonOverlapping != null) {
            return firstNonOverlapping
        }

        // Fallback: start at preferred above/inside position and nudge vertically within screen bounds
        var placedAbove = preferredAbove >= minTop
        var top = if (placedAbove) {
            preferredAbove.coerceIn(minTop, maxTop)
        } else {
            insideTop
        }
        var candidate = LabelPlacement(left, top, pillWidth, pillHeight, placedAbove)
        var attempts = 0
        while (attempts < 6 && occupied.any { it.overlaps(candidate, padding = 2f) }) {
            val nextTop = candidate.top + pillHeight + gapPx
            if (nextTop <= maxTop) {
                top = nextTop
                placedAbove = false
            } else {
                val aboveTry = candidate.top - pillHeight - gapPx
                if (aboveTry >= minTop) {
                    top = aboveTry
                } else {
                    break
                }
            }
            candidate = LabelPlacement(left, top, pillWidth, pillHeight, placedAbove)
            attempts++
        }

        return candidate
    }
}
