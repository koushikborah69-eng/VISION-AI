package com.visionai.smartcamera.domain.logic

import com.visionai.smartcamera.domain.model.ObjectCategory
import com.visionai.smartcamera.domain.model.SpeedReliability
import com.visionai.smartcamera.domain.model.TrackedObject
import com.visionai.smartcamera.domain.model.VehicleTelemetry
import kotlin.math.roundToInt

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

enum class VehicleSpeedCalloutKind {
    ESTIMATED_MOVING,
    CALIBRATE_REQUIRED,
    UNAVAILABLE
}

data class VehicleSpeedCallout(
    val kind: VehicleSpeedCalloutKind,
    val primaryText: String,
    val unitText: String = "",
    val badgeText: String = ""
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

    /**
     * Computes a dedicated neon line from the EXACT central HUD scanning reticle
     * directly to the EXACT center of the specified tracked object's bounding box.
     * Every visible object receives its own independent line (5 objects -> 5 lines,
     * 10 objects -> 10 lines; never shared, never decorative).
     */
    fun computeReticleToObjectCenterLink(
        trackId: Int,
        category: ObjectCategory,
        rawLabel: String,
        mappedBox: ViewBox,
        reticleCenterX: Float,
        reticleCenterY: Float,
        viewWidth: Float,
        viewHeight: Float
    ): TrackingLineEndpoints? {
        if (!mappedBox.isVisible || viewWidth <= 0f || viewHeight <= 0f) return null
        val targetX = ((mappedBox.left + mappedBox.right) * 0.5f).coerceIn(0f, viewWidth)
        val targetY = ((mappedBox.top + mappedBox.bottom) * 0.5f).coerceIn(0f, viewHeight)
        return TrackingLineEndpoints(
            trackId = trackId,
            originX = reticleCenterX.coerceIn(0f, viewWidth),
            originY = reticleCenterY.coerceIn(0f, viewHeight),
            targetX = targetX,
            targetY = targetY,
            colorKey = resolveColorKey(category, rawLabel)
        )
    }

    /**
     * Assigns clean sequential display numbers (1, 2, 3, ...) ordered by stable trackId
     * so each object keeps a consistent numbered label (e.g. "1 CAR", "2 BIKE", "3 PERSON")
     * while present on screen.
     */
    fun assignDisplayNumbers(trackIds: List<Int>): Map<Int, Int> {
        return trackIds.distinct().sorted().mapIndexed { index, trackId ->
            trackId to (index + 1)
        }.toMap()
    }

    /**
     * Formats a concise, numbered Mark 85 object name beside a bounding box:
     * e.g. "1 CAR", "2 CAR", "3 BIKE", "4 TRUCK", "5 PERSON", "6 BUS".
     * Keeps all supported COCO classes visible and avoids fabricated labels.
     */
    fun formatNumberedLabel(
        displayNumber: Int,
        rawLabel: String,
        category: ObjectCategory
    ): String {
        val cleaned = rawLabel.trim().lowercase()
        val shortName = when {
            cleaned.isEmpty() || cleaned == "unknown" || cleaned == "???" -> "OBJECT"
            cleaned == "motorcycle" || cleaned == "motorbike" || cleaned == "bicycle" || cleaned == "bike" || cleaned == "scooter" -> "BIKE"
            cleaned == "traffic light" -> "LIGHT"
            cleaned == "stop sign" -> "STOP SIGN"
            cleaned == "fire hydrant" -> "HYDRANT"
            cleaned == "parking meter" -> "METER"
            cleaned == "pedestrian" || cleaned == "human" || cleaned == "person" -> "PERSON"
            category == ObjectCategory.CAR -> "CAR"
            category == ObjectCategory.BUS -> "BUS"
            category == ObjectCategory.TRUCK -> if ("van" in cleaned) "VAN" else "TRUCK"
            else -> cleaned.uppercase()
        }
        return "$displayNumber $shortName"
    }

    /**
     * Concise minimal object badge paired with the unique tracking ID (e.g., "#12 CAR", "#15 BIKE").
     */
    fun formatTrackBadge(
        trackId: Int,
        rawLabel: String,
        category: ObjectCategory
    ): String {
        val cleaned = rawLabel.trim().lowercase()
        val shortName = when {
            cleaned.isEmpty() || cleaned == "unknown" || cleaned == "???" -> "OBJECT"
            cleaned == "motorcycle" || cleaned == "motorbike" || cleaned == "bicycle" || cleaned == "bike" || cleaned == "scooter" -> "BIKE"
            cleaned == "traffic light" -> "LIGHT"
            cleaned == "stop sign" -> "STOP SIGN"
            cleaned == "fire hydrant" -> "HYDRANT"
            cleaned == "parking meter" -> "METER"
            cleaned == "pedestrian" || cleaned == "human" || cleaned == "person" -> "PERSON"
            category == ObjectCategory.CAR -> "CAR"
            category == ObjectCategory.BUS -> "BUS"
            category == ObjectCategory.TRUCK -> if ("van" in cleaned) "VAN" else "TRUCK"
            else -> cleaned.uppercase()
        }
        return "#$trackId $shortName"
    }

    /**
     * Computes an independent, crossing-free set of tracking lines for EVERY visible
     * detected object:
     * - Vehicles, humans, and animals anchor at calibrated ground-contact bottom-center.
     * - Other classes (signs, furniture, electronics, etc.) anchor at bounding-box center.
     * - Origins are distributed monotonically left-to-right along the lower HUD baseline
     *   rail so tracking lines stay separated and NEVER cross unnecessarily.
     */
    fun computeOrderedTrackingLines(
        items: List<Pair<TrackedObject, ViewBox>>,
        viewWidth: Float,
        viewHeight: Float,
        baselineY: Float
    ): List<TrackingLineEndpoints> {
        if (items.isEmpty() || viewWidth <= 0f || viewHeight <= 0f) return emptyList()
        val safeBaselineY = baselineY.coerceIn(0f, viewHeight)

        val anchored = items.mapNotNull { (track, box) ->
            if (!box.isVisible) return@mapNotNull null
            val isGroundContact = track.category.isVehicle ||
                track.category == ObjectCategory.HUMAN ||
                track.category == ObjectCategory.ANIMAL
            val targetX = ((box.left + box.right) * 0.5f).coerceIn(0f, viewWidth)
            val targetY = if (isGroundContact) {
                box.bottom.coerceIn(0f, viewHeight)
            } else {
                ((box.top + box.bottom) * 0.5f).coerceIn(0f, viewHeight)
            }
            Triple(track, targetX, targetY)
        }.sortedWith(compareBy({ it.second }, { it.first.trackId }))

        if (anchored.isEmpty()) return emptyList()

        val minOriginX = viewWidth * 0.14f
        val maxOriginX = viewWidth * 0.86f
        val span = (maxOriginX - minOriginX).coerceAtLeast(0f)
        val count = anchored.size

        return anchored.mapIndexed { idx, (track, targetX, targetY) ->
            val originX = if (count == 1) {
                viewWidth * 0.5f
            } else {
                // Blend evenly distributed rail slot with targetX monotonically to keep
                // angles elegant while strictly preserving left-to-right non-crossing order.
                val slotX = minOriginX + span * (idx.toFloat() / (count - 1).toFloat())
                slotX.coerceIn(minOriginX, maxOriginX)
            }
            TrackingLineEndpoints(
                trackId = track.trackId,
                originX = originX,
                originY = safeBaselineY,
                targetX = targetX,
                targetY = targetY,
                colorKey = resolveColorKey(track.category, track.label)
            )
        }
    }

    /**
     * Resolves the individual speed callout displayed above a road vehicle's tracking box:
     * - Returns null for pedestrians (HUMAN), non-vehicle objects, and stationary vehicles.
     * - Returns CALIBRATE_REQUIRED when calibration is missing (never fabricates speeds).
     * - Returns UNAVAILABLE ("SPEED UNAVAILABLE") when baseline frames or distance are unavailable.
     * - Returns ESTIMATED_MOVING with large KM/H value + "EST" badge when a real calibrated
     *   estimate exists for a moving vehicle.
     */
    fun resolveVehicleSpeedCallout(
        track: TrackedObject,
        telemetry: VehicleTelemetry?
    ): VehicleSpeedCallout? {
        if (!track.category.isVehicle) return null
        if (telemetry == null) {
            return VehicleSpeedCallout(
                kind = VehicleSpeedCalloutKind.UNAVAILABLE,
                primaryText = "SPEED UNAVAILABLE"
            )
        }
        return when (telemetry.speedReliability) {
            SpeedReliability.UNCALIBRATED -> VehicleSpeedCallout(
                kind = VehicleSpeedCalloutKind.CALIBRATE_REQUIRED,
                primaryText = "CALIBRATE"
            )
            SpeedReliability.ACQUIRING,
            SpeedReliability.UNAVAILABLE -> VehicleSpeedCallout(
                kind = VehicleSpeedCalloutKind.UNAVAILABLE,
                primaryText = "SPEED UNAVAILABLE"
            )
            SpeedReliability.CALIBRATED_ESTIMATE -> {
                val spd = telemetry.estimatedSpeedKmh
                if (!telemetry.isSpeedAvailable || telemetry.isStationary || spd == null || spd < DashcamKinematicsEngine.STATIONARY_THRESHOLD_KMH) {
                    null
                } else {
                    VehicleSpeedCallout(
                        kind = VehicleSpeedCalloutKind.ESTIMATED_MOVING,
                        primaryText = "${spd.roundToInt()}",
                        unitText = "KM/H",
                        badgeText = "EST"
                    )
                }
            }
        }
    }
}
