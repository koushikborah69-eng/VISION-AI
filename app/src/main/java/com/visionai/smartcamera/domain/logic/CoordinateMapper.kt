package com.visionai.smartcamera.domain.logic

import com.visionai.smartcamera.domain.model.NormalizedBox

data class ViewBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

/**
 * Maps normalized [0..1] detection boxes from an oriented camera analysis frame
 * onto a PreviewView/Canvas rendered with ScaleType.FILL_CENTER.
 */
object CoordinateMapper {

    fun mapFillCenterBox(
        box: NormalizedBox,
        frameWidth: Int,
        frameHeight: Int,
        viewWidth: Float,
        viewHeight: Float,
        mirrorHorizontally: Boolean = false
    ): ViewBox {
        if (viewWidth <= 0f || viewHeight <= 0f) {
            return ViewBox(0f, 0f, 0f, 0f)
        }
        val normLeft = if (mirrorHorizontally) 1f - box.right else box.left
        val normRight = if (mirrorHorizontally) 1f - box.left else box.right

        if (frameWidth <= 0 || frameHeight <= 0) {
            return ViewBox(
                left = (normLeft * viewWidth).coerceIn(0f, viewWidth),
                top = (box.top * viewHeight).coerceIn(0f, viewHeight),
                right = (normRight * viewWidth).coerceIn(0f, viewWidth),
                bottom = (box.bottom * viewHeight).coerceIn(0f, viewHeight)
            )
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

        return ViewBox(
            left = (normLeft * scaledFrameW + offsetX).coerceIn(0f, viewWidth),
            top = (box.top * scaledFrameH + offsetY).coerceIn(0f, viewHeight),
            right = (normRight * scaledFrameW + offsetX).coerceIn(0f, viewWidth),
            bottom = (box.bottom * scaledFrameH + offsetY).coerceIn(0f, viewHeight)
        )
    }
}
