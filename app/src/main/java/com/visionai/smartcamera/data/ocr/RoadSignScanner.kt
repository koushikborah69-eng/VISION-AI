package com.visionai.smartcamera.data.ocr

import android.graphics.Bitmap
import com.visionai.smartcamera.domain.model.NormalizedBox
import kotlin.math.max

/**
 * Lightweight computer-vision helper that samples the padded perimeter around an OCR
 * number candidate to detect the red border ring typical of circular speed-limit signs
 * (without pulling in OpenCV or blocking the camera thread).
 */
object RoadSignScanner {

    /**
     * Returns true when a meaningful fraction of the expanded border ring around [box]
     * contains strong red-sign pixels (e.g., IRC / ISO circular speed-limit signs).
     */
    fun hasRedSignBorder(bitmap: Bitmap, box: NormalizedBox?): Boolean {
        if (box == null || bitmap.isRecycled || bitmap.width < 32 || bitmap.height < 32) {
            return false
        }
        val bw = bitmap.width
        val bh = bitmap.height
        val padX = box.width * 0.45f
        val padY = box.height * 0.45f
        val outerLeft = ((box.left - padX) * bw).toInt().coerceIn(0, bw - 1)
        val outerTop = ((box.top - padY) * bh).toInt().coerceIn(0, bh - 1)
        val outerRight = ((box.right + padX) * bw).toInt().coerceIn(outerLeft + 1, bw)
        val outerBottom = ((box.bottom + padY) * bh).toInt().coerceIn(outerTop + 1, bh)

        val ringW = outerRight - outerLeft
        val ringH = outerBottom - outerTop
        if (ringW < 12 || ringH < 12) return false

        val innerLeft = (box.left * bw).toInt().coerceIn(outerLeft, outerRight)
        val innerTop = (box.top * bh).toInt().coerceIn(outerTop, outerBottom)
        val innerRight = (box.right * bw).toInt().coerceIn(innerLeft, outerRight)
        val innerBottom = (box.bottom * bh).toInt().coerceIn(innerTop, outerBottom)

        val stepX = max(1, ringW / 18)
        val stepY = max(1, ringH / 18)
        var totalSamples = 0
        var redSamples = 0
        var brightInnerSamples = 0
        var innerSamples = 0

        var y = outerTop
        while (y < outerBottom) {
            var x = outerLeft
            while (x < outerRight) {
                val pixel = bitmap.getPixel(x, y)
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF

                val insideDigitBox = x in innerLeft until innerRight && y in innerTop until innerBottom
                if (insideDigitBox) {
                    innerSamples++
                    if (r > 135 && g > 135 && b > 135) brightInnerSamples++
                } else {
                    totalSamples++
                    // Strong red dominance typical of road speed-limit sign rings
                    if (r >= 130 && r > g * 1.45f && r > b * 1.45f) {
                        redSamples++
                    }
                }
                x += stepX
            }
            y += stepY
        }

        if (totalSamples < 12) return false
        val redRatio = redSamples.toFloat() / totalSamples.toFloat()
        val innerWhiteRatio = if (innerSamples > 0) brightInnerSamples.toFloat() / innerSamples else 0f
        return redRatio >= 0.16f && innerWhiteRatio >= 0.20f
    }
}
