package com.visionai.smartcamera.domain.logic

import com.visionai.smartcamera.domain.model.CameraCalibrationConfig
import com.visionai.smartcamera.domain.model.DashcamHazard
import com.visionai.smartcamera.domain.model.HazardSeverity
import com.visionai.smartcamera.domain.model.ObjectCategory
import com.visionai.smartcamera.domain.model.TrackedObject
import com.visionai.smartcamera.domain.model.VehicleTelemetry
import kotlin.math.abs

class DashcamKinematicsEngine {

    private data class DistanceSample(
        val distanceMeters: Float,
        val timestampMs: Long
    )

    private val trackHistory = mutableMapOf<Int, MutableList<DistanceSample>>()

    @Synchronized
    fun analyze(
        tracks: List<TrackedObject>,
        calibration: CameraCalibrationConfig,
        timestampMs: Long
    ): Pair<List<VehicleTelemetry>, List<DashcamHazard>> {
        val activeIds = tracks.map { it.trackId }.toSet()
        trackHistory.keys.retainAll(activeIds)

        val roadTracks = tracks.filter {
            it.category.isVehicle || it.category == ObjectCategory.HUMAN || it.category == ObjectCategory.TRAFFIC_SIGN
        }

        val telemetries = mutableListOf<VehicleTelemetry>()
        val hazards = mutableListOf<DashcamHazard>()

        for (track in roadTracks) {
            val estimatedDistance = estimateDistanceMeters(track, calibration)
            var speedKmh: Float? = null
            var isSpeedAvailable = false
            var speedNote: String

            if (!calibration.isCalibrated || calibration.focalLengthPx <= 0f) {
                speedNote = "Unavailable (camera calibration required)"
            } else if (estimatedDistance == null) {
                speedNote = "Unavailable (no reference object width)"
            } else {
                val history = trackHistory.getOrPut(track.trackId) { mutableListOf() }
                history += DistanceSample(estimatedDistance, timestampMs)
                if (history.size > 6) {
                    history.removeAt(0)
                }

                if (history.size < 3 || track.consecutiveHits < 3) {
                    speedNote = "Acquiring multi-frame baseline..."
                } else {
                    val oldest = history.first()
                    val latest = history.last()
                    val dtSec = (latest.timestampMs - oldest.timestampMs) / 1000f
                    if (dtSec < 0.25f) {
                        speedNote = "Awaiting >=250ms frame span"
                    } else {
                        // Relative closing rate plus ego vehicle speed compensation
                        val deltaDist = oldest.distanceMeters - latest.distanceMeters
                        val relativeSpeedMps = deltaDist / dtSec
                        val targetSpeedMps = (calibration.egoSpeedMetersPerSec - relativeSpeedMps)
                            .coerceAtLeast(0f)
                        speedKmh = targetSpeedMps * 3.6f
                        isSpeedAvailable = true
                        speedNote = "Estimated (calibrated pinhole + ego comp)"

                        if (relativeSpeedMps > 2.5f && latest.distanceMeters < 18f) {
                            val ttc = latest.distanceMeters / relativeSpeedMps
                            if (ttc in 0.1f..3.2f) {
                                hazards += DashcamHazard(
                                    id = "ttc_${track.trackId}",
                                    title = "Rapid Closing Distance",
                                    description = "${track.label} #${track.trackId} closing (~${"%.1f".format(latest.distanceMeters)}m, TTC ${"%.1f".format(ttc)}s)",
                                    severity = if (ttc < 1.6f) HazardSeverity.CRITICAL else HazardSeverity.WARNING,
                                    trackId = track.trackId,
                                    estimatedDistanceMeters = latest.distanceMeters
                                )
                            }
                        }
                    }
                }
            }

            // Geometry-free center-lane proximity warning for pedestrians / close obstacles
            val inCenterLane = track.boundingBox.centerX in 0.28f..0.72f
            if (track.category == ObjectCategory.HUMAN && inCenterLane && track.boundingBox.height > 0.28f) {
                hazards += DashcamHazard(
                    id = "ped_${track.trackId}",
                    title = "Pedestrian in Path",
                    description = "Person detected near center lane (${(track.confidence * 100).toInt()}% conf)",
                    severity = HazardSeverity.CRITICAL,
                    trackId = track.trackId,
                    estimatedDistanceMeters = estimatedDistance
                )
            } else if (track.category.isVehicle && inCenterLane && track.boundingBox.width > 0.42f) {
                hazards += DashcamHazard(
                    id = "close_veh_${track.trackId}",
                    title = "Close Lead Vehicle",
                    description = "${track.label} occupying large center frame width",
                    severity = HazardSeverity.WARNING,
                    trackId = track.trackId,
                    estimatedDistanceMeters = estimatedDistance
                )
            }

            if (track.category.isVehicle) {
                telemetries += VehicleTelemetry(
                    trackId = track.trackId,
                    label = track.label,
                    category = track.category,
                    confidence = track.confidence,
                    boundingBox = track.boundingBox,
                    estimatedDistanceMeters = estimatedDistance,
                    isDistanceEstimated = estimatedDistance != null,
                    estimatedSpeedKmh = speedKmh,
                    isSpeedAvailable = isSpeedAvailable,
                    speedStatusNote = speedNote
                )
            }
        }

        return telemetries to hazards.distinctBy { it.id }
    }

    /**
     * Pinhole camera geometric distance estimate:
     * distance = (realObjectWidthMeters * focalLengthPx) / objectPixelWidth
     * Returns null when uncalibrated or reference width is unknown.
     */
    fun estimateDistanceMeters(
        track: TrackedObject,
        calibration: CameraCalibrationConfig
    ): Float? {
        if (!calibration.isCalibrated || calibration.focalLengthPx <= 0f || calibration.frameWidthPx <= 0) {
            return null
        }
        val referenceWidthMeters = ObjectCategory.typicalWidthMeters(track.category) ?: return null
        val pixelWidth = track.boundingBox.width * calibration.frameWidthPx
        if (pixelWidth < 8f) return null
        val dist = (referenceWidthMeters * calibration.focalLengthPx) / pixelWidth
        return dist.takeIf { it.isFinite() && it in 0.5f..250f }
    }

    @Synchronized
    fun reset() {
        trackHistory.clear()
    }
}
