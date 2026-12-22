package com.visionai.smartcamera.domain.logic

import com.visionai.smartcamera.domain.model.ObjectCategory

enum class TrackingLineColorKey {
    GREEN_CAR,
    BLUE_BIKE,
    PINK_PERSON,
    YELLOW_AUTO,
    ORANGE_TRUCK,
    CYAN_DEFAULT
}

data class TrackingLineEndpoints(
    val trackId: Int,
    val originX: Float,
    val originY: Float,
    val targetX: Float,
    val targetY: Float,
    val colorKey: TrackingLineColorKey
)

/**
 * Pure-JVM geometry and semantic color resolver for individual object tracking lines
 * extending from the camera viewport's bottom-center origin to each tracked object.
 */
object TrackingLineHelper {

    /**
     * Resolves the exact color category for a detected/tracked object:
     * - Car: Green
     * - Bike / Motorcycle / Bicycle: Blue
     * - Person: Pink
     * - Auto / Rickshaw (when supported by a custom model label): Yellow
     * - Truck: Orange
     */
    fun resolveColorKey(category: ObjectCategory, rawLabel: String): TrackingLineColorKey {
        val label = rawLabel.trim().lowercase()
        return when {
            "auto" in label || "rickshaw" in label || "tuk-tuk" in label || "tuktuk" in label ->
                TrackingLineColorKey.YELLOW_AUTO
            category == ObjectCategory.CAR -> TrackingLineColorKey.GREEN_CAR
            category == ObjectCategory.BIKE -> TrackingLineColorKey.BLUE_BIKE
            category == ObjectCategory.HUMAN -> TrackingLineColorKey.PINK_PERSON
            category == ObjectCategory.TRUCK -> TrackingLineColorKey.ORANGE_TRUCK
            else -> TrackingLineColorKey.CYAN_DEFAULT
        }
    }

    /**
     * Computes bottom-center origin -> object tracking anchor endpoints inside the active
     * viewport dimensions (works identically for Portrait and Landscape orientations).
     */
    fun computeEndpoints(
        trackId: Int,
        category: ObjectCategory,
        rawLabel: String,
        mappedBox: ViewBox,
        viewWidth: Float,
        viewHeight: Float,
        bottomOriginInsetPx: Float = 0f
    ): TrackingLineEndpoints? {
        if (!mappedBox.isVisible || viewWidth <= 0f || viewHeight <= 0f) return null
        val originX = viewWidth * 0.5f
        val originY = (viewHeight - bottomOriginInsetPx.coerceAtLeast(0f)).coerceIn(0f, viewHeight)
        val isGroundContact = category.isVehicle ||
            category == ObjectCategory.HUMAN ||
            category == ObjectCategory.ANIMAL
        val targetX = ((mappedBox.left + mappedBox.right) * 0.5f).coerceIn(0f, viewWidth)
        val targetY = if (isGroundContact) {
            mappedBox.bottom.coerceIn(0f, viewHeight)
        } else {
            ((mappedBox.top + mappedBox.bottom) * 0.5f).coerceIn(0f, viewHeight)
        }
        return TrackingLineEndpoints(
            trackId = trackId,
            originX = originX,
            originY = originY,
            targetX = targetX,
            targetY = targetY,
            colorKey = resolveColorKey(category, rawLabel)
        )
    }

    /**
     * Computes a thin glowing connecting line pairing one vehicle's tracking box directly
     * to its own floating speed indicator pill (never to another overlapping vehicle's pill).
     */
    fun computeSpeedCalloutLink(
        trackId: Int,
        category: ObjectCategory,
        rawLabel: String,
        mappedBox: ViewBox,
        pillPlacement: LabelPlacement
    ): TrackingLineEndpoints? {
        if (!mappedBox.isVisible) return null
        val boxCenterX = (mappedBox.left + mappedBox.right) * 0.5f
        val boxTopY = mappedBox.top
        val boxBottomY = mappedBox.bottom

        val pillCenterX = pillPlacement.left + pillPlacement.width * 0.5f
        val pillTopY = pillPlacement.top
        val pillBottomY = pillPlacement.top + pillPlacement.height

        // Connect box top-center to pill bottom-center when pill sits above the vehicle,
        // otherwise attach neatly to the nearest side/edge of the box and pill.
        val anchorOnBoxX = boxCenterX.coerceIn(mappedBox.left, mappedBox.right)
        val (boxAnchorY, pillAnchorY) = when {
            pillBottomY <= boxTopY + 4f -> boxTopY to pillBottomY
            pillTopY >= boxBottomY - 4f -> boxBottomY to pillTopY
            else -> ((mappedBox.top + mappedBox.bottom) * 0.5f) to (pillPlacement.top + pillPlacement.height * 0.5f)
        }
        val pillAnchorX = when {
            pillPlacement.left > anchorOnBoxX -> pillPlacement.left
            pillPlacement.left + pillPlacement.width < anchorOnBoxX -> pillPlacement.left + pillPlacement.width
            else -> pillCenterX
        }
        return TrackingLineEndpoints(
            trackId = trackId,
            originX = anchorOnBoxX,
            originY = boxAnchorY,
            targetX = pillAnchorX,
            targetY = pillAnchorY,
            colorKey = resolveColorKey(category, rawLabel)
        )
    }
}
